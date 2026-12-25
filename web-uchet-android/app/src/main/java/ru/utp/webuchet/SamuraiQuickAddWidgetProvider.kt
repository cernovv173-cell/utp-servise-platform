package ru.utp.webuchet

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class SamuraiQuickAddWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.samurai_quick_add_widget).apply {
                setOnClickPendingIntent(
                    R.id.quick_add_client,
                    createLaunchIntent(context, widgetId, SamuraiQuickAction.CLIENT),
                )
                setOnClickPendingIntent(
                    R.id.quick_add_reminder,
                    createLaunchIntent(context, widgetId, SamuraiQuickAction.REMINDER),
                )
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun createLaunchIntent(context: Context, widgetId: Int, action: SamuraiQuickAction): PendingIntent {
        val actionName = when (action) {
            SamuraiQuickAction.CLIENT -> ACTION_QUICK_ADD_CLIENT
            SamuraiQuickAction.REMINDER -> ACTION_QUICK_ADD_REMINDER
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = actionName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val actionOffset = if (action == SamuraiQuickAction.CLIENT) 0 else 1
        return PendingIntent.getActivity(
            context,
            widgetId * 2 + actionOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_QUICK_ADD_CLIENT = "ru.utp.webuchet.action.QUICK_ADD_CLIENT"
        const val ACTION_QUICK_ADD_REMINDER = "ru.utp.webuchet.action.QUICK_ADD_REMINDER"
    }
}
