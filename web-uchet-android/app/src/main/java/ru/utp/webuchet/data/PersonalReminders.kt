package ru.utp.webuchet.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import ru.utp.webuchet.MainActivity
import ru.utp.webuchet.R
import java.util.Calendar

object ReminderPreferences {
    private const val PREFS = "reminder_preferences"
    private const val KEY_REMINDER_SOUND = "reminder_sound"
    private const val KEY_COMPLETION_SOUND = "completion_sound"
    private const val KEY_QUIET_HOURS = "quiet_hours"

    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun reminderSoundEnabled(context: Context): Boolean = preferences(context).getBoolean(KEY_REMINDER_SOUND, true)
    fun completionSoundEnabled(context: Context): Boolean = preferences(context).getBoolean(KEY_COMPLETION_SOUND, true)
    fun quietHoursEnabled(context: Context): Boolean = preferences(context).getBoolean(KEY_QUIET_HOURS, true)
    fun setReminderSoundEnabled(context: Context, enabled: Boolean) = preferences(context).edit().putBoolean(KEY_REMINDER_SOUND, enabled).apply()
    fun setCompletionSoundEnabled(context: Context, enabled: Boolean) = preferences(context).edit().putBoolean(KEY_COMPLETION_SOUND, enabled).apply()
    fun setQuietHoursEnabled(context: Context, enabled: Boolean) = preferences(context).edit().putBoolean(KEY_QUIET_HOURS, enabled).apply()

    fun isQuietNow(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (!quietHoursEnabled(context)) return false
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 8
    }
}

object PleasantSounds {
    fun playCompletion(context: Context) {
        if (!ReminderPreferences.completionSoundEnabled(context) || ReminderPreferences.isQuietNow(context)) return
        runCatching {
            MediaPlayer.create(context.applicationContext, R.raw.success_chime)?.also { player ->
                player.setVolume(0.55f, 0.55f)
                player.setOnCompletionListener { it.release() }
                player.start()
            }
        }
    }
}

object PersonalReminders {
    private const val ACTION_FIRE = "ru.utp.webuchet.action.PERSONAL_REMINDER"
    private const val ACTION_DONE = "ru.utp.webuchet.action.PERSONAL_REMINDER_DONE"
    private const val ACTION_SNOOZE = "ru.utp.webuchet.action.PERSONAL_REMINDER_SNOOZE"
    private const val EXTRA_REMINDER_ID = "personal_reminder_id"

    fun schedule(context: Context, reminder: PersonalReminder) {
        cancel(context, reminder.id)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            reminder.dueAt,
            pendingIntent(context, reminder.id, ACTION_FIRE),
        )
    }

    fun cancel(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, reminderId, ACTION_FIRE, PendingIntent.FLAG_NO_CREATE))
    }

    fun delete(context: Context, database: LocalDatabase, reminderId: String) {
        cancel(context, reminderId)
        database.deletePersonalReminder(reminderId)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(reminderId.hashCode())
    }

    fun rescheduleAll(context: Context, database: LocalDatabase) {
        database.listPersonalReminders().forEach { schedule(context, it) }
    }

    fun finish(context: Context, database: LocalDatabase, reminderId: String): PersonalReminder? {
        val updated = database.finishPersonalReminder(reminderId)
        if (updated == null) cancel(context, reminderId) else schedule(context, updated)
        return updated
    }

    fun snooze(context: Context, database: LocalDatabase, reminderId: String): PersonalReminder? {
        val updated = database.listPersonalReminders().firstOrNull { it.id == reminderId } ?: return null
        val snoozed = updated.copy(dueAt = System.currentTimeMillis() + 10 * 60 * 1000L)
        if (!database.updatePersonalReminderDueAt(reminderId, snoozed.dueAt)) return null
        schedule(context, snoozed)
        return snoozed
    }

    private fun pendingIntent(context: Context, reminderId: String, action: String, flags: Int = 0): PendingIntent {
        val intent = Intent(context, PersonalReminderReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("webuchet://personal-reminder/$reminderId/${action.substringAfterLast('_')}")
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val baseFlags = if (flags == 0) PendingIntent.FLAG_UPDATE_CURRENT else flags
        return PendingIntent.getBroadcast(context, reminderId.hashCode(), intent, baseFlags or PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun showNotification(context: Context, reminder: PersonalReminder) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = notificationChannelId(context)
        ensureNotificationChannel(context, manager, channelId)
        val notificationId = reminder.id.hashCode()
        val openApp = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val details = formatReminderDue(reminder.dueAt) + if (reminder.repeatRule == ReminderRepeatRule.NONE) "" else " · ${reminder.repeatRule.label.lowercase()}"
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(details)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Через 10 минут", pendingIntent(context, reminder.id, ACTION_SNOOZE))
            .addAction(0, "Готово", pendingIntent(context, reminder.id, ACTION_DONE))
            .build()
        runCatching { manager.notify(notificationId, notification) }
    }

    internal fun notificationChannelId(context: Context, now: Long = System.currentTimeMillis()): String =
        if (ReminderPreferences.reminderSoundEnabled(context) && !ReminderPreferences.isQuietNow(context, now)) {
            "personal_reminders_sound_v1"
        } else {
            "personal_reminders_silent_v1"
        }

    internal fun ensureNotificationChannel(context: Context, manager: NotificationManager, channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || manager.getNotificationChannel(channelId) != null) return
        val sounding = channelId.endsWith("_sound_v1")
        val channel = NotificationChannel(
            channelId,
            if (sounding) "Напоминания · мягкий звук" else "Напоминания · без звука",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Личные дела и сроки проектов"
            if (sounding) {
                val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.reminder_soft}")
                setSound(sound, AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
            } else {
                setSound(null, null)
            }
        }
        manager.createNotificationChannel(channel)
    }

    private fun formatReminderDue(dueAt: Long): String =
        java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru", "RU")).format(java.util.Date(dueAt))

    internal fun actionDone(): String = ACTION_DONE
    internal fun actionSnooze(): String = ACTION_SNOOZE
    internal fun reminderIdExtra(): String = EXTRA_REMINDER_ID
}

class PersonalReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(PersonalReminders.reminderIdExtra()) ?: return
        when (intent.action) {
            "ru.utp.webuchet.action.PERSONAL_REMINDER" -> {
                val database = runCatching { LocalDatabase(context.applicationContext) }.getOrNull() ?: return
                try {
                    database.listPersonalReminders().firstOrNull { it.id == reminderId }?.let {
                        PersonalReminders.showNotification(context.applicationContext, it)
                    }
                } finally {
                    database.close()
                }
            }
            PersonalReminders.actionDone(), PersonalReminders.actionSnooze() -> {
                val action = intent.action
                val pendingResult = goAsync()
                Thread({
                    try {
                        val appContext = context.applicationContext
                        val database = LocalDatabase(appContext)
                        try {
                            if (action == PersonalReminders.actionDone()) {
                                PersonalReminders.finish(appContext, database, reminderId)
                                PleasantSounds.playCompletion(appContext)
                            } else {
                                PersonalReminders.snooze(appContext, database, reminderId)
                            }
                            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            manager.cancel(reminderId.hashCode())
                        } finally {
                            database.close()
                        }
                    } catch (_: Exception) {
                        // The next app launch re-schedules the reminder from the encrypted database.
                    } finally {
                        pendingResult.finish()
                    }
                }, "personal-reminder-action").start()
            }
        }
    }
}