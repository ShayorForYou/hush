package app.hush

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.RemoteViews

/** A silent notification while hiding is on. It can be swiped away, and comes back only when something changes. */
class Notice(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    val isAllowed: Boolean
        get() = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** [held] are the settings Hush keeps hidden right now. */
    fun show(showing: Set<Mode>, held: Set<Mode>) {
        if (!isAllowed) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "While hiding", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val title = context.getString(R.string.hiding)
        fun view(layout: Int) = RemoteViews(context.packageName, layout).apply {
            setOnClickPendingIntent(R.id.stop, send(STOP, null))
        }
        val large = view(R.layout.notice_large)
        for (mode in Mode.entries) large.addView(R.id.modes, tile(mode, visible = mode in showing, hidden = mode in held))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(title)
            .setCustomContentView(view(R.layout.notice))
            .setCustomBigContentView(large)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setContentIntent(open)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(ID, notification)
    }

    fun clear() = manager.cancel(ID)

    /** A setting that was off all along has nothing to switch. */
    private fun tile(mode: Mode, visible: Boolean, hidden: Boolean): RemoteViews {
        val layout = if (visible) R.layout.notice_visible else if (hidden) R.layout.notice_hidden else R.layout.notice_off
        return RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.name, mode.short)
            setContentDescription(R.id.tile, mode.title + if (visible) ", visible. Hide it" else if (hidden) ", hidden. Show it" else ", off")
            if (visible || hidden) setOnClickPendingIntent(R.id.tile, send(if (visible) HIDE else SHOW, mode))
        }
    }

    private fun send(action: String, mode: Mode?): PendingIntent {
        val intent = Intent(context, NoticeReceiver::class.java).setAction(action).putExtra(MODE, mode?.name)
        return PendingIntent.getBroadcast(context, mode?.ordinal ?: Mode.entries.size, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        private const val ID = 1
        private const val CHANNEL = "hiding"
        const val STOP = "app.hush.STOP"
        const val HIDE = "app.hush.HIDE"
        const val SHOW = "app.hush.SHOW"
        const val MODE = "mode"
    }
}

/** The buttons in the notification. Also brings it back after a restart or an update, which both remove it. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val engine = context.engine
        val mode = Mode.entries.find { it.name == intent.getStringExtra(Notice.MODE) }
        runCatching {
            when (intent.action) {
                Notice.STOP -> engine.stop()
                Notice.HIDE -> if (mode != null) engine.choose(mode, hide = true)
                Notice.SHOW -> if (mode != null) engine.show(mode)
                Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> engine.announce()
            }
        }.onFailure { Log.e("Hush", "Could not change the settings", it) }
    }
}
