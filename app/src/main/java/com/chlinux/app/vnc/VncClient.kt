package com.chlinux.app.vnc

import android.graphics.Bitmap
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

sealed class VncConnectionState {
    data object Disconnected : VncConnectionState()
    data class Connecting(val detail: String) : VncConnectionState()
    data class Connected(val desktopName: String, val width: Int, val height: Int) : VncConnectionState()
    data class Error(val message: String) : VncConnectionState()
}

/**
 * Pure-Kotlin RFB 3.8 (RFC 6143) VNC client supporting:
 * - None (1) and VNC DES Challenge-Response Authentication (2)
 * - ZRLE (16), Zlib (6), CopyRect (1), Raw (0), and DesktopSize (-223)
 * - Pointer events, X11 KeyEvents, and bidirectional clipboard (ServerCutText / ClientCutText)
 */
class VncClient(
    private val host: String,
    private val port: Int,
    private val password: String,
    private val onStateChanged: (VncConnectionState) -> Unit,
    private val onFrameUpdated: () -> Unit,
    private val onServerClipboard: (String) -> Unit = {}
) {
    val framebufferLock = Any()

    @Volatile
    var framebuffer: Bitmap? = null
        private set

    @Volatile
    var fbWidth: Int = 0
        private set

    @Volatile
    var fbHeight: Int = 0
        private set

    private val running = AtomicBoolean(false)
    private val writeLock = Any()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var outStream: DataOutputStream? = null

    private var workerThread: Thread? = null
    private val sendExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ChLinux-VNC-Tx").apply { isDaemon = true }
    }

    // Persistent zlib streams per RFB spec (one for Zlib encoding, one for ZRLE encoding)
    private val zlibInflater = Inflater()
    private val zrleInflater = Inflater()

    fun connect() {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread({ runClientLoop() }, "ChLinux-VNC-$host:$port").apply {
            isDaemon = true
            start()
        }
    }

    fun disconnect() {
        running.set(false)
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        socket = null
        outStream = null
        try {
            zlibInflater.end()
        } catch (_: Throwable) {
        }
        try {
            zrleInflater.end()
        } catch (_: Throwable) {
        }
        sendExecutor.shutdownNow()
    }

    private fun runClientLoop() {
        try {
            onStateChanged(VncConnectionState.Connecting("Connecting to $host:$port..."))
            val sock = Socket()
            sock.tcpNoDelay = true
            sock.connect(InetSocketAddress(host, port), 8000)
            sock.soTimeout = 0
            socket = sock

            val input = DataInputStream(BufferedInputStream(sock.getInputStream(), 65536))
            val output = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 8192))
            outStream = output

            // 1. ProtocolVersion handshake (12 bytes: "RFB 003.008\n")
            val verBytes = ByteArray(12)
            input.readFully(verBytes)
            val serverVer = String(verBytes, StandardCharsets.US_ASCII).trim()
            if (!serverVer.startsWith("RFB ")) {
                throw IOException("Not a valid VNC server (header: $serverVer)")
            }
            val minor = serverVer.substringAfter('.').toIntOrNull() ?: 8
            val clientVer = when {
                minor >= 8 -> "RFB 003.008\n"
                minor == 7 -> "RFB 003.007\n"
                else -> "RFB 003.003\n"
            }
            synchronized(writeLock) {
                output.write(clientVer.toByteArray(StandardCharsets.US_ASCII))
                output.flush()
            }

            // 2. Security Handshake
            onStateChanged(VncConnectionState.Connecting("Authenticating..."))
            val chosenSecType = negotiateSecurity(input, output, minor)
            if (chosenSecType == 2) {
                performVncAuth(input, output)
            }

            // SecurityResult check (always in 3.8; only for VncAuth in 3.3 / 3.7)
            val expectSecResult = (minor >= 8) || (chosenSecType == 2)
            if (expectSecResult) {
                val secResult = input.readInt()
                if (secResult != 0) {
                    val reason = if (minor >= 8) readRfbString(input) else "Authentication rejected"
                    throw IOException("VNC auth failed: $reason")
                }
            }

            // 3. ClientInit (shared = 1)
            synchronized(writeLock) {
                output.writeByte(1)
                output.flush()
            }

            // 4. ServerInit
            val width = input.readUnsignedShort()
            val height = input.readUnsignedShort()
            val serverPixelFormat = ByteArray(16)
            input.readFully(serverPixelFormat)
            val desktopName = readRfbString(input).ifBlank { "Linux Desktop" }

            allocateFramebuffer(width, height)

            // 5. SetPixelFormat: 32bpp, depth 24, little-endian, RGB (R<<16 | G<<8 | B)
            sendSetPixelFormat(output)

            // 6. SetEncodings: ZRLE, Zlib, CopyRect, Raw, DesktopSize
            sendSetEncodings(output)

            onStateChanged(VncConnectionState.Connected(desktopName, width, height))

            // 7. Request full initial framebuffer
            sendFramebufferUpdateRequest(incremental = false, x = 0, y = 0, w = width, h = height)

            // 8. Main server-to-client message loop
            while (running.get()) {
                val msgType = input.readUnsignedByte()
                when (msgType) {
                    0 -> handleFramebufferUpdate(input)
                    1 -> handleSetColourMapEntries(input)
                    2 -> Unit // Bell
                    3 -> handleServerCutText(input)
                    else -> throw IOException("Unsupported RFB server message type: $msgType")
                }
            }
            onStateChanged(VncConnectionState.Disconnected)
        } catch (t: Throwable) {
            if (running.get()) {
                val msg = when (t) {
                    is EOFException -> "Connection closed by VNC server"
                    else -> t.message ?: t::class.java.simpleName
                }
                onStateChanged(VncConnectionState.Error(msg))
            } else {
                onStateChanged(VncConnectionState.Disconnected)
            }
        } finally {
            disconnect()
        }
    }

    private fun negotiateSecurity(input: DataInputStream, output: DataOutputStream, minor: Int): Int {
        if (minor < 7) {
            val secType = input.readInt()
            if (secType == 0) {
                val reason = readRfbString(input)
                throw IOException("Server refused connection: $reason")
            }
            if (secType != 1 && secType != 2) {
                throw IOException("Unsupported RFB 3.3 security type: $secType")
            }
            return secType
        }

        val count = input.readUnsignedByte()
        if (count == 0) {
            val reason = readRfbString(input)
            throw IOException("Server refused connection: $reason")
        }
        val types = ByteArray(count)
        input.readFully(types)
        val typeSet = types.map { it.toInt() and 0xFF }.toSet()

        val chosen = when {
            password.isEmpty() && 1 in typeSet -> 1
            2 in typeSet -> 2
            1 in typeSet -> 1
            else -> throw IOException("No compatible VNC security type offered: $typeSet")
        }
        synchronized(writeLock) {
            output.writeByte(chosen)
            output.flush()
        }
        return chosen
    }

    private fun performVncAuth(input: DataInputStream, output: DataOutputStream) {
        val challenge = ByteArray(16)
        input.readFully(challenge)

        val keyBytes = ByteArray(8)
        val rawPass = password.toByteArray(StandardCharsets.ISO_8859_1)
        System.arraycopy(rawPass, 0, keyBytes, 0, minOf(rawPass.size, 8))
        for (i in 0 until 8) {
            keyBytes[i] = reverseBits(keyBytes[i])
        }

        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "DES"))
        val response = cipher.doFinal(challenge)
        synchronized(writeLock) {
            output.write(response)
            output.flush()
        }
    }

    private fun reverseBits(b: Byte): Byte {
        var v = b.toInt() and 0xFF
        var r = 0
        for (i in 0 until 8) {
            r = (r shl 1) or (v and 1)
            v = v ushr 1
        }
        return r.toByte()
    }

    private fun readRfbString(input: DataInputStream): String {
        val len = input.readInt().coerceIn(0, 65536)
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun allocateFramebuffer(width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        synchronized(framebufferLock) {
            if (fbWidth == w && fbHeight == h && framebuffer != null) return
            val old = framebuffer
            val next = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            next.eraseColor(0xFF10141C.toInt())
            framebuffer = next
            fbWidth = w
            fbHeight = h
            old?.recycle()
        }
    }

    private fun sendSetPixelFormat(output: DataOutputStream) {
        synchronized(writeLock) {
            output.writeByte(0) // message-type = SetPixelFormat
            output.writeByte(0); output.writeByte(0); output.writeByte(0) // padding
            output.writeByte(32) // bits-per-pixel
            output.writeByte(24) // depth
            output.writeByte(0)  // big-endian-flag = little-endian
            output.writeByte(1)  // true-colour-flag = true
            output.writeShort(255) // red-max
            output.writeShort(255) // green-max
            output.writeShort(255) // blue-max
            output.writeByte(16) // red-shift
            output.writeByte(8)  // green-shift
            output.writeByte(0)  // blue-shift
            output.writeByte(0); output.writeByte(0); output.writeByte(0) // padding
            output.flush()
        }
    }

    private fun sendSetEncodings(output: DataOutputStream) {
        val encodings = intArrayOf(
            16,   // ZRLE
            6,    // Zlib
            1,    // CopyRect
            0,    // Raw
            -223  // DesktopSize pseudo-encoding
        )
        synchronized(writeLock) {
            output.writeByte(2) // message-type = SetEncodings
            output.writeByte(0) // padding
            output.writeShort(encodings.size)
            for (enc in encodings) {
                output.writeInt(enc)
            }
            output.flush()
        }
    }

    fun sendFramebufferUpdateRequest(incremental: Boolean, x: Int, y: Int, w: Int, h: Int) {
        val output = outStream ?: return
        if (!running.get()) return
        try {
            synchronized(writeLock) {
                output.writeByte(3)
                output.writeByte(if (incremental) 1 else 0)
                output.writeShort(x)
                output.writeShort(y)
                output.writeShort(w)
                output.writeShort(h)
                output.flush()
            }
        } catch (_: Throwable) {
        }
    }

    fun sendPointerEvent(x: Int, y: Int, buttonMask: Int) {
        val output = outStream ?: return
        if (!running.get()) return
        val cx = x.coerceIn(0, (fbWidth - 1).coerceAtLeast(0))
        val cy = y.coerceIn(0, (fbHeight - 1).coerceAtLeast(0))
        if (!sendExecutor.isShutdown) {
            sendExecutor.execute {
                try {
                    synchronized(writeLock) {
                        output.writeByte(5)
                        output.writeByte(buttonMask and 0xFF)
                        output.writeShort(cx)
                        output.writeShort(cy)
                        output.flush()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun sendKeyEvent(keysym: Int, down: Boolean) {
        val output = outStream ?: return
        if (!running.get()) return
        if (!sendExecutor.isShutdown) {
            sendExecutor.execute {
                try {
                    synchronized(writeLock) {
                        output.writeByte(4)
                        output.writeByte(if (down) 1 else 0)
                        output.writeShort(0) // padding
                        output.writeInt(keysym)
                        output.flush()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun sendKeyPress(keysym: Int) {
        val output = outStream ?: return
        if (!running.get()) return
        if (!sendExecutor.isShutdown) {
            sendExecutor.execute {
                try {
                    synchronized(writeLock) {
                        output.writeByte(4); output.writeByte(1); output.writeShort(0); output.writeInt(keysym)
                        output.writeByte(4); output.writeByte(0); output.writeShort(0); output.writeInt(keysym)
                        output.flush()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun sendClientCutText(text: String) {
        val output = outStream ?: return
        if (!running.get() || text.isEmpty()) return
        if (!sendExecutor.isShutdown) {
            sendExecutor.execute {
                try {
                    val bytes = text.toByteArray(StandardCharsets.ISO_8859_1)
                    synchronized(writeLock) {
                        output.writeByte(6)
                        output.writeByte(0); output.writeByte(0); output.writeByte(0)
                        output.writeInt(bytes.size)
                        output.write(bytes)
                        output.flush()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun handleSetColourMapEntries(input: DataInputStream) {
        input.readUnsignedByte() // padding
        input.readUnsignedShort() // first-colour
        val count = input.readUnsignedShort()
        input.skipBytes(count * 6)
    }

    private fun handleServerCutText(input: DataInputStream) {
        input.skipBytes(3)
        val len = input.readInt().coerceIn(0, 1_048_576)
        val bytes = ByteArray(len)
        input.readFully(bytes)
        val text = String(bytes, StandardCharsets.ISO_8859_1)
        if (text.isNotEmpty()) {
            onServerClipboard(text)
        }
    }

    private fun handleFramebufferUpdate(input: DataInputStream) {
        input.readUnsignedByte() // padding
        val numRects = input.readUnsignedShort()
        var resized = false

        for (i in 0 until numRects) {
            val rx = input.readUnsignedShort()
            val ry = input.readUnsignedShort()
            val rw = input.readUnsignedShort()
            val rh = input.readUnsignedShort()
            val encoding = input.readInt()

            when (encoding) {
                0 -> decodeRawRect(input, rx, ry, rw, rh)
                1 -> decodeCopyRect(input, rx, ry, rw, rh)
                6 -> decodeZlibRect(input, rx, ry, rw, rh)
                16 -> decodeZrleRect(input, rx, ry, rw, rh)
                -223 -> {
                    allocateFramebuffer(rw, rh)
                    resized = true
                    onStateChanged(VncConnectionState.Connected("Linux Desktop", rw, rh))
                }
                else -> throw IOException("Unsupported VNC encoding received: $encoding")
            }
        }

        onFrameUpdated()
        sendFramebufferUpdateRequest(
            incremental = !resized,
            x = 0,
            y = 0,
            w = fbWidth,
            h = fbHeight
        )
    }

    private fun decodeRawRect(input: DataInputStream, rx: Int, ry: Int, rw: Int, rh: Int) {
        val count = rw * rh
        if (count <= 0) return
        val raw = ByteArray(count * 4)
        input.readFully(raw)
        val pixels = IntArray(count)
        var bi = 0
        for (p in 0 until count) {
            val b = raw[bi].toInt() and 0xFF
            val g = raw[bi + 1].toInt() and 0xFF
            val r = raw[bi + 2].toInt() and 0xFF
            pixels[p] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            bi += 4
        }
        blitPixels(rx, ry, rw, rh, pixels)
    }

    private fun decodeCopyRect(input: DataInputStream, rx: Int, ry: Int, rw: Int, rh: Int) {
        val srcX = input.readUnsignedShort()
        val srcY = input.readUnsignedShort()
        if (rw <= 0 || rh <= 0) return
        synchronized(framebufferLock) {
            val bmp = framebuffer ?: return
            if (srcX + rw > bmp.width || srcY + rh > bmp.height) return
            if (rx + rw > bmp.width || ry + rh > bmp.height) return
            val tmp = IntArray(rw * rh)
            bmp.getPixels(tmp, 0, rw, srcX, srcY, rw, rh)
            bmp.setPixels(tmp, 0, rw, rx, ry, rw, rh)
        }
    }

    private fun decodeZlibRect(input: DataInputStream, rx: Int, ry: Int, rw: Int, rh: Int) {
        val compressedLen = input.readInt()
        val compressed = ByteArray(compressedLen)
        input.readFully(compressed)

        val expectedBytes = rw * rh * 4
        val inflated = inflateStream(zlibInflater, compressed, expectedBytes)
        val count = rw * rh
        val pixels = IntArray(count)
        var bi = 0
        for (p in 0 until count) {
            if (bi + 3 >= inflated.size) break
            val b = inflated[bi].toInt() and 0xFF
            val g = inflated[bi + 1].toInt() and 0xFF
            val r = inflated[bi + 2].toInt() and 0xFF
            pixels[p] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            bi += 4
        }
        blitPixels(rx, ry, rw, rh, pixels)
    }

    private fun decodeZrleRect(input: DataInputStream, rx: Int, ry: Int, rw: Int, rh: Int) {
        val compressedLen = input.readInt()
        val compressed = ByteArray(compressedLen)
        input.readFully(compressed)

        val data = inflateStream(zrleInflater, compressed, -1)
        var pos = 0

        fun readUByte(): Int = if (pos < data.size) data[pos++].toInt() and 0xFF else 0

        // CPIXEL is 3 bytes (B, G, R) for 32bpp / depth 24 / little-endian / R<<16 G<<8 B<<0
        fun readCPixel(): Int {
            val b = readUByte()
            val g = readUByte()
            val r = readUByte()
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val tilePixels = IntArray(64 * 64)
        val palette = IntArray(128)

        var ty = ry
        while (ty < ry + rh) {
            val th = minOf(64, ry + rh - ty)
            var tx = rx
            while (tx < rx + rw) {
                val tw = minOf(64, rx + rw - tx)
                val tileCount = tw * th
                val subencoding = readUByte()

                when {
                    subencoding == 0 -> {
                        // Raw tile
                        for (i in 0 until tileCount) {
                            tilePixels[i] = readCPixel()
                        }
                    }

                    subencoding == 1 -> {
                        // Solid color tile
                        val color = readCPixel()
                        tilePixels.fill(color, 0, tileCount)
                    }

                    subencoding in 2..16 -> {
                        // Packed palette
                        val palSize = subencoding
                        for (p in 0 until palSize) {
                            palette[p] = readCPixel()
                        }
                        val bitsPerPixel = when {
                            palSize == 2 -> 1
                            palSize <= 4 -> 2
                            else -> 4
                        }
                        val mask = (1 shl bitsPerPixel) - 1
                        var dst = 0
                        for (row in 0 until th) {
                            var curByte = 0
                            var bitsLeft = 0
                            for (col in 0 until tw) {
                                if (bitsLeft == 0) {
                                    curByte = readUByte()
                                    bitsLeft = 8
                                }
                                bitsLeft -= bitsPerPixel
                                val idx = (curByte ushr bitsLeft) and mask
                                tilePixels[dst++] = palette[idx.coerceIn(0, palSize - 1)]
                            }
                        }
                    }

                    subencoding == 128 -> {
                        // Plain RLE
                        var dst = 0
                        while (dst < tileCount) {
                            val color = readCPixel()
                            var runLen = 1
                            while (true) {
                                val b = readUByte()
                                runLen += b
                                if (b != 255) break
                            }
                            val end = minOf(dst + runLen, tileCount)
                            while (dst < end) {
                                tilePixels[dst++] = color
                            }
                        }
                    }

                    subencoding in 130..255 -> {
                        // Palette RLE
                        val palSize = subencoding - 128
                        for (p in 0 until palSize) {
                            palette[p] = readCPixel()
                        }
                        var dst = 0
                        while (dst < tileCount) {
                            val b = readUByte()
                            val idx = (b and 0x7F).coerceIn(0, palSize - 1)
                            val color = palette[idx]
                            val runLen = if ((b and 0x80) == 0) {
                                1
                            } else {
                                var rl = 1
                                while (true) {
                                    val nb = readUByte()
                                    rl += nb
                                    if (nb != 255) break
                                }
                                rl
                            }
                            val end = minOf(dst + runLen, tileCount)
                            while (dst < end) {
                                tilePixels[dst++] = color
                            }
                        }
                    }

                    else -> {
                        throw IOException("Invalid ZRLE subencoding: $subencoding")
                    }
                }

                blitPixels(tx, ty, tw, th, tilePixels)
                tx += 64
            }
            ty += 64
        }
    }

    private fun inflateStream(inflater: Inflater, compressed: ByteArray, expectedBytes: Int): ByteArray {
        inflater.setInput(compressed)
        if (expectedBytes > 0) {
            val out = ByteArray(expectedBytes)
            var offset = 0
            while (offset < expectedBytes) {
                val n = inflater.inflate(out, offset, expectedBytes - offset)
                if (n <= 0) {
                    if (inflater.needsInput() || inflater.finished()) break
                } else {
                    offset += n
                }
            }
            return out
        }

        val baos = ByteArrayOutputStream(compressed.size * 3 + 256)
        val chunk = ByteArray(16384)
        while (!inflater.needsInput() && !inflater.finished()) {
            val n = inflater.inflate(chunk)
            if (n > 0) {
                baos.write(chunk, 0, n)
            } else {
                break
            }
        }
        return baos.toByteArray()
    }

    private fun blitPixels(rx: Int, ry: Int, rw: Int, rh: Int, pixels: IntArray) {
        synchronized(framebufferLock) {
            val bmp = framebuffer ?: return
            if (rx < 0 || ry < 0 || rw <= 0 || rh <= 0) return
            if (rx + rw > bmp.width || ry + rh > bmp.height) return
            bmp.setPixels(pixels, 0, rw, rx, ry, rw, rh)
        }
    }
}
