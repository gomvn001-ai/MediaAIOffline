package com.mediaaioffline.app

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.IBinder

/** Foreground-service shell. Connect the real job runner before enabling production processing. */
class ProcessingService : Service() {
    override fun onCreate() { super.onCreate(); createChannel() }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Media AI Offline")
            .setContentText("Dịch vụ xử lý nền đã được khởi tạo")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true).build()
        startForeground(7, notification)
        return START_NOT_STICKY
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Media processing", NotificationManager.IMPORTANCE_LOW))
    }
    override fun onBind(intent: Intent?): IBinder? = null
    companion object { private const val CHANNEL = "media_ai_processing" }
}
