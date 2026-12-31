package com.example.playmark

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat

// The longest we keep the processor awake, in case a run never ends.
private const val WAKE_LOCK_MILLIS = 2 * 60 * 60 * 1000L
private const val NOTIFICATION_ID = 2

/**
 * Tells Android that the app is busy while the notes are created: a foreground service with a
 * notification keeps the app alive in the background, and a wake lock keeps the processor working
 * with the screen off. The work itself is in NoteCreation.
 */
class NotesService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    private val creation get() = (application as PlaymarkApp).noteCreation

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("notes", "Idea creation", NotificationManager.IMPORTANCE_LOW))
        }
        startForeground(NOTIFICATION_ID, notification())
        val videoId = intent?.getStringExtra("video")
        if (videoId == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "playmark:notes")
                .apply { acquire(WAKE_LOCK_MILLIS) }
        }
        creation.startInService(videoId) { stopSelf() }
        // If Android kills the app anyway, the video stays in the list of unfinished ones.
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        // The same intent as the launcher icon, so that tapping brings back the open app.
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, "notes")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Creating ideas")
            .setContentText("Tap to see progress")
            .setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true).setProgress(0, 0, true).build()
    }

    // Swiping the app away from the recent apps stops the run.
    override fun onTaskRemoved(rootIntent: Intent?) {
        creation.cancel()
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        creation.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }
}
