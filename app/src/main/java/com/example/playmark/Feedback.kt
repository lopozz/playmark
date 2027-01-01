package com.example.playmark

import android.content.Context
import android.util.Log
import androidx.work.*
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.*

private const val WORK_NAME = "feedback"

/**
 * What the user writes with "Send feedback". Each message waits in a file until the server has
 * it. It does not depend on sharing training data: the user sends it on purpose.
 */
class Feedback(private val context: Context) {
    private val queue = File(context.noBackupFilesDir, "feedback")

    /** False if this build has no server to send to. */
    val available: Boolean get() = BuildConfig.UPLOAD_URL.isNotEmpty()

    fun add(message: String, email: String) {
        val id = newRecordId()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        queue.mkdirs()
        val temp = File(queue, "$id.tmp")
        temp.writeText(feedbackPackage(id, message, email, version, deviceSummary()))
        if (temp.renameTo(File(queue, "$id.json"))) send()
    }

    fun waiting(): List<File> = queue.listFiles().orEmpty().filter { it.extension == "json" }

    fun send() {
        if (!available || waiting().isEmpty()) return
        val request = OneTimeWorkRequestBuilder<FeedbackWorker>()
            // A few words: any network will do.
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

/** See backend/pb_hooks/feedback.pb.js. */
fun feedbackPackage(id: String, message: String, email: String, appVersion: String, device: String): String =
    buildJsonObject {
        put("id", id)
        put("message", message.trim())
        put("email", email.trim())
        put("app_version", appVersion)
        put("device", device)
    }.toString()

class FeedbackWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        // The feedback address is next to the one for the training data.
        val url = BuildConfig.UPLOAD_URL.substringBeforeLast('/') + "/feedback"
        for (file in Feedback(applicationContext).waiting()) {
            val code = try {
                postJson(url, file.readBytes())
            } catch (_: IOException) {
                return Result.retry()
            }
            when (code) {
                200 -> file.delete()
                // The server will never accept it: trying again is useless.
                400, 413 -> {
                    Log.w("Playmark", "The server refused a feedback (HTTP $code).")
                    file.delete()
                }
                else -> return Result.retry()
            }
        }
        return Result.success()
    }
}
