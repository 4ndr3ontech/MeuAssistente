package com.example.meuassistente.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.meuassistente.data.local.entity.TaskEntity

object TaskScheduler {
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_OCCURRENCE_ID = "extra_occurrence_id"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_OBLIGATION_ID = "extra_obligation_id"
    private const val OCCURRENCE_REQUEST_CODE_OFFSET = 100_000
    private const val EVENT_REQUEST_CODE_OFFSET = 300_000
    private const val OBLIGATION_REQUEST_CODE_OFFSET = 500_000

    fun scheduleTask(context: Context, task: TaskEntity) {
        if (!task.hasAlarm || task.isCompleted || task.triggerAtMillis <= System.currentTimeMillis()) {
            cancelTask(context, task.id)
            return
        }
        scheduleExactOrFallback(context, task.triggerAtMillis, buildTaskPendingIntent(context, task.id))
    }

    fun cancelTask(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildTaskPendingIntent(context, taskId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
    fun scheduleOccurrence(context: Context, occurrenceId: Long, triggerAtMillis: Long, hasAlarm: Boolean = true) {
        cancelOccurrence(context, occurrenceId)
        if (!hasAlarm || triggerAtMillis <= 0L) return
        scheduleExactOrFallback(context, triggerAtMillis, buildOccurrencePendingIntent(context, occurrenceId))
    }

    fun cancelOccurrence(context: Context, occurrenceId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildOccurrencePendingIntent(context, occurrenceId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun scheduleCalendarEvent(context: Context, eventId: Long, triggerAtMillis: Long, isScheduled: Boolean) {
        if (!isScheduled || triggerAtMillis <= System.currentTimeMillis()) {
            cancelCalendarEvent(context, eventId)
            return
        }
        scheduleExactOrFallback(context, triggerAtMillis, buildEventPendingIntent(context, eventId))
    }
    fun cancelCalendarEvent(context: Context, eventId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildEventPendingIntent(context, eventId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun scheduleObligation(context: Context, obligationId: Long, triggerAtMillis: Long, hasAlarm: Boolean, isOpen: Boolean) {
        if (!hasAlarm || !isOpen || triggerAtMillis <= System.currentTimeMillis()) {
            cancelObligation(context, obligationId)
            return
        }
        scheduleExactOrFallback(context, triggerAtMillis, buildObligationPendingIntent(context, obligationId))
    }

    fun cancelObligation(context: Context, obligationId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildObligationPendingIntent(context, obligationId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun scheduleExactOrFallback(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true
        if (canExact) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
    private fun buildTaskPendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply { action = TaskAlarmReceiver.ACTION_TRIGGER_TASK; putExtra(EXTRA_TASK_ID, taskId) }
        return PendingIntent.getBroadcast(context, taskId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildOccurrencePendingIntent(context: Context, occurrenceId: Long): PendingIntent {
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply { action = TaskAlarmReceiver.ACTION_TRIGGER_TASK; putExtra(EXTRA_OCCURRENCE_ID, occurrenceId) }
        return PendingIntent.getBroadcast(context, OCCURRENCE_REQUEST_CODE_OFFSET + occurrenceId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildEventPendingIntent(context: Context, eventId: Long): PendingIntent {
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply { action = TaskAlarmReceiver.ACTION_TRIGGER_TASK; putExtra(EXTRA_EVENT_ID, eventId) }
        return PendingIntent.getBroadcast(context, EVENT_REQUEST_CODE_OFFSET + eventId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildObligationPendingIntent(context: Context, obligationId: Long): PendingIntent {
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply { action = TaskAlarmReceiver.ACTION_TRIGGER_TASK; putExtra(EXTRA_OBLIGATION_ID, obligationId) }
        return PendingIntent.getBroadcast(context, OBLIGATION_REQUEST_CODE_OFFSET + obligationId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
