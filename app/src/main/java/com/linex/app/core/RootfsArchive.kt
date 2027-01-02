package com.linex.app.core

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.CompressorStreamFactory
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Android system tar lacks consistent compression support. Extract in process instead. */
internal object RootfsArchive {
    data class Progress(val entries: Int, val bytesRead: Long, val totalBytes: Long, val phase: String)

    internal fun validateArchiveName(name: String, separator: String) {
        // Backslashes are literal filename characters on Android/Linux (including
        // systemd's escaped unit names). Reject them only on non-POSIX hosts.
        if (name.contains('\u0000') || (separator != "/" && name.contains('\\'))) {
            throw IOException("Invalid archive path: $name")
        }
    }

    internal fun relativeSymlinkTarget(parent: Path, target: Path): Path {
        val relative = parent.relativize(target)
        return if (relative.toString().isEmpty()) parent.fileSystem.getPath(".") else relative
    }

    private fun entryPath(root: Path, name: String): Path {
        validateArchiveName(name, root.fileSystem.separator)
        val relative = name.trimStart('/')
        if (relative.split('/').any { it == ".." }) throw IOException("Unsafe archive path: $name")
        val path = root.resolve(relative).normalize()
        if (!path.startsWith(root)) throw IOException("Archive path escapes root: $name")
        return path
    }

    private fun checked(root: Path, path: Path): Path {
        if (!path.toFile().canonicalFile.toPath().startsWith(root)) throw IOException("Archive link escapes root: $path")
        return path
    }

    fun extract(archive: File, destination: File, checkCancelled: () -> Unit = {},
                permissions: (File, Int) -> Unit = { _, _ -> }, progress: (Int) -> Unit = {},
                onArchiveProgress: (Progress) -> Unit = {}, imported: Boolean = false) {
        destination.mkdirs()
        val root = destination.canonicalFile.toPath()
        val hardLinks = mutableListOf<Pair<Path, Path>>()
        var entries = 0
        var lastParent: Path? = null
        var expanded = 0L
        val limit = if (imported) minOf(destination.usableSpace - 256L * 1048576, 16L shl 30) else Long.MAX_VALUE
        fun account(size: Long) {
            if (size < 0 || size > limit - expanded) throw IOException("Root filesystem exceeds available space or 16 GiB.")
            expanded += size
        }
        var bytesRead = 0L
        var lastReport = 0L
        fun report(phase: String = "Extracting", force: Boolean = false) {
            val now = System.nanoTime()
            if (force || now - lastReport >= 1_000_000_000L) {
                onArchiveProgress(Progress(entries, bytesRead, archive.length(), phase))
                lastReport = now
            }
        }
        report(force = true)
        val counted = object : java.io.FilterInputStream(archive.inputStream()) {
            override fun read(): Int = `in`.read().also { if (it >= 0) bytesRead++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                `in`.read(b, off, len).also { if (it > 0) bytesRead += it }
            override fun skip(n: Long): Long = `in`.skip(n).also { bytesRead += it }
        }
        counted.buffered(128 * 1024).use { raw ->
            raw.mark(16)
            val signature = ByteArray(6)
            val count = raw.read(signature)
            raw.reset()
            val compressed = count >= 2 && (
                (signature[0] == 0x1f.toByte() && signature[1] == 0x8b.toByte()) ||
                (signature[0] == 0xfd.toByte() && signature[1] == 0x37.toByte()) ||
                (signature[0] == 'B'.code.toByte() && signature[1] == 'Z'.code.toByte()))
            val stream = if (compressed) CompressorStreamFactory(true, 128 * 1024).createCompressorInputStream(raw) else raw
            TarArchiveInputStream(stream).use { tar ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkCancelled()
                    val entry = tar.nextEntry ?: break
                    if (imported) {
                        if (entries >= 1_000_000 || entry.isSparse || !entry.isCheckSumOK)
                            throw IOException("Unsupported or damaged tar entry. Choose a standard Linux rootfs tar.")
                        account(entry.size)
                    }
                    if (!tar.canReadEntryData(entry)) throw IOException("Unsupported archive entry: ${entry.name}")
                    val path = checked(root, entryPath(root, entry.name))
                    if (path == root) continue
                    if (path.parent != lastParent) {
                        if (imported) {
                            // Never place another archive entry through a previously extracted alias.
                            var parent = path.parent
                            while (parent != root) {
                                if (Files.isSymbolicLink(parent)) throw IOException("Archive writes through a link: ${entry.name}")
                                parent = parent.parent
                            }
                        }
                        Files.createDirectories(checked(root, path.parent))
                        lastParent = path.parent
                    }
                    when {
                        entry.isDirectory -> {
                            if (imported && Files.isSymbolicLink(path)) throw IOException("Directory replaces a link: ${entry.name}")
                            Files.createDirectories(path)
                            permissions(path.toFile(), entry.mode or 0x1c0)
                        }
                        entry.isSymbolicLink -> {
                            val link = entry.linkName
                            validateArchiveName(link, root.fileSystem.separator)
                            val target = if (link.startsWith('/')) root.resolve(link.trimStart('/')).normalize()
                                else path.parent.resolve(link).normalize()
                            if (!target.startsWith(root)) throw IOException("Link escapes root: ${entry.name}")
                            checked(root, target)
                            Files.deleteIfExists(path)
                            // relativize returns an empty path for X11 -> its own
                            // parent. POSIX symlink requires the literal "." instead.
                            val linkTarget = relativeSymlinkTarget(path.parent, target)
                            try {
                                Files.createSymbolicLink(path, linkTarget)
                                lastParent = null // A changed alias invalidates cached parent creation.
                            } catch (e: IOException) {
                                throw IOException("Cannot create archive symlink '${entry.name}' -> '$link' " +
                                    "(resolved target '$linkTarget'): ${e.javaClass.simpleName}: ${e.message}", e)
                            }
                        }
                        entry.isLink -> {
                            if (imported && hardLinks.size >= 65536) throw IOException("Too many hard links")
                            hardLinks.add(path to entryPath(root, entry.linkName))
                        }
                        entry.isFile -> {
                            if (Files.isSymbolicLink(path)) Files.delete(path)
                            // Already checked above; parent creation cannot introduce a symlink.
                            Files.newOutputStream(path).use { output ->
                                while (true) {
                                    checkCancelled()
                                    val read = tar.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    report()
                                }
                            }
                            permissions(path.toFile(), entry.mode or 0x180)
                        }
                        entry.isCharacterDevice || entry.isBlockDevice || entry.isFIFO -> Unit
                        else -> throw IOException("Unsupported entry: ${entry.name}")
                    }
                    entries++
                    report()
                    if (entries % 500 == 0) progress(entries)
                }
                // Read compressor trailer too, so CRC/truncation errors fail the installation.
                report("Verifying archive", true)
                while (stream.read(buffer) != -1) { checkCancelled(); report("Verifying archive") }
            }
        }
        var passes = 0
        while (hardLinks.isNotEmpty()) {
            if (imported && ++passes > 32) throw IOException("Excessive hard link nesting")
            report("Resolving hard links", true)
            checkCancelled()
            val before = hardLinks.size
            val iterator = hardLinks.iterator()
            while (iterator.hasNext()) {
                val (path, target) = iterator.next()
                checkCancelled()
                report("Resolving hard links")
                if (Files.isRegularFile(checked(root, target), NOFOLLOW_LINKS)) {
                    checked(root, path.parent)
                    Files.deleteIfExists(path)
                    try {
                        Files.createLink(path, target)
                    } catch (_: java.nio.file.FileSystemException) {
                        // Some Android kernels/SELinux policies disallow hard links in app data.
                        if (imported) account(Files.size(target))
                        Files.copy(target, path, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
                    }
                    iterator.remove()
                }
            }
            if (hardLinks.size == before) throw IOException("Archive has unresolved hard links")
        }
        if (entries == 0) throw IOException("Archive contains no rootfs files")
        progress(entries)
        report("Archive extracted", true)
    }

    fun hasShell(root: File): Boolean = listOf("bin/sh", "usr/bin/sh", "bin/bash", "usr/bin/bash").any {
        val file = File(root, it)
        file.isFile && file.length() > 0 && file.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())
    }

    fun isReady(root: File): Boolean = try {
        val marker = File(root, ".linex_initialized")
        val lines = if (marker.isFile && marker.length() <= 4096 && !Files.isSymbolicLink(marker.toPath()))
            marker.readLines() else emptyList()
        // Preserve existing installed systems; old versions used VERSION=1.0.0.
        "STATUS=READY" in lines && hasShell(root)
    } catch (_: IOException) { false }
}
