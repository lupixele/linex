package com.linex.app.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

/** A selected document is streamed once. No broad storage access or permanent URI grant. */
internal object LocalArchive {
    private const val MIB = 1048576L

    fun copy(input: InputStream, file: File, checkCancelled: () -> Unit, report: (Long) -> Unit) {
        val limit = minOf(8L * 1024 * MIB, file.parentFile!!.usableSpace - 256 * MIB)
        val buffer = ByteArray(128 * 1024)
        var bytes = 0L
        var nextReport = 0L
        Files.deleteIfExists(file.toPath())
        file.outputStream().buffered().use { output ->
            while (true) {
                checkCancelled()
                val n = input.read(buffer)
                if (n < 0) break
                bytes += n
                if (bytes > limit) throw IOException("Archive exceeds 8 GiB or available storage. Free space and retry.")
                output.write(buffer, 0, n)
                if (bytes >= nextReport) {
                    report(bytes / MIB)
                    nextReport = bytes + 8 * MIB
                }
            }
        }
        if (bytes == 0L) throw IOException("The selected archive is empty.")
    }

    fun validateShell(root: File, executable: (File) -> Boolean = File::canExecute) {
        val shell = File(root, "bin/sh")
        if (!shell.isFile || !shell.toPath().toRealPath().startsWith(root.toPath().toRealPath()) || !executable(shell))
            throw IOException("Expected executable /bin/sh at the archive root. Use an unpacked-layout Linux rootfs tar.")
        val header = ByteArray(64)
        if (shell.length() < header.size) throw IOException("Incomplete /bin/sh executable.")
        java.io.DataInputStream(shell.inputStream()).use { it.readFully(header) }
        if (!header.copyOfRange(0, 6).contentEquals(byteArrayOf(127, 69, 76, 70, 2, 1)) ||
            header[18] != 0xb7.toByte() || header[19] != 0.toByte() ||
            header[16].toInt() !in 2..3 || header[17].toInt() != 0) {
            throw IOException("This image needs an ARM64 (AArch64) Linux ELF executable at /bin/sh.")
        }
    }
}
