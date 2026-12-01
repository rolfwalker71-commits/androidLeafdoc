package ch.rolfwalker.leafdoc.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import ch.rolfwalker.leafdoc.R
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.core.tr
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.ui.MainActivity

/**
 * Reports new documents in the inbox when the background sync finds some. All local: there is no push server,
 * the notification is created on the device whenever Android gives the app time to sync (every 30 minutes or so).
 */
object InboxNotifier {
    const val CHANNEL = "inbox"

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Neue Dokumente", "New documents"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = tr("Meldet neue Dokumente in der Inbox", "Reports new documents in the inbox")
            setShowBadge(true)
        })
    }

    fun isAuthorized(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun key(account: String) = "knownInbox.$account"

    /** Remembers the current state without reporting (when switching on and on the first sync) */
    fun markKnown(docs: List<Doc>, account: String) = Prefs.set(key(account), docs.joinToString(",") { "${it.id}" })

    private val appInForeground: Boolean get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    /** Compares the inbox with the last known state and reports new documents when the app is not in the foreground. */
    fun evaluate(ctx: Context, inbox: List<Doc>, account: String, enabled: Boolean, correspondentName: (Int?) -> String?) {
        val current = inbox.map { it.id }.toSet()
        val known = Prefs.string(key(account))?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet()
        markKnown(inbox, account)
        val nm = NotificationManagerCompat.from(ctx)
        if (!enabled) { nm.cancel(NOTIFICATION_ID); return }
        if (current.isEmpty()) { nm.cancel(NOTIFICATION_ID); return }
        if (known == null || appInForeground || !isAuthorized(ctx)) return
        val fresh = inbox.filter { it.id !in known }.sortedByDescending { it.added }
        if (fresh.isEmpty()) return

        val (title, body, link) = if (fresh.size == 1) {
            val d = fresh.first()
            Triple(d.title, listOfNotNull(correspondentName(d.correspondent), L("Neu in der Inbox")).joinToString(" · "), "leafdoc://document/${d.id}")
        } else {
            Triple(L("%d neue Dokumente in der Inbox", fresh.size), fresh.take(3).joinToString(", ") { it.title }, "leafdoc://inbox")
        }
        show(ctx, title, body, link, current.size)
    }

    private const val NOTIFICATION_ID = 4711

    @android.annotation.SuppressLint("MissingPermission")
    fun show(ctx: Context, title: String, body: String, link: String, badge: Int) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link), ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, link.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_leaf)
            .setColor(0xFF1F9E57.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setNumber(badge)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        if (isAuthorized(ctx)) NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
    }
}
