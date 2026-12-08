package com.chlinux.app.jni

object NativePty {
    @Volatile
    var isLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    init {
        try {
            System.loadLibrary("chlinuxpty")
            isLoaded = true
        } catch (t: Throwable) {
            isLoaded = false
            loadError = t.message ?: t::class.java.simpleName
        }
    }

    @JvmStatic
    external fun createSubprocess(
        cmd: String,
        cwd: String?,
        args: Array<String>,
        envVars: Array<String>,
        processIdOut: IntArray,
        rows: Int,
        cols: Int
    ): Int

    @JvmStatic
    external fun setPtyWindowSize(
        fd: Int,
        rows: Int,
        cols: Int,
        cellWidth: Int,
        cellHeight: Int
    ): Int

    @JvmStatic
    external fun readPty(fd: Int, buffer: ByteArray, maxLen: Int): Int

    @JvmStatic
    external fun writePty(fd: Int, data: ByteArray, offset: Int, length: Int): Int

    @JvmStatic
    external fun waitFor(pid: Int): Int

    @JvmStatic
    external fun sendSignal(pid: Int, sig: Int): Int

    @JvmStatic
    external fun closeFd(fd: Int)

    @JvmStatic
    external fun getPtsName(fd: Int): String?
}
