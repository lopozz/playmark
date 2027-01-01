package com.example.playmark

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.work.*
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.*

private const val PREF_ID = "statsId"
private const val PREF_DAY = "statsDay"
private const val PREF_RUNNING = "statsRunning"
private const val PREF_SETUP = "statsSetup"
private const val WORK_NAME = "events"
private const val BATCH = 100

/**
 * Usage statistics, only if the user agreed: what happened, never which video or which words.
 * Each event waits in a file until the server has it. While the user has not agreed, every call
 * here does nothing.
 */
class Metrics(private val context: Context) {
    private val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)
    private val queue = File(context.noBackupFilesDir, "events")

    /** False if this build has no server to send to: then the user is not asked. */
    val available: Boolean get() = BuildConfig.UPLOAD_URL.isNotEmpty()

    val enabled: Boolean get() = available && prefs.getBoolean(PREF_SHARE, false)

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(PREF_SHARE, value).apply()
        if (value) {
            appOpened()
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            queue.deleteRecursively()
            prefs.edit().remove(PREF_ID).remove(PREF_DAY).remove(PREF_RUNNING).remove(PREF_SETUP).apply()
        }
    }

    fun track(name: String, details: Map<String, Any?> = emptyMap()) {
        if (!enabled) return
        // Statistics must never get in the way of the app.
        runCatching {
            val id = newRecordId()
            val user = prefs.getString(PREF_ID, null)
                ?: UUID.randomUUID().toString().also { prefs.edit().putString(PREF_ID, it).apply() }
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            val memory = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
            val phone = Phone(
                version, "${Build.MANUFACTURER} ${Build.MODEL}", Build.VERSION.RELEASE,
                Build.SUPPORTED_ABIS.first(), memoryGb(memory.totalMem),
            )
            queue.mkdirs()
            val temp = File(queue, "$id.tmp")
            temp.writeText(eventPackage(id, name, Instant.now().toString(), user, phone, details).toString())
            if (temp.renameTo(File(queue, "$id.json"))) send()
        }
    }

    /** Counted once a day. */
    fun appOpened() {
        val today = LocalDate.now().toString()
        if (!enabled || prefs.getString(PREF_DAY, null) == today) return
        prefs.edit().putString(PREF_DAY, today).apply()
        track("app_opened")
    }

    /** The first setup: its end is counted only if its start was. */
    fun setupStarted() {
        if (!enabled) return
        prefs.edit().putBoolean(PREF_SETUP, true).apply()
        track("setup_started")
    }

    fun setupFinished() {
        if (!enabled || !prefs.getBoolean(PREF_SETUP, false)) return
        prefs.edit().remove(PREF_SETUP).apply()
        track("setup_finished")
    }

    fun runStarted(source: String) {
        if (!enabled) return
        prefs.edit().putBoolean(PREF_RUNNING, true).apply()
        track("run_started", mapOf("source" to source))
    }

    fun runEnded() = prefs.edit().remove(PREF_RUNNING).apply()

    /** Called when the app's process starts: a run still marked as going on was cut off. */
    fun appStarted() {
        if (prefs.getBoolean(PREF_RUNNING, false)) {
            runEnded()
            track("run_interrupted")
        }
        send(now = true)
    }

    fun waiting(): List<File> = queue.listFiles().orEmpty().filter { it.extension == "json" }

    /** Calling it with `now` also applies a change of "Wi-Fi only" to what is waiting. */
    fun send(now: Boolean = false) {
        if (!enabled || waiting().isEmpty()) return
        val request = OneTimeWorkRequestBuilder<EventsWorker>()
            .setConstraints(Constraints(
                requiredNetworkType = if (prefs.getBoolean(PREF_WIFI_ONLY, true)) NetworkType.UNMETERED
                else NetworkType.CONNECTED,
            ))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            // A short wait, so that several events go together.
            .setInitialDelay(if (now) 0 else 2, TimeUnit.MINUTES)
            .build()
        val policy = if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }
}

class Phone(val appVersion: String, val device: String, val android: String, val processor: String, val memoryGb: Int)

/** Android reports a bit less than the phone is sold with, so round up. */
fun memoryGb(bytes: Long): Int = ((bytes + (1L shl 30) - 1) shr 30).toInt()

/** See backend/pb_hooks/events.pb.js. */
fun eventPackage(
    id: String, name: String, time: String, user: String, phone: Phone, details: Map<String, Any?>,
): JsonObject = buildJsonObject {
    put("id", id)
    put("name", name)
    put("time", time)
    put("user", user)
    put("app_version", phone.appVersion)
    put("device", phone.device)
    put("android", phone.android)
    put("processor", phone.processor)
    put("memory_gb", phone.memoryGb)
    putJsonObject("details") {
        for ((key, value) in details) {
            when (value) {
                null -> Unit
                is Number -> put(key, value)
                is Boolean -> put(key, value)
                else -> put(key, value.toString())
            }
        }
    }
}

class EventsWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val metrics = Metrics(applicationContext)
        val url = BuildConfig.UPLOAD_URL.substringBeforeLast('/') + "/events"
        while (!isStopped && metrics.enabled) {
            val files = metrics.waiting().take(BATCH)
            if (files.isEmpty()) break
            val body = files.joinToString(",", "{\"events\":[", "]}") { it.readText() }
            val code = try {
                postJson(url, body.toByteArray())
            } catch (_: IOException) {
                return Result.retry()
            }
            // 400 and 413 will never be accepted: trying again is useless.
            if (code != 200 && code != 400 && code != 413) return Result.retry()
            files.forEach { it.delete() }
        }
        return Result.success()
    }
}
