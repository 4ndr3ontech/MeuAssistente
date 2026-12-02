package com.example.meuassistente.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.meuassistente.MeuAssistenteApp
import com.example.meuassistente.data.local.AppDatabase
import com.example.meuassistente.data.local.entity.RepeatInterval
import com.example.meuassistente.data.local.entity.TaskCategory
import com.example.meuassistente.domain.model.ObligationStatus
import com.example.meuassistente.domain.model.OccurrenceStatus
import com.example.meuassistente.domain.rule.FinanceRules
import com.example.meuassistente.widget.TaskWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TaskAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> RescheduleWorker.enqueue(context)
            ACTION_TRIGGER_TASK -> handleTrigger(context, intent)
            ACTION_SNOOZE_TASK -> handleSnooze(context, intent)
            ACTION_COMPLETE_TASK -> handleComplete(context, intent)
        }
    }

    private fun handleTrigger(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskScheduler.EXTRA_TASK_ID, -1L)
        val occurrenceId = intent.getLongExtra(TaskScheduler.EXTRA_OCCURRENCE_ID, -1L)
        val eventId = intent.getLongExtra(TaskScheduler.EXTRA_EVENT_ID, -1L)
        val obligationId = intent.getLongExtra(TaskScheduler.EXTRA_OBLIGATION_ID, -1L)
        if (taskId == -1L && occurrenceId == -1L && eventId == -1L && obligationId == -1L) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                val app = context.applicationContext as? MeuAssistenteApp
                if (obligationId != -1L) {
                    val ob = app?.container?.financeRepository?.observeObligations()?.first()?.find { it.id == obligationId }
                    if (ob != null && ob.status == ObligationStatus.OPEN && ob.hasAlarm) {
                        val amountLabel = FinanceRules.formatCentsBrl(ob.amountCents)
                        val desc = "Vencimento de conta • Valor: $amountLabel"
                        UrgentAlarmService.start(
                            context = context,
                            obligationId = ob.id,
                            title = ob.title,
                            description = desc
                        )
                        NotificationHelper.showPersistentReminder(
                            context = context,
                            notificationId = (ob.id + 500_000L).toInt(),
                            obligationId = ob.id,
                            categoryLabel = "Financeiro",
                            title = ob.title,
                            description = desc
                        )
                    }
                } else if (eventId != -1L) {
                    val ev = app?.container?.agendaRepository?.observeEventsInRange(0L, Long.MAX_VALUE)?.first()?.find { it.id == eventId }
                    if (ev != null && ev.status == "SCHEDULED") {
                        app.container.agendaRepository.updateEvent(ev.copy(status = "COMPLETED"))
                        TaskScheduler.cancelCalendarEvent(context, ev.id)
                        UrgentAlarmService.start(context = context, eventId = ev.id, title = ev.title, description = ev.description)
                        NotificationHelper.showPersistentReminder(context = context, notificationId = (ev.id + 400_000L).toInt(), eventId = ev.id, categoryLabel = "Agenda", title = ev.title, description = ev.description)
                    }
                } else if (occurrenceId != -1L) {
                    val occ = db.taskSeriesDao().observeOccurrencesBetween(0L, Long.MAX_VALUE).first().find { it.id == occurrenceId }
                    if (occ != null && occ.status != OccurrenceStatus.COMPLETED.name && occ.status != OccurrenceStatus.CANCELLED.name) {
                        val series = db.taskSeriesDao().observeActiveSeries().first().find { it.id == occ.taskSeriesId }
                        val title = series?.title ?: "Tarefa Agendada"; val desc = series?.description ?: ""
                        UrgentAlarmService.start(context = context, occurrenceId = occ.id, title = title, description = desc)
                        NotificationHelper.showPersistentReminder(context = context, notificationId = (occ.id + 200_000L).toInt(), occurrenceId = occ.id, categoryLabel = TaskCategory.fromName(series?.category ?: "GERAL").label, title = title, description = desc)
                    }
                } else if (taskId != -1L) {
                    val task = db.taskDao().getTaskById(taskId)
                    if (task != null && !task.isCompleted) {
                        UrgentAlarmService.start(context = context, taskId = task.id, title = task.title, description = task.description)
                        NotificationHelper.showTaskNotification(context, task)
                        RepeatInterval.fromName(task.repeatInterval).nextTriggerMillis(task.triggerAtMillis)?.takeIf { task.hasAlarm }?.let { next ->
                            val updated = task.copy(triggerAtMillis = next); db.taskDao().updateTask(updated); TaskScheduler.scheduleTask(context, updated)
                        }
                    }
                }
            } finally { pending.finish() }
        }
    }

    private fun handleSnooze(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskScheduler.EXTRA_TASK_ID, -1L)
        val occurrenceId = intent.getLongExtra(TaskScheduler.EXTRA_OCCURRENCE_ID, -1L)
        val eventId = intent.getLongExtra(TaskScheduler.EXTRA_EVENT_ID, -1L)
        val obligationId = intent.getLongExtra(TaskScheduler.EXTRA_OBLIGATION_ID, -1L)
        if (taskId == -1L && occurrenceId == -1L && eventId == -1L && obligationId == -1L) return
        UrgentAlarmService.stop(context)
        if (taskId != -1L) NotificationHelper.cancelNotification(context, taskId.toInt())
        if (occurrenceId != -1L) NotificationHelper.cancelNotification(context, (occurrenceId + 200_000L).toInt())
        if (eventId != -1L) NotificationHelper.cancelNotification(context, (eventId + 400_000L).toInt())
        if (obligationId != -1L) NotificationHelper.cancelNotification(context, (obligationId + 500_000L).toInt())
        val snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 5)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as? MeuAssistenteApp)?.container
                if (obligationId != -1L && container != null) {
                    val ob = container.financeRepository.observeObligations().first().find { it.id == obligationId }
                    if (ob != null && ob.status == ObligationStatus.OPEN) {
                        val nextTrigger = System.currentTimeMillis() + snoozeMinutes * 60_000L
                        container.financeRepository.saveObligation(ob.copy(dueAtUtc = nextTrigger, hasAlarm = true))
                        TaskScheduler.scheduleObligation(context, ob.id, nextTrigger, hasAlarm = true, isOpen = true)
                    }
                } else if (eventId != -1L) {
                    val ev = container?.agendaRepository?.observeEventsInRange(0L, Long.MAX_VALUE)?.first()?.find { it.id == eventId }
                    if (ev != null && ev.status == "SCHEDULED") {
                        val newStart = System.currentTimeMillis() + snoozeMinutes * 60_000L
                        val dur = (ev.endAtUtc - ev.startAtUtc).coerceAtLeast(0L)
                        container.rescheduleCalendarEventUseCase(ev, newStart, newStart + dur)
                    }
                } else if (occurrenceId != -1L && container != null) {
                    val occ = container.taskDomainRepository.observeOccurrencesBetween(0L, Long.MAX_VALUE).first().find { it.id == occurrenceId }
                    if (occ != null) container.snoozeTaskOccurrenceUseCase(occ, snoozeMinutes, System.currentTimeMillis())
                } else if (taskId != -1L) {
                    val dao = AppDatabase.getInstance(context).taskDao()
                    val task = dao.getTaskById(taskId)
                    if (task != null && !task.isCompleted) {
                        val snoozed = task.copy(triggerAtMillis = System.currentTimeMillis() + snoozeMinutes * 60_000L, hasAlarm = true)
                        dao.updateTask(snoozed); TaskScheduler.scheduleTask(context, snoozed)
                    }
                }
            } finally { pending.finish() }
        }
    }

    private fun handleComplete(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskScheduler.EXTRA_TASK_ID, -1L)
        val occurrenceId = intent.getLongExtra(TaskScheduler.EXTRA_OCCURRENCE_ID, -1L)
        val eventId = intent.getLongExtra(TaskScheduler.EXTRA_EVENT_ID, -1L)
        val obligationId = intent.getLongExtra(TaskScheduler.EXTRA_OBLIGATION_ID, -1L)
        if (taskId == -1L && occurrenceId == -1L && eventId == -1L && obligationId == -1L) return
        UrgentAlarmService.stop(context)
        if (taskId != -1L) NotificationHelper.cancelNotification(context, taskId.toInt())
        if (occurrenceId != -1L) NotificationHelper.cancelNotification(context, (occurrenceId + 200_000L).toInt())
        if (eventId != -1L) NotificationHelper.cancelNotification(context, (eventId + 400_000L).toInt())
        if (obligationId != -1L) NotificationHelper.cancelNotification(context, (obligationId + 500_000L).toInt())
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as? MeuAssistenteApp)?.container
                if (obligationId != -1L && container != null) {
                    val ob = container.financeRepository.observeObligations().first().find { it.id == obligationId }
                    if (ob != null && ob.status == ObligationStatus.OPEN) {
                        container.confirmPaymentUseCase(
                            obligation = ob,
                            paidAmountCents = ob.amountCents,
                            paidAtUtc = System.currentTimeMillis()
                        )
                    }
                    TaskScheduler.cancelObligation(context, obligationId)
                } else if (eventId != -1L) {
                    val ev = container?.agendaRepository?.observeEventsInRange(0L, Long.MAX_VALUE)?.first()?.find { it.id == eventId }
                    if (ev != null) container.agendaRepository.updateEvent(ev.copy(status = "COMPLETED"))
                    TaskScheduler.cancelCalendarEvent(context, eventId)
                } else if (occurrenceId != -1L && container != null) {
                    val occ = container.taskDomainRepository.observeOccurrencesBetween(0L, Long.MAX_VALUE).first().find { it.id == occurrenceId }
                    if (occ != null) {
                        val series = container.taskDomainRepository.observeActiveSeries().first().find { it.id == occ.taskSeriesId }
                        if (series != null) container.completeTaskOccurrenceUseCase(series, occ, System.currentTimeMillis())
                        else container.taskDomainRepository.updateOccurrence(occ.copy(status = OccurrenceStatus.COMPLETED, completedAtUtc = System.currentTimeMillis(), snoozedUntilUtc = null))
                        TaskScheduler.cancelOccurrence(context, occurrenceId)
                    }
                } else if (taskId != -1L) {
                    AppDatabase.getInstance(context).taskDao().setTaskCompleted(taskId, true); TaskScheduler.cancelTask(context, taskId)
                }
                TaskWidgetProvider.refreshAll(context)
            } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_TRIGGER_TASK = "com.example.meuassistente.ACTION_TRIGGER_TASK"
        const val ACTION_SNOOZE_TASK = "com.example.meuassistente.ACTION_SNOOZE_TASK"
        const val ACTION_COMPLETE_TASK = "com.example.meuassistente.ACTION_COMPLETE_TASK"
        const val EXTRA_SNOOZE_MINUTES = "com.example.meuassistente.EXTRA_SNOOZE_MINUTES"
    }
}
