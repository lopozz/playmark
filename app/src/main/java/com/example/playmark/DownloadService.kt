package com.example.playmark

import android.app.*
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.io.File
import kotlinx.coroutines.MainScope

class PlaymarkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Data may be waiting since the server was off: try again when the app is opened.
        DataSharing(this).send()
        Feedback(this).send()
        Metrics(this).appStarted()
        AnswerCache.prune(cacheDir)
    }

    val downloads by lazy { ModelDownloads(ModelDownloader(File(filesDir, "models")), MainScope(), this) }
    val noteCreation by lazy { NoteCreation(downloads, MainScope(), this) }
}

class DownloadService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("models", "Model downloads", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        startForeground(1, NotificationCompat.Builder(this, "models")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading the Playmark model")
            .setContentText("Tap to see progress").setContentIntent(open)
            .setOngoing(true).setProgress(0, 0, true).build())
        val downloads = (application as PlaymarkApp).downloads
        val model = intent?.getStringExtra("model")?.let(EmbeddingModels::byId)
        if (model == null) stopSelf(startId)
        else downloads.startInService(model) { stopSelf() }
        return START_REDELIVER_INTENT
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val downloads = (application as PlaymarkApp).downloads
        EmbeddingModels.all.forEach(downloads::cancel)
        stopSelf()
    }
}
