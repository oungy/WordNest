package io.github.oungy.wordnest.data.local.settings

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import io.github.oungy.wordnest.MainActivity
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.domain.nextReminder
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val Channel = "study_reminder"
private const val Alarm = "io.github.oungy.wordnest.STUDY_REMINDER"
private const val ReminderId = 28

internal fun notificationsAvailable(ctx: Context): Boolean {
    val manager = requireNotNull(ctx.getSystemService(NotificationManager::class.java))
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(Channel)?.importance != NotificationManager.IMPORTANCE_NONE
}

// Prefer a single non-wakeup, inexact RTC alarm. Recalculate local wall time on
// delivery, time changes, app upgrades and reboot. No service or periodic worker.
internal fun scheduleReminder(context: Context, minutes: Int) {
    val app = context.applicationContext
    val enabled = minutes in 0..1439
    val receiver = ComponentName(app, ReminderReceiver::class.java)
    val pm = app.packageManager
    val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    if (pm.getComponentEnabledSetting(receiver) != state) {
        pm.setComponentEnabledSetting(receiver, state, PackageManager.DONT_KILL_APP)
    }
    val alarm = requireNotNull(app.getSystemService(AlarmManager::class.java))
    val intent = Intent(Alarm).setComponent(receiver)
    val pending = PendingIntent.getBroadcast(app, ReminderId, intent,
        PendingIntent.FLAG_IMMUTABLE or if (enabled) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)
    if (enabled) {
        val whenDue = nextReminder(ZonedDateTime.now(), minutes).toInstant().toEpochMilli()
        alarm.set(AlarmManager.RTC, whenDue, requireNotNull(pending))
    } else {
        if (pending != null) {
            alarm.cancel(pending)
            pending.cancel()
        }
        requireNotNull(app.getSystemService(NotificationManager::class.java)).cancel(ReminderId)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesStore(app).appearance.first()
                if (prefs.reminderMinutes !in 0..1439) return@launch
                scheduleReminder(app, prefs.reminderMinutes)
                if (intent.action == Alarm) notifyUser(app, prefs.language)
            } catch (_: SecurityException) {
                // Notification permission or the channel may have changed in the background.
            } finally {
                token.finish()
            }
        }
    }

    private fun notifyUser(app: Context, language: String) {
        if (!notificationsAvailable(app)) return
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val display = if (language.isEmpty()) app else app.createConfigurationContext(
            Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        val manager = requireNotNull(app.getSystemService(NotificationManager::class.java))
        manager.createNotificationChannel(NotificationChannel(
            Channel, display.getString(R.string.reminder), NotificationManager.IMPORTANCE_LOW))
        val open = Intent(app, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(app, ReminderId, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(app, Channel)
            .setSmallIcon(R.drawable.ic_book_notification)
            .setContentTitle(display.getString(R.string.reminder))
            .setContentText(display.getString(R.string.reminder_body))
            .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true)
            .setTimeoutAfter(6L * 60 * 60 * 1000).build()
        manager.notify(ReminderId, notification)
    }
}
