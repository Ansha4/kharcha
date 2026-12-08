package com.kharcha.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.kharcha.app.data.Db
import com.kharcha.app.data.Txn

/**
 * Android hands every notification to this service (once you grant Notification access).
 * We look at payment apps + SMS apps, and when one says money went out, we save it
 * and pop up the category picker.
 */
class PaymentListenerService : NotificationListenerService() {

    companion object {
        val PAYMENT_APPS = mapOf(
            "com.google.android.apps.nbu.paisa.user" to "GPay",
            "in.org.npci.upiapp" to "BHIM",
            "com.phonepe.app" to "PhonePe",
            "net.one97.paytm" to "Paytm",
            "com.dreamplug.androidapp" to "CRED",
            "in.amazon.mShop.android.shopping" to "Amazon Pay",
            "money.super.payments" to "super.money",
        )

        val SMS_APPS = setOf(
            "com.google.android.apps.messaging",   // Google Messages
            "com.samsung.android.messaging",       // Samsung
            "com.android.mms",                     // Xiaomi / many OEMs
            "com.android.messaging",
            "com.oneplus.mms",
            "com.coloros.mms",
            "com.truecaller",
        )

        private const val DUPLICATE_WINDOW_MS = 10 * 60 * 1000L
        private val recent = ArrayDeque<String>()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            handle(sbn)
        } catch (_: Exception) {
            // never crash the listener because of one weird notification
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return

        val source = PAYMENT_APPS[pkg]
            ?: if (pkg in SMS_APPS) "SMS"
            else if (Prefs.listenAll(this)) "Other"
            else return

        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val text = "$title. $body"

        // Apps often re-post the same notification; only handle it once.
        val signature = "$pkg|$text"
        synchronized(recent) {
            if (signature in recent) return
            recent.addLast(signature)
            while (recent.size > 50) recent.removeFirst()
        }

        val parsed = PaymentParser.parse(text) ?: return
        val db = Db.get(this)
        val now = System.currentTimeMillis()

        // GPay notification + bank SMS for the same payment → keep just one.
        if (db.isDuplicate(parsed.amount, source, now - DUPLICATE_WINDOW_MS)) return

        val txn = Txn(amount = parsed.amount, category = null, payee = parsed.payee, source = source, ts = now)
        val id = db.insert(txn)
        Popup.show(this, txn.copy(id = id))
    }
}
