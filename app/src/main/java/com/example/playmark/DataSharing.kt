package com.example.playmark

import android.content.Context
import android.util.Log
import androidx.work.*
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

internal const val PREF_SHARE = "shareData"
internal const val PREF_WIFI_ONLY = "shareWifiOnly"
private const val WORK_NAME = "upload"

/**
 * "Help improve Playmark" covers this and the usage statistics (Metrics.kt).
 * Sharing of the training data, only if the user agreed. Each package waits in a file until the
 * server has received it: the server may be off for days.
 */
class DataSharing(private val context: Context) {
    private val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)
    private val queue = File(context.noBackupFilesDir, "upload")

    /** False if this build has no server to send to: then the setting is not shown. */
    val available: Boolean get() = BuildConfig.UPLOAD_URL.isNotEmpty()

    val enabled: Boolean get() = available && prefs.getBoolean(PREF_SHARE, false)

    /** True by default. If false, mobile data is used too. */
    val wifiOnly: Boolean get() = prefs.getBoolean(PREF_WIFI_ONLY, true)

    fun setWifiOnly(value: Boolean) {
        prefs.edit().putBoolean(PREF_WIFI_ONLY, value).apply()
        // What is waiting must follow the new rule.
        send()
    }

    /** A random number, with nothing of the user in it: it is how their data can be found to delete it. */
    val userId: String
        get() = prefs.getString("userId", null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("userId", it).apply() }

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(PREF_SHARE, value).apply()
        if (!value) {
            // What was not sent yet stays on the phone no longer.
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            queue.deleteRecursively()
        }
    }

    fun add(runId: String, json: String) {
        if (!enabled) return
        queue.mkdirs()
        val temp = File(queue, "$runId.tmp")
        temp.writeText(json)
        if (temp.renameTo(File(queue, "$runId.json"))) send()
    }

    fun waiting(): List<File> = queue.listFiles().orEmpty().filter { it.extension == "json" }

    /** Sends what is waiting, as soon as there is a network that is allowed. Calling it again tries again at once. */
    fun send() {
        if (!enabled || waiting().isEmpty()) return
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            // "Unmetered" is Wi-Fi that is not a phone's hotspot or otherwise paid by the byte.
            .setConstraints(Constraints(
                requiredNetworkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
            ))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        // Replacing is safe: the server stores a package only once.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

class UploadWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val sharing = DataSharing(applicationContext)
        for (file in sharing.waiting()) {
            if (isStopped || !sharing.enabled) return Result.success()
            val code = try {
                postJson(BuildConfig.UPLOAD_URL, file.readBytes())
            } catch (_: IOException) {
                return Result.retry()
            }
            when (code) {
                200 -> file.delete()
                // The server will never accept it: trying again is useless.
                400, 413 -> {
                    Log.w("Playmark", "The server refused a package (HTTP $code).")
                    file.delete()
                }
                else -> return Result.retry()
            }
        }
        return Result.success()
    }
}

/** Sends the JSON and returns the HTTP code of the answer. */
internal fun postJson(url: String, body: ByteArray): Int {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return connection.responseCode
    } finally {
        connection.disconnect()
    }
}

/** A new id in the form of a PocketBase record id: 15 characters. */
fun newRecordId(): String = UUID.randomUUID().toString().replace("-", "").take(15)
