package com.kharcha.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kharcha.app.data.Db
import com.kharcha.app.data.Txn
import com.kharcha.app.ui.Fmt

/** Shows the "what was this for?" popup, plus a notification as backup. */
object Popup {
    private const val CHANNEL = "payments"

    private fun notifId(id: Long) = (1000 + id).toInt()

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "New payments", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Asks you to pick a category after you pay"
                }
            )
        }
    }

    fun openIntent(ctx: Context, id: Long): Intent =
        Intent(ctx, CategorizeActivity::class.java)
            .putExtra(CategorizeActivity.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun show(ctx: Context, txn: Txn) {
        postNotification(ctx, txn)
        if (Settings.canDrawOverlays(ctx)) {
            try {
                ctx.startActivity(openIntent(ctx, txn.id))
            } catch (_: Exception) {
                // notification is still there as a fallback
            }
        }
    }

    fun cancel(ctx: Context, id: Long) {
        ctx.getSystemService(NotificationManager::class.java).cancel(notifId(id))
    }

    private fun postNotification(ctx: Context, txn: Txn) {
        ensureChannel(ctx)
        val db = Db.get(ctx)
        val cats = db.categories().associateBy { it.name }

        // Up to 3 one-tap buttons: last category used for this payee, then most used ones.
        val quick = buildList {
            db.lastCategoryForPayee(txn.payee, txn.id)?.let { add(it) }
            db.topCategories(5).forEach { if (it !in this) add(it) }
            cats.keys.forEach { if (it !in this) add(it) }
        }.filter { it in cats }.take(3)

        val title = if (txn.payee.isNotBlank()) "${Fmt.money(txn.amount)} to ${txn.payee}"
        else "${Fmt.money(txn.amount)} paid"

        val open = PendingIntent.getActivity(
            ctx, notifId(txn.id), openIntent(ctx, txn.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setContentTitle(title)
            .setContentText("What was this for? Tap to pick a category")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)

        quick.forEachIndexed { i, name ->
            val c = cats.getValue(name)
            val pi = PendingIntent.getBroadcast(
                ctx, notifId(txn.id) * 10 + i,
                Intent(ctx, ActionReceiver::class.java)
                    .putExtra(ActionReceiver.EXTRA_ID, txn.id)
                    .putExtra(ActionReceiver.EXTRA_CATEGORY, name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(ctx, R.drawable.ic_stat_rupee), "${c.emoji} ${c.name}", pi,
                ).build()
            )
        }

        try {
            ctx.getSystemService(NotificationManager::class.java).notify(notifId(txn.id), builder.build())
        } catch (_: SecurityException) {
            // notification permission not granted
        }
    }
}

/** Handles the category buttons on the notification. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_CATEGORY = "category"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        val category = intent.getStringExtra(EXTRA_CATEGORY) ?: return
        if (id < 0) return
        Db.get(ctx).setCategory(id, category)
        Popup.cancel(ctx, id)
    }
}

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kharcha", Context.MODE_PRIVATE)
    fun listenAll(ctx: Context) = sp(ctx).getBoolean("listen_all", false)
    fun setListenAll(ctx: Context, value: Boolean) = sp(ctx).edit().putBoolean("listen_all", value).apply()
}

object Perms {
    fun listener(ctx: Context) =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun notifications(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun allGood(ctx: Context) = listener(ctx) && overlay(ctx)
}
