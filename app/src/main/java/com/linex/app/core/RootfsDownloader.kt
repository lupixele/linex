package com.linex.app.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import com.linex.app.data.DistroType
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class SetupProgress(val fraction: Float, val message: String, val stage: String)

class RootfsDownloader(private val storageEngine: StorageEngine, private val client: OkHttpClient = defaultClient,
                       private val appVersion: String = "unknown") {
    companion object {
        private const val TAG = "RootfsDownloader"
        private val installationLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(180, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()
        }
    }

    private suspend fun download(url: String, destFile: File, onProgress: (Float) -> Unit,
                         instanceId: String, pin: String): Boolean = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        fun digest(file: File): String {
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    context.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    sha.update(buffer, 0, count)
                }
            }
            return sha.digest().joinToString("") { "%02x".format(it) }
        }
        if (DownloadReceipt.matches(destFile, url, ::digest, pin)) {
            AppLogger.log(TAG, "Reusing verified download (${destFile.length()} bytes)", instanceId)
            onProgress(1f)
            return@withContext true
        }
        val parent = destFile.parentFile ?: throw IOException("Download directory missing")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create download directory")
        val partial = File(destFile.path + ".download")
        val receivedDigest = MessageDigest.getInstance("SHA-256")
        val call = client.newCall(Request.Builder().url(url).header("User-Agent", "Linex/$appVersion").build())
        AppLogger.log(TAG, "Downloading $url", instanceId)
        try {
            coroutineScope {
                // Closing the HTTP call unblocks a socket read immediately when setup is cancelled.
                val cancelWatcher = launch(Dispatchers.IO) {
                    try { awaitCancellation() } finally { call.cancel() }
                }
                try {
                    call.execute().use { response ->
                        AppLogger.log(TAG, "HTTP ${response.code}", instanceId)
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code}: ${response.message}")
                        val body = response.body ?: throw IOException("Server returned an empty response")
                        val length = body.contentLength()
                        var received = 0L
                        body.byteStream().use { input ->
                            partial.outputStream().buffered().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    context.ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                    receivedDigest.update(buffer, 0, count)
                                    received += count
                                    onProgress(if (length > 0) (received.toFloat() / length).coerceIn(0f, 1f) else -1f)
                                }
                            }
                        }
                        if (received == 0L || (length >= 0 && received != length)) throw IOException("Incomplete download: $received of $length bytes")
                    }
                } finally { cancelWatcher.cancel() }
            }
            context.ensureActive()
            val hash = receivedDigest.digest().joinToString("") { "%02x".format(it) }
            if (hash != pin) throw IOException("Image checksum mismatch. Installation stopped.")
            java.nio.file.Files.move(partial.toPath(), destFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            DownloadReceipt.write(destFile, url, hash)
            AppLogger.log(TAG, "Download complete (${destFile.length()} bytes); unpacking next", instanceId)
            onProgress(1f)
            true
        } catch (e: Exception) {
            partial.delete()
            context.ensureActive()
            if (e is CancellationException) throw e
            AppLogger.log(TAG, "Download failed: ${e.message}", instanceId)
            throw e
        }
    }

    /** Source identity comes from the instance. A document is required only for a local installation. */
    fun install(instanceId: String, distro: DistroType,
                openArchive: (() -> java.io.InputStream)? = null): Flow<SetupProgress> = channelFlow {
      require(distro != DistroType.DEBIAN_TRIXIE_VM) { "Use the VM installer for disk images" }
      require((distro == DistroType.LOCAL_ROOTFS) == (openArchive != null)) { "Choose the root filesystem archive again." }
      installationLocks.getOrPut(storageEngine.getInstanceDirectory(instanceId).absolutePath) { Mutex() }.withLock {
        if (!android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
            throw IOException("These Linux images require an ARM64 Android device. No download was started.")
        }
        if (storageEngine.isInstanceInitialized(instanceId)) {
            AppLogger.log(TAG, "Instance is already installed", instanceId)
            send(SetupProgress(1f, "Root filesystem ready", "Ready"))
            return@withLock
        }
        val dir = storageEngine.getInstanceDirectory(instanceId)
        if (openArchive != null) {
            val local = File(dir, "import.tar")
            try {
                val ctx = currentCoroutineContext()
                send(SetupProgress(-1f, "Reading selected file", "Importing"))
                coroutineScope {
                    openArchive().use { input ->
                        val closer = launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            try { awaitCancellation() } finally { runCatching { input.close() } }
                        }
                        try {
                            LocalArchive.copy(input, local, { ctx.ensureActive() }) { mb ->
                                trySend(SetupProgress(-1f, "Copied $mb MiB", "Importing"))
                            }
                        } finally { closer.cancel() }
                    }
                }
                storageEngine.extractRootfs(local, storageEngine.getRootfsDirectory(instanceId), imported = true) { f, msg ->
                    trySend(SetupProgress(f, msg, "Extracting"))
                }
            } finally {
                local.delete()
            }
            if (!storageEngine.isInstanceInitialized(instanceId)) throw IOException("Imported root filesystem is incomplete")
            send(SetupProgress(1f, "Root filesystem ready", "Ready"))
            return@withLock
        }
        val archive = File(dir, "rootfs.tar.gz")
        send(SetupProgress(-1f, "Checking the saved archive before reuse", "Checking download"))
        var checkpoint = -1
        var lastUiPercent = Int.MIN_VALUE
        require(distro.sha256.length == 64) { "Missing image checksum" }
        download(distro.rootfsDownloadUrl, archive, { progress ->
            val percent = (progress * 100).toInt()
            if (percent >= 0 && percent / 10 != checkpoint) {
                checkpoint = percent / 10
                AppLogger.log(TAG, "Download $percent%", instanceId)
            }
            if (percent != lastUiPercent) {
                trySend(SetupProgress(progress, "Downloading Linux archive", "Downloading"))
                lastUiPercent = percent
            }
        }, instanceId, distro.sha256)
        send(SetupProgress(-1f, "Preparing extraction", "Extracting"))
        storageEngine.extractRootfs(archive, storageEngine.getRootfsDirectory(instanceId)) { progress, message ->
            trySend(SetupProgress(progress, message, "Extracting"))
        }
        if (!storageEngine.isInstanceInitialized(instanceId)) throw IOException("Setup finished without a valid root filesystem")
        if (archive.delete()) File(archive.path + ".complete").delete()
        AppLogger.log(TAG, "Installation complete; ready to start", instanceId)
        send(SetupProgress(1f, "Root filesystem ready", "Ready"))
      }
    }.flowOn(Dispatchers.IO)
}
