package com.example.meuassistente.domain

import com.example.meuassistente.domain.model.OccurrenceStatus
import com.example.meuassistente.domain.model.RecurrenceSpec
import com.example.meuassistente.domain.model.RecurrenceType
import com.example.meuassistente.domain.model.TaskOccurrence
import com.example.meuassistente.domain.model.TaskSeries
import com.example.meuassistente.domain.repository.TaskDomainRepository
import com.example.meuassistente.domain.rule.RecurrenceEngine
import com.example.meuassistente.domain.usecase.task.CancelOccurrenceUseCase
import com.example.meuassistente.domain.usecase.task.RescheduleOccurrenceUseCase
import com.example.meuassistente.domain.usecase.task.UpdateTaskSeriesRuleUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

private class InMemoryRecurrenceRepo : TaskDomainRepository {
    private val seriesFlow = MutableStateFlow<List<TaskSeries>>(emptyList())
    private val occurrencesFlow = MutableStateFlow<List<TaskOccurrence>>(emptyList())
    private var nextOccId = 1L

    override fun observeActiveSeries(): Flow<List<TaskSeries>> = seriesFlow

    override fun observeOccurrencesBetween(startUtc: Long, endUtc: Long): Flow<List<TaskOccurrence>> =
        occurrencesFlow.map { list -> list.filter { it.scheduledAtUtc in startUtc..endUtc } }

    override suspend fun createSeriesWithInitialOccurrence(
        series: TaskSeries,
        initialTriggerUtc: Long
    ): Long {
        val id = if (series.id == 0L) (seriesFlow.value.size + 1L) else series.id
        seriesFlow.value = seriesFlow.value.filterNot { it.id == id } + series.copy(id = id)
        occurrencesFlow.value = occurrencesFlow.value + TaskOccurrence(
            id = nextOccId++,
            taskSeriesId = id,
            scheduledAtUtc = initialTriggerUtc,
            timezoneId = series.timezoneId,
            status = OccurrenceStatus.PENDING
        )
        return id
    }

    override suspend fun updateOccurrence(occurrence: TaskOccurrence) {
        occurrencesFlow.value = occurrencesFlow.value.map {
            if (it.id == occurrence.id) occurrence else it
        }
    }

    fun currentSeries(): List<TaskSeries> = seriesFlow.value

    override suspend fun getOccurrenceIdsForSeries(seriesId: Long): List<Long> {
        return occurrencesFlow.value.filter { it.taskSeriesId == seriesId }.map { it.id }
    }

    override suspend fun deleteSeries(seriesId: Long) {
        occurrencesFlow.value = occurrencesFlow.value.filterNot { it.taskSeriesId == seriesId }
        seriesFlow.value = seriesFlow.value.filterNot { it.id == seriesId }
    }

    override suspend fun deleteOccurrence(occurrenceId: Long) {
        occurrencesFlow.value = occurrencesFlow.value.filterNot { it.id == occurrenceId }
    }
}
