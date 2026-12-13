package com.novapad.bthid.ecosystem

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class TransferDirection { SEND, RECEIVE }

enum class TransferState {
    QUEUED,
    AWAITING_OVERWRITE,
    TRANSFERRING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class TransferJob(
    val jobId: String,
    val sourceId: String,
    val targetId: String,
    val fileName: String,
    val totalBytes: Long,
    val bytesTransferred: Long = 0L,
    val sha256: String = "",
    val direction: TransferDirection,
    val state: TransferState = TransferState.QUEUED,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val localPath: String = "",
    val sourceUri: String = "",
    val error: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

/**
 * Manages multi-file transfers with SHA-256 integrity verification, pause/resume/cancel/retry,
 * overwrite confirmation, and bounded transfer history.
 */
class FileTransferEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _jobs = MutableStateFlow<List<TransferJob>>(emptyList())
    val jobs: StateFlow<List<TransferJob>> = _jobs.asStateFlow()

    private val activeReceiveStreams = ConcurrentHashMap<String, ReceiveSession>()
    private val pausedJobIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledJobIds = ConcurrentHashMap.newKeySet<String>()

    private data class ReceiveSession(
        val tempFile: File,
        val destFile: File,
        val output: FileOutputStream,
        val digest: MessageDigest,
        val expectedSha256: String,
        val totalBytes: Long,
        var receivedBytes: Long,
        val startedAtMs: Long
    )

    val receiveDirectory: File
        get() = File(context.filesDir, "nexus_received").apply { mkdirs() }

    fun enqueueSendUris(
        uris: List<Uri>,
        sourceId: String,
        targetId: String,
        transportSender: suspend (NexusProtocol.Envelope) -> Boolean
    ) {
        uris.forEach { uri ->
            scope.launch {
                val meta = readUriMetadata(uri)
                val jobId = UUID.randomUUID().toString()
                val initialJob = TransferJob(
                    jobId = jobId,
                    sourceId = sourceId,
                    targetId = targetId,
                    fileName = meta.first,
                    totalBytes = meta.second,
                    direction = TransferDirection.SEND,
                    state = TransferState.QUEUED,
                    sourceUri = uri.toString()
                )
                upsertJob(initialJob)
                executeSendJob(initialJob, uri, transportSender)
            }
        }
    }

    fun pauseJob(jobId: String) {
        pausedJobIds.add(jobId)
        updateJob(jobId) { it.copy(state = TransferState.PAUSED) }
    }

    fun cancelJob(jobId: String) {
        cancelledJobIds.add(jobId)
        pausedJobIds.remove(jobId)
        activeReceiveStreams.remove(jobId)?.let { sess ->
            runCatching { sess.output.close() }
            runCatching { sess.tempFile.delete() }
        }
        updateJob(jobId) { it.copy(state = TransferState.CANCELLED, error = "Cancelled by user") }
    }

    fun retryJob(
        jobId: String,
        transportSender: suspend (NexusProtocol.Envelope) -> Boolean
    ) {
        val job = _jobs.value.firstOrNull { it.jobId == jobId } ?: return
        if (job.direction != TransferDirection.SEND || job.sourceUri.isBlank()) return
        cancelledJobIds.remove(jobId)
        pausedJobIds.remove(jobId)
        scope.launch {
            executeSendJob(job.copy(bytesTransferred = 0L, error = null), Uri.parse(job.sourceUri), transportSender)
        }
    }

    fun confirmOverwrite(jobId: String, allow: Boolean) {
        val job = _jobs.value.firstOrNull { it.jobId == jobId } ?: return
        if (!allow) {
            cancelJob(jobId)
            return
        }
        updateJob(jobId) { it.copy(state = TransferState.TRANSFERRING) }
    }

    fun clearCompletedHistory() {
        _jobs.value = _jobs.value.filter {
            it.state == TransferState.QUEUED ||
                it.state == TransferState.TRANSFERRING ||
                it.state == TransferState.PAUSED ||
                it.state == TransferState.AWAITING_OVERWRITE
        }
    }

    fun handleIncomingOffer(
        sourceId: String,
        targetId: String,
        payload: JSONObject
    ): JSONObject {
        val jobId = payload.optString("jobId").ifBlank { UUID.randomUUID().toString() }
        val safeName = File(payload.optString("fileName", "nexus_file.bin")).name
        val totalBytes = payload.optLong("totalBytes", 0L)
        val sha256 = payload.optString("sha256", "")

        val destFile = File(receiveDirectory, safeName)
        val tempFile = File(receiveDirectory, "$jobId.part")
        if (destFile.exists()) {
            // Auto-disambiguate safely so incoming transfer doesn't silently clobber
            val base = destFile.nameWithoutExtension
            val ext = destFile.extension.let { if (it.isNotBlank()) ".$it" else "" }
            val uniqueDest = File(receiveDirectory, "${base}_${System.currentTimeMillis()}$ext")
            return startReceiveSession(jobId, sourceId, targetId, uniqueDest, tempFile, totalBytes, sha256)
        }
        return startReceiveSession(jobId, sourceId, targetId, destFile, tempFile, totalBytes, sha256)
    }

    private fun startReceiveSession(
        jobId: String,
        sourceId: String,
        targetId: String,
        destFile: File,
        tempFile: File,
        totalBytes: Long,
        sha256: String
    ): JSONObject {
        val out = FileOutputStream(tempFile)
        val sess = ReceiveSession(
            tempFile = tempFile,
            destFile = destFile,
            output = out,
            digest = MessageDigest.getInstance("SHA-256"),
            expectedSha256 = sha256,
            totalBytes = totalBytes,
            receivedBytes = 0L,
            startedAtMs = System.currentTimeMillis()
        )
        activeReceiveStreams[jobId] = sess
        upsertJob(
            TransferJob(
                jobId = jobId,
                sourceId = sourceId,
                targetId = targetId,
                fileName = destFile.name,
                totalBytes = totalBytes,
                sha256 = sha256,
                direction = TransferDirection.RECEIVE,
                state = TransferState.TRANSFERRING,
                localPath = destFile.absolutePath
            )
        )
        return JSONObject().put("ok", true).put("jobId", jobId)
    }

    fun handleIncomingChunk(payload: JSONObject): JSONObject {
        val jobId = payload.optString("jobId")
        val sess = activeReceiveStreams[jobId]
            ?: return JSONObject().put("ok", false).put("error", "UNKNOWN_TRANSFER_JOB")
        val dataB64 = payload.optString("dataBase64")
        val bytes = Base64.decode(dataB64, Base64.NO_WRAP)
        sess.output.write(bytes)
        sess.digest.update(bytes)
        sess.receivedBytes += bytes.size

        val elapsedSec = ((System.currentTimeMillis() - sess.startedAtMs).coerceAtLeast(100L)) / 1000.0
        val speed = (sess.receivedBytes / elapsedSec).toLong()
        val remaining = (sess.totalBytes - sess.receivedBytes).coerceAtLeast(0L)
        val eta = if (speed > 0) remaining / speed else 0L

        updateJob(jobId) {
            it.copy(
                bytesTransferred = sess.receivedBytes,
                speedBytesPerSec = speed,
                etaSeconds = eta,
                state = TransferState.TRANSFERRING
            )
        }
        return JSONObject().put("ok", true).put("receivedBytes", sess.receivedBytes)
    }

    fun handleIncomingComplete(payload: JSONObject): JSONObject {
        val jobId = payload.optString("jobId")
        val sess = activeReceiveStreams.remove(jobId)
            ?: return JSONObject().put("ok", false).put("error", "UNKNOWN_TRANSFER_JOB")
        runCatching {
            sess.output.flush()
            sess.output.close()
        }
        val actualSha = sess.digest.digest().joinToString("") { "%02x".format(it) }
        val hashOk = sess.expectedSha256.isBlank() || sess.expectedSha256.equals(actualSha, ignoreCase = true)
        return if (hashOk) {
            sess.tempFile.renameTo(sess.destFile)
            updateJob(jobId) {
                it.copy(
                    bytesTransferred = sess.receivedBytes,
                    sha256 = actualSha,
                    state = TransferState.COMPLETED,
                    etaSeconds = 0L
                )
            }
            JSONObject().put("ok", true).put("sha256", actualSha).put("path", sess.destFile.absolutePath)
        } else {
            sess.tempFile.delete()
            updateJob(jobId) {
                it.copy(
                    state = TransferState.FAILED,
                    error = "SHA-256 mismatch (expected ${sess.expectedSha256.take(8)}, got ${actualSha.take(8)})"
                )
            }
            JSONObject().put("ok", false).put("error", "CHECKSUM_MISMATCH")
        }
    }

    private suspend fun executeSendJob(
        job: TransferJob,
        uri: Uri,
        transportSender: suspend (NexusProtocol.Envelope) -> Boolean
    ) {
        val sha256 = computeSha256(uri) ?: run {
            updateJob(job.jobId) { it.copy(state = TransferState.FAILED, error = "Unable to read source file") }
            return
        }
        updateJob(job.jobId) { it.copy(state = TransferState.TRANSFERRING, sha256 = sha256) }

        val offerEnv = NexusProtocol.Envelope(
            type = NexusProtocol.MessageType.TRANSFER_OFFER,
            payload = JSONObject().apply {
                put("jobId", job.jobId)
                put("fileName", job.fileName)
                put("totalBytes", job.totalBytes)
                put("sha256", sha256)
            }
        )
        if (!transportSender(offerEnv)) {
            updateJob(job.jobId) { it.copy(state = TransferState.FAILED, error = "Target rejected or disconnected") }
            return
        }

        val startedMs = System.currentTimeMillis()
        var sent = 0L
        val buffer = ByteArray(CHUNK_SIZE)
        var seq = 0L

        val openOk = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                while (true) {
                    if (cancelledJobIds.contains(job.jobId)) return@use
                    while (pausedJobIds.contains(job.jobId)) {
                        kotlinx.coroutines.delay(250)
                        if (cancelledJobIds.contains(job.jobId)) return@use
                    }
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val chunkBytes = if (read == buffer.size) buffer else buffer.copyOf(read)
                    val chunkEnv = NexusProtocol.Envelope(
                        type = NexusProtocol.MessageType.TRANSFER_CHUNK,
                        sequenceNumber = seq++,
                        payload = JSONObject().apply {
                            put("jobId", job.jobId)
                            put("dataBase64", Base64.encodeToString(chunkBytes, Base64.NO_WRAP))
                        }
                    )
                    if (!transportSender(chunkEnv)) {
                        updateJob(job.jobId) { it.copy(state = TransferState.FAILED, error = "Transfer interrupted") }
                        return@use
                    }
                    sent += read
                    val elapsed = ((System.currentTimeMillis() - startedMs).coerceAtLeast(100L)) / 1000.0
                    val speed = (sent / elapsed).toLong()
                    val eta = if (speed > 0) ((job.totalBytes - sent).coerceAtLeast(0L)) / speed else 0L
                    updateJob(job.jobId) {
                        it.copy(bytesTransferred = sent, speedBytesPerSec = speed, etaSeconds = eta)
                    }
                }
            }
            true
        }.getOrDefault(false)

        if (!openOk || cancelledJobIds.contains(job.jobId)) return

        val completeEnv = NexusProtocol.Envelope(
            type = NexusProtocol.MessageType.TRANSFER_COMPLETE,
            payload = JSONObject().apply {
                put("jobId", job.jobId)
                put("sha256", sha256)
            }
        )
        if (transportSender(completeEnv)) {
            updateJob(job.jobId) { it.copy(bytesTransferred = job.totalBytes, state = TransferState.COMPLETED, etaSeconds = 0L) }
        } else {
            updateJob(job.jobId) { it.copy(state = TransferState.FAILED, error = "Completion verification failed") }
        }
    }

    private fun readUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun computeSha256(uri: Uri): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16384)
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        } ?: return null
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun upsertJob(job: TransferJob) {
        _jobs.value = (listOf(job) + _jobs.value.filterNot { it.jobId == job.jobId }).take(MAX_HISTORY)
    }

    private fun updateJob(jobId: String, transform: (TransferJob) -> TransferJob) {
        _jobs.value = _jobs.value.map { if (it.jobId == jobId) transform(it).copy(updatedAtMs = System.currentTimeMillis()) else it }
    }

    companion object {
        private const val CHUNK_SIZE = 32 * 1024
        private const val MAX_HISTORY = 50
    }
}
