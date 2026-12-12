package com.chlinux.app.vnc

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native Android low-latency PCM audio receiver for ChLinux VNC sessions.
 * Connects over TCP to PulseAudio's `module-simple-protocol-tcp` (44100 Hz, s16le, stereo)
 * running inside the chroot and plays directly via Android AudioTrack — no Termux required.
 */
class VncAudioPlayer(
    private val host: String,
    private val port: Int,
    private val onAudioStateChanged: (connected: Boolean) -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    private var workerThread: Thread? = null

    fun setMuted(isMuted: Boolean) {
        muted.set(isMuted)
        try {
            audioTrack?.setVolume(if (isMuted) 0f else 1f)
        } catch (_: Throwable) {
        }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread({ runAudioLoop() }, "ChLinux-VNC-Audio-$port").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
        closeSocketSafe()
        releaseTrackSafe()
        onAudioStateChanged(false)
    }

    private fun runAudioLoop() {
        val sampleRate = 44100
        val channelMask = AudioFormat.CHANNEL_OUT_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding)
            .coerceAtLeast(4096)
        val bufferSize = (minBuf * 2).coerceAtLeast(8192)
        val readBuf = ByteArray(4096)

        while (running.get()) {
            try {
                val sock = Socket()
                sock.tcpNoDelay = true
                sock.connect(InetSocketAddress(host, port), 3000)
                sock.soTimeout = 0
                socket = sock

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(encoding)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()

                audioTrack = track
                track.setVolume(if (muted.get()) 0f else 1f)
                track.play()
                onAudioStateChanged(true)

                val input = BufferedInputStream(sock.getInputStream(), 16384)
                while (running.get()) {
                    val n = input.read(readBuf)
                    if (n < 0) break
                    if (n > 0) {
                        if (muted.get()) {
                            // Keep draining stream while muted to avoid buffered latency on unmute
                            continue
                        }
                        var written = 0
                        while (written < n && running.get()) {
                            val w = track.write(readBuf, written, n - written)
                            if (w <= 0) break
                            written += w
                        }
                    }
                }
            } catch (_: Throwable) {
                // Retry silently while VNC viewer remains open
            } finally {
                onAudioStateChanged(false)
                closeSocketSafe()
                releaseTrackSafe()
            }

            if (running.get()) {
                try {
                    Thread.sleep(1500L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun closeSocketSafe() {
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        socket = null
    }

    private fun releaseTrackSafe() {
        val t = audioTrack
        audioTrack = null
        if (t != null) {
            try {
                if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    t.pause()
                    t.flush()
                }
                t.release()
            } catch (_: Throwable) {
            }
        }
    }
}
