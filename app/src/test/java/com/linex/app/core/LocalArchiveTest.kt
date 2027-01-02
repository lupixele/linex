package com.linex.app.core

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import org.apache.commons.compress.archivers.tar.*

class LocalArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    private fun image(machine: Int = 183): ByteArray = ByteArray(80).apply {
        byteArrayOf(127, 69, 76, 70, 2, 1).copyInto(this)
        this[16] = 3
        this[18] = machine.toByte()
    }

    @Test fun validatesImportedArm64Archive() {
        val archive = temp.newFile()
        TarArchiveOutputStream(archive.outputStream()).use { tar ->
            val shell = image()
            tar.putArchiveEntry(TarArchiveEntry("./bin/sh").apply { size = shell.size.toLong() })
            tar.write(shell)
            tar.closeArchiveEntry()
        }
        val destination = temp.newFolder()
        val staged = temp.newFile()
        archive.inputStream().use { LocalArchive.copy(it, staged, {}, {}) }
        RootfsArchive.extract(staged, destination, imported = true)
        File(destination, "bin/sh").setExecutable(true)
        LocalArchive.validateShell(destination)
        assertFalse(RootfsArchive.isReady(destination))
    }

    @Test fun rejectsMissingTruncatedAndWrongArchitectureShell() {
        val root = temp.newFolder()
        val sh = File(root, "bin/sh")
        sh.parentFile!!.mkdirs()
        assertThrows(IOException::class.java) { LocalArchive.validateShell(root) }
        for (content in listOf(image(62), image(40), image().copyOf(18), ByteArray(80))) {
            sh.writeBytes(content)
            sh.setExecutable(true)
            assertThrows(IOException::class.java) { LocalArchive.validateShell(root) }
        }
    }

    @Test fun rejectsWritesThroughAlias() {
        val archive = temp.newFile()
        TarArchiveOutputStream(archive.outputStream()).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("bin", TarConstants.LF_SYMLINK).apply { linkName = "usr/bin" })
            tar.closeArchiveEntry()
            tar.putArchiveEntry(TarArchiveEntry("bin/sh"))
            tar.closeArchiveEntry()
        }
        val root = temp.newFolder()
        assertThrows(IOException::class.java) { RootfsArchive.extract(archive, root, imported = true) }
        assertFalse(File(root, "usr/bin/sh").exists())
    }

    @Test fun emptyAndCancelledImportsFail() {
        val stage = temp.newFile()
        assertThrows(IOException::class.java) { LocalArchive.copy(byteArrayOf().inputStream(), stage, {}, {}) }
        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            LocalArchive.copy(image().inputStream(), stage, { throw kotlinx.coroutines.CancellationException() }, {})
        }
        assertEquals(0, stage.length())
    }

    @Test fun cachedBytesMustMatchPinnedImage() {
        val file = temp.newFile().apply { writeText("content") }
        DownloadReceipt.write(file, "source", "current")
        assertFalse(DownloadReceipt.matches(file, "source", { "current" }, "different"))
        assertTrue(DownloadReceipt.matches(file, "source", { "current" }, "current"))
    }
}
