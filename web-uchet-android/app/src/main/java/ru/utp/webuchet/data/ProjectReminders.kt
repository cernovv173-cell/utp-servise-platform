package ru.utp.webuchet.data

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import ru.utp.webuchet.MainActivity
import ru.utp.webuchet.R
import java.util.Calendar

object ProjectReminders {
    private const val ACTION_REMIND = "ru.utp.webuchet.action.PROJECT_REMINDER"
    private const val EXTRA_PROJECT_ID = "project_id"
    private const val EXTRA_PROJECT_TITLE = "project_title"
    private const val EXTRA_CLIENT_NAME = "client_name"
    private const val EXTRA_MESSAGE = "message"
    private const val KIND_DEADLINE = "deadline"
    private const val KIND_ACTION = "action"
    private const val KIND_INTERACTION = "interaction"
    private const val KIND_RENEWAL = "renewal"
    private val DEADLINE_NOTICE_DAYS = listOf(7, 1, 0)
    private val RENEWAL_NOTICE_DAYS = listOf(30, 14, 7, 1, 0)

    fun schedule(context: Context, project: WorkProject) {
        cancel(context, project.id)
        if (!project.status.isActive) return

        val now = System.currentTimeMillis()
        val nextActionAt = project.nextActionAt?.takeIf { it > now }

        project.deadlineAt?.let { deadline ->
            deadlineNoticeTimes(deadline).filter { it.second > now }.forEach { (daysBefore, at) ->
                val message = when (daysBefore) {
                    0 -> "Срок проекта сегодня"
                    1 -> "Срок проекта завтра"
                    else -> "До срока проекта 7 дней"
                }
                scheduleAlarm(context, project, "$KIND_DEADLINE-${daysBefore}d", at, message)
            }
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
        if (!project.status.isActive) return false
        val deadlineAt = project.deadlineAt?.let(::deadlineNoticeTimes).orEmpty().map { it.second }
        return (deadlineAt + listOfNotNull(project.nextActionAt)).any { it > now }
    }

    fun cancel(context: Context, projectId: String) {
        cancel(context, projectId, KIND_DEADLINE)
        DEADLINE_NOTICE_DAYS.forEach { cancel(context, projectId, "$KIND_DEADLINE-${it}d") }
        cancel(context, projectId, KIND_ACTION)
    }

    private fun cancel(context: Context, recordId: String, kind: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(reminderPendingIntent(context, recordId, kind, "", "", ""))
    }

    fun scheduleInteraction(context: Context, interaction: ClientInteraction, clientName: String = "") {
        cancel(context, interaction.id, KIND_INTERACTION)
        val at = interaction.reminderAt?.takeIf { it > System.currentTimeMillis() } ?: return
        scheduleAlarm(context, interaction.id, KIND_INTERACTION, "Следующий шаг по клиенту", clientName, interaction.nextAction, at)
    }

    fun hasUpcomingRenewalReminder(renewal: ServiceRenewal, now: Long = System.currentTimeMillis()): Boolean =
        renewalNoticeTimes(renewal.dueAt).any { it.second > now }

    fun scheduleRenewal(context: Context, renewal: ServiceRenewal, clientName: String = "") {
        cancelRenewal(context, renewal.id)
        val dueDate = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("ru", "RU")).format(java.util.Date(renewal.dueAt))
        renewalNoticeTimes(renewal.dueAt).filter { it.second > System.currentTimeMillis() }.forEach { (daysBefore, at) ->
            val whenLabel = when (daysBefore) {
                0 -> "Продлить сегодня"
                1 -> "Продлить завтра"
                else -> "До продления $daysBefore дн."
            }
            val details = "$whenLabel · до $dueDate · ${formatMoney(renewal.priceKopecks)}"
            scheduleAlarm(context, renewal.id, "$KIND_RENEWAL-${daysBefore}d", renewal.serviceName, clientName, details, at)
        }
    }

    fun cancelInteraction(context: Context, interactionId: String) = cancel(context, interactionId, KIND_INTERACTION)
    fun cancelRenewal(context: Context, renewalId: String) {
        cancel(context, renewalId, KIND_RENEWAL)
        RENEWAL_NOTICE_DAYS.forEach { cancel(context, renewalId, "$KIND_RENEWAL-${it}d") }
    }

    fun rescheduleAll(context: Context, database: LocalDatabase) {
        val projects = database.listProjects()
        projects.forEach { project -> schedule(context, project) }
        projects.distinctBy { it.clientId }.forEach { project ->
            database.listClientInteractions(project.clientId).forEach { scheduleInteraction(context, it, project.clientName) }
            database.listServiceRenewals(project.clientId).forEach { scheduleRenewal(context, it, project.clientName) }
        }
    }

    internal fun deadlineNoticeTimes(deadlineAt: Long): List<Pair<Int, Long>> =
        noticeTimes(deadlineAt, DEADLINE_NOTICE_DAYS)

    internal fun renewalNoticeTimes(dueAt: Long): List<Pair<Int, Long>> =
        noticeTimes(dueAt, RENEWAL_NOTICE_DAYS)

    private fun noticeTimes(dueAt: Long, daysBefore: List<Int>): List<Pair<Int, Long>> =
        daysBefore.map { days ->
            val reminderAt = Calendar.getInstance().apply {
                timeInMillis = dueAt
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_MONTH, -days)
            }.timeInMillis
            days to reminderAt
        }

    private fun scheduleAlarm(context: Context, project: WorkProject, kind: String, at: Long, message: String) =
        scheduleAlarm(context, project.id, kind, project.title, project.clientName, message, at)

    private fun scheduleAlarm(context: Context, recordId: String, kind: String, title: String, clientName: String, message: String, at: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at,
            reminderPendingIntent(context, recordId, kind, title, clientName, message),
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
        val channelId = PersonalReminders.notificationChannelId(context)
        PersonalReminders.ensureNotificationChannel(context, notificationManager, channelId)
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
        val notification = NotificationCompat.Builder(context, channelId)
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
        val pendingResult = goAsync()
        Thread({
            try {
                val database = LocalDatabase(context.applicationContext)
                try {
                    ProjectReminders.rescheduleAll(context.applicationContext, database)
                PersonalReminders.rescheduleAll(context.applicationContext, database)
                } finally {
                    database.close()
                }
            } catch (_: Exception) {
                // Boot handling must remain non-blocking; the next app launch reschedules alarms.
            } finally {
                pendingResult.finish()
            }
        }, "webuchet-reminder-reschedule").start()
    }
}
