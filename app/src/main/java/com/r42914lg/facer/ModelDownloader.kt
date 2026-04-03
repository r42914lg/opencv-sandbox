package com.r42914lg.facer

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.r42914lg.facer.ModelDownloadWorker.Companion.MODEL_NAME
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class ModelDownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val client = OkHttpClient()

    override suspend fun doWork(): Result {
        val model = inputData.getString("DOWNLOAD_TYPE") ?: MODEL_NAME
        val url = MODEL_URL

        val modelFile = File(
            applicationContext.getExternalFilesDir(null),
            model
        )

        val tempFile = File(modelFile.absolutePath + ".part")

        val downloadedBytes = if (tempFile.exists()) tempFile.length() else 0

        val request = Request.Builder()
            .url(url)
            .apply {
                if (downloadedBytes > 0) {
                    header("Range", "bytes=$downloadedBytes-")
                }
            }
            .build()

        val response = client.newCall(request).execute()

        if (!response.isSuccessful) return Result.retry()

        val body = response.body ?: return Result.retry()
        val totalLength = body.contentLength() + downloadedBytes

        body.byteStream().use { input ->
            FileOutputStream(tempFile, true).use { output ->
                val buffer = ByteArray(8192)

                var downloaded = downloadedBytes
                var read: Int

                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    downloaded += read
                    setProgress(
                        workDataOf("progress" to
                            if (totalLength > 0) {
                                (downloaded * 100 / totalLength).toInt()
                            } else {
                                -1
                            }
                        )
                    )
                }
            }
        }

        tempFile.renameTo(modelFile)

        val sha = sha256(modelFile)
        val originalSha = MODEL_SHA256
        if (sha != originalSha) {
            modelFile.delete()
            return Result.failure(
                workDataOf("error" to "Checksum mismatch")
            )
        }

        return Result.success()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MODEL_NAME = "moondream2.gguf"
        const val MODEL_URL = "https://huggingface.co/moondream/moondream2-gguf/resolve/main/moondream2-text-model-f16.gguf"
        const val MODEL_SHA256 = "4e17e9107fb8781629b3c8ce177de57ffeae90fe14adcf7b99f0eef025889696"
    }
}

fun startModelDownload(context: Context, workName: String) {
    val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
        .setInputData(workDataOf("DOWNLOAD_TYPE" to workName))
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        ).build()

    WorkManager
        .getInstance(context)
        .enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.KEEP,
            request
        )
}

fun initAnalyzer(context: Context, owner: LifecycleOwner) {
    WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkLiveData(MODEL_NAME)
        .observe(owner) { list ->
            list.firstOrNull()?.let { work ->
                val progress = work.progress.getInt("progress", 0)
                // update UI... "Download main model in progress - $progress %"
                if (work.state == WorkInfo.State.SUCCEEDED) {
                    // happy path
                }
                if (work.state == WorkInfo.State.FAILED) {
                    // failure
                }
            }
        }
}