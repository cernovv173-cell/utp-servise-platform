package ru.utp.webuchet.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import ru.utp.webuchet.MainActivity
import ru.utp.webuchet.R
import java.util.Calendar

object ProjectReminders {
    private const val ACTION_REMIND = "ru.utp.webuchet.action.PROJECT_REMINDER"
    private const val CHANNEL_ID = "project_reminders"
    private const val EXTRA_PROJECT_ID = "project_id"
    private const val EXTRA_PROJECT_TITLE = "project_title"
    private const val EXTRA_CLIENT_NAME = "client_name"
    private const val EXTRA_MESSAGE = "message"
    private const val KIND_DEADLINE = "deadline"
    private const val KIND_ACTION = "action"

    fun schedule(context: Context, project: WorkProject) {
        cancel(context, project.id)
        if (project.status != WorkStatus.IN_PROGRESS) return

        val now = System.currentTimeMillis()
        val deadlineAt = project.deadlineAt?.let(::deadlineReminderTime)?.takeIf { it > now }
        val nextActionAt = project.nextActionAt?.takeIf { it > now }

        deadlineAt?.let { at ->
            scheduleAlarm(
                context = context,
                project = project,
                kind = KIND_DEADLINE,
                at = at,
                message = "Срок проекта сегодня",
            )
        }
        nextActionAt?.let { at ->
            scheduleAlarm(
                context = context,
                project = project,
                kind = KIND_ACTION,
                at = at,
                message = project.nextAction.ifBlank { "Запланировано действие по проекту" },
            )
        }
    }

    fun hasUpcomingReminder(project: WorkProject, now: Long = System.currentTimeMillis()): Boolean {
        if (project.status != WorkStatus.IN_PROGRESS) return false
        val deadlineAt = project.deadlineAt?.let(::deadlineReminderTime)
        return listOfNotNull(deadlineAt, project.nextActionAt).any { it > now }
    }

    fun cancel(context: Context, projectId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(KIND_DEADLINE, KIND_ACTION).forEach { kind ->
            alarmManager.cancel(reminderPendingIntent(context, projectId, kind, "", "", ""))
        }
    }

    fun rescheduleAll(context: Context, database: LocalDatabase) {
        database.listProjects().forEach { project -> schedule(context, project) }
    }

    private fun deadlineReminderTime(deadlineAt: Long): Long = Calendar.getInstance().apply {
        timeInMillis = deadlineAt
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun scheduleAlarm(context: Context, project: WorkProject, kind: String, at: Long, message: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at,
            reminderPendingIntent(context, project.id, kind, project.title, project.clientName, message),
        )
    }

    private fun reminderPendingIntent(
        context: Context,
        projectId: String,
        kind: String,
        projectTitle: String,
        clientName: String,
        message: String,
    ): PendingIntent {
        val intent = Intent(context, ProjectReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            data = Uri.parse("webuchet://project-reminder/$projectId/$kind")
            putExtra(EXTRA_PROJECT_ID, projectId)
            putExtra(EXTRA_PROJECT_TITLE, projectTitle)
            putExtra(EXTRA_CLIENT_NAME, clientName)
            putExtra(EXTRA_MESSAGE, message)
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun showNotification(context: Context, intent: Intent) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Напоминания о проектах", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val projectId = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val projectTitle = intent.getStringExtra(EXTRA_PROJECT_TITLE).orEmpty()
        val clientName = intent.getStringExtra(EXTRA_CLIENT_NAME).orEmpty()
        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        val notificationId = projectId.hashCode() * 31 + (intent.data?.lastPathSegment.orEmpty()).hashCode()
        val openApp = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val details = listOf(clientName, message).filter(String::isNotBlank).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(projectTitle.ifBlank { "Жизнь самурая: напоминание" })
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { notificationManager.notify(notificationId, notification) }
    }
}

class ProjectReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ProjectReminders.showNotification(context, intent)
    }
}

class ProjectReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        runCatching {
            ProjectReminders.rescheduleAll(context, LocalDatabase(context))
        }
    }
}
