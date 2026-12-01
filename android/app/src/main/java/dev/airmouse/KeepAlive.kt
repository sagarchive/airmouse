package dev.airmouse

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps the computer link alive while AirMouse is in the background or the screen is off.
 * Android's HID service unregisters any app less important than "visible"
 * (HidDeviceService: importance > IMPORTANCE_VISIBLE). A foreground service ranks above that.
 * It holds no state and does no work: its existence alone keeps the registration.
 */
class KeepAlive : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val n = build(this, "AirMouse is connected", intent?.getStringExtra(EXTRA_NAME)?.let { "Ready for $it · tap to open" } ?: "Tap to open")
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(ID, n)
        running = true
        return START_NOT_STICKY // after a process kill there is no registration left to keep
    }

    override fun onDestroy() { running = false; super.onDestroy() }

    companion object {
        private const val CHANNEL = "link"
        private const val ID = 1
        private const val ACTION_STOP = "stop"
        private const val EXTRA_NAME = "name"

        /** True while the service is in the foreground (same process as the activity). */
        @Volatile var running = false
            private set

        private fun build(ctx: Context, title: String, text: String): Notification {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Connection", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while AirMouse keeps your computer connected"
            })
            val open = PendingIntent.getActivity(ctx, 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(ctx, 1,
                Intent(ctx, KeepAlive::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setColor(LIGHT.acc)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, "Disconnect", stop).build())
                .setOngoing(true)
                .build()
        }

        /** Starts the service, or just updates its text when it already runs (works from the background too). */
        fun start(ctx: Context, computer: String?) {
            if (running) return show(ctx, "AirMouse is connected", computer?.let { "Ready for $it · tap to open" } ?: "Tap to open")
            runCatching { ctx.startForegroundService(Intent(ctx, KeepAlive::class.java).putExtra(EXTRA_NAME, computer)) }
        }

        /** Updates the running service's notification; does nothing when the service is not running. */
        fun show(ctx: Context, title: String, text: String) {
            if (!running) return
            ctx.getSystemService(NotificationManager::class.java).notify(ID, build(ctx, title, text))
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, KeepAlive::class.java)) }
    }
}
