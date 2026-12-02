package com.example.meuassistente.integration

import com.example.meuassistente.data.security.LogRedactor
import com.example.meuassistente.domain.model.FinancialObligation
import com.example.meuassistente.domain.model.ObligationStatus
import com.example.meuassistente.domain.model.OccurrenceStatus
import com.example.meuassistente.domain.model.PaymentRecord
import com.example.meuassistente.domain.model.RecurrenceSpec
import com.example.meuassistente.domain.model.RecurrenceType
import com.example.meuassistente.domain.model.TaskOccurrence
import com.example.meuassistente.domain.model.TaskSeries
import com.example.meuassistente.domain.repository.FinanceRepository
import com.example.meuassistente.domain.repository.TaskDomainRepository
import com.example.meuassistente.domain.usecase.ai.ExtractLocalDraftProposalUseCase
import com.example.meuassistente.domain.usecase.ai.ProposedActionType
import com.example.meuassistente.domain.usecase.backup.BuildBackupPayloadUseCase
import com.example.meuassistente.domain.usecase.backup.VerifyAndParseBackupUseCase
import com.example.meuassistente.domain.usecase.finance.ConfirmPaymentUseCase
import com.example.meuassistente.domain.usecase.finance.CreateFinancialObligationUseCase
import com.example.meuassistente.domain.usecase.statistics.ComputeProductivitySnapshotUseCase
import com.example.meuassistente.domain.usecase.task.CompleteTaskOccurrenceUseCase
import com.example.meuassistente.domain.usecase.task.CreateTaskSeriesUseCase
import com.example.meuassistente.domain.usecase.task.SnoozeTaskOccurrenceUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class IntegrationTaskRepo : TaskDomainRepository {
    val series = MutableStateFlow<List<TaskSeries>>(emptyList())
    val occurrences = MutableStateFlow<List<TaskOccurrence>>(emptyList())
    private var nextOccId = 1L

    override fun observeActiveSeries(): Flow<List<TaskSeries>> = series

    override fun observeOccurrencesBetween(startUtc: Long, endUtc: Long): Flow<List<TaskOccurrence>> =
        occurrences.map { list -> list.filter { it.scheduledAtUtc in startUtc..endUtc } }

    override suspend fun createSeriesWithInitialOccurrence(
        series: TaskSeries,
        initialTriggerUtc: Long
    ): Long {
        val id = if (series.id == 0L) (this.series.value.size + 1L) else series.id
        this.series.value = this.series.value.filterNot { it.id == id } + series.copy(id = id)
        occurrences.value = occurrences.value + TaskOccurrence(
            id = nextOccId++,
            taskSeriesId = id,
            scheduledAtUtc = initialTriggerUtc,
            timezoneId = series.timezoneId,
            status = OccurrenceStatus.PENDING
        )
        return id
    }

    override suspend fun updateOccurrence(occurrence: TaskOccurrence) {
        occurrences.value = occurrences.value.map { if (it.id == occurrence.id) occurrence else it }
    }

    override suspend fun getOccurrenceIdsForSeries(seriesId: Long): List<Long> {
        return occurrences.value.filter { it.taskSeriesId == seriesId }.map { it.id }
    }

    override suspend fun deleteSeries(seriesId: Long) {
        occurrences.value = occurrences.value.filterNot { it.taskSeriesId == seriesId }
        series.value = series.value.filterNot { it.id == seriesId }
    }

    override suspend fun deleteOccurrence(occurrenceId: Long) {
        occurrences.value = occurrences.value.filterNot { it.id == occurrenceId }
    }
}
