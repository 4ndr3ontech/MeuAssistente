package com.example.meuassistente.ui.screen.modules

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.meuassistente.domain.model.FinancialObligation
import com.example.meuassistente.domain.model.ObligationStatus
import com.example.meuassistente.domain.repository.FinanceRepository
import com.example.meuassistente.domain.rule.FinanceRules
import com.example.meuassistente.domain.usecase.finance.ConfirmPaymentUseCase
import com.example.meuassistente.domain.usecase.finance.CreateFinancialObligationUseCase
import com.example.meuassistente.domain.usecase.finance.DeleteFinancialObligationUseCase
import com.example.meuassistente.domain.usecase.finance.SummarizeObligationsUseCase
import com.example.meuassistente.scheduler.NotificationHelper
import com.example.meuassistente.scheduler.TaskScheduler
import com.example.meuassistente.ui.components.VoiceMicIconButton
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

@Composable
fun FinanceScreen(
    financeRepository: FinanceRepository,
    createObligationUseCase: CreateFinancialObligationUseCase,
    confirmPaymentUseCase: ConfirmPaymentUseCase,
    deleteObligationUseCase: DeleteFinancialObligationUseCase,
    summarizeObligationsUseCase: SummarizeObligationsUseCase,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val obligations by financeRepository.observeObligations().collectAsState(initial = emptyList())
    val zoneId = remember { ZoneId.systemDefault() }

    val initialDue = remember {
        LocalDateTime.now(zoneId).plusDays(3).withHour(9).withMinute(0).withSecond(0).withNano(0)
    }

    var titleInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var schedulePaymentEnabled by remember { mutableStateOf(true) }
    var dueDateTime by remember { mutableStateOf(initialDue) }
    var alarmEnabled by remember { mutableStateOf(true) }
    var onlyOpenFilter by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var obligationToDelete by remember { mutableStateOf<FinancialObligation?>(null) }

    val nowUtc = System.currentTimeMillis()
    val summary = remember(obligations, nowUtc) {
        summarizeObligationsUseCase(obligations, emptyList(), nowUtc)
    }
    val paidTotalCents = remember(obligations) {
        obligations.filter { it.status == ObligationStatus.PAID }.sumOf { it.amountCents }
    }

    val dueDateFormatter = remember {
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).withZone(zoneId)
    }
    val dueDateTimeFormatter = remember {
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR")).withZone(zoneId)
    }
    val pickerDateFormatter = remember {
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
    }
    val pickerTimeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("pt-BR"))
    }

    val displayedObligations = remember(obligations, onlyOpenFilter) {
        if (onlyOpenFilter) {
            obligations.filter { it.status == ObligationStatus.OPEN }
        } else {
            obligations
        }
    }

    obligationToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { obligationToDelete = null },
            title = { Text("Excluir conta") },
            text = {
                Text(
                    "Deseja excluir \"${target.title}\" (${FinanceRules.formatCentsBrl(target.amountCents)})? Essa ação remove o registro e cancela o alarme."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.id
                        obligationToDelete = null
                        scope.launch {
                            TaskScheduler.cancelObligation(context, id)
                            NotificationHelper.cancelNotification(context, (id + 500_000L).toInt())
                            deleteObligationUseCase(id)
                        }
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { obligationToDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Financeiro",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${obligations.size} conta(s) registrada(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilterChip(
                    selected = onlyOpenFilter,
                    onClick = { onlyOpenFilter = !onlyOpenFilter },
                    label = { Text(if (onlyOpenFilter) "Em aberto" else "Todas") }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryBox(
                    label = "Em aberto",
                    value = FinanceRules.formatCentsBrl(summary.openTotalCents),
                    modifier = Modifier.weight(1f)
                )
                val hasOverdue = summary.overdueTotalCents > 0L
                SummaryBox(
                    label = "Vencido",
                    value = FinanceRules.formatCentsBrl(summary.overdueTotalCents),
                    containerColor = if (hasOverdue) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    valueColor = if (hasOverdue) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
                SummaryBox(
                    label = "Pago",
                    value = FinanceRules.formatCentsBrl(paidTotalCents),
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Nova conta ou obrigação",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = {
                            titleInput = it
                            errorMessage = null
                        },
                        label = { Text("Descrição da conta") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            VoiceMicIconButton(
                                currentText = titleInput,
                                onAppendOrSetText = {
                                    titleInput = it
                                    errorMessage = null
                                }
                            )
                        }
                    )
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = {
                            amountInput = it
                            errorMessage = null
                        },
                        label = { Text("Valor em R$ (ex.: 129,90)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Data e hora de pagamento",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (schedulePaymentEnabled) {
                                    "Definir dia e horário exatos do vencimento"
                                } else {
                                    "Usar vencimento padrão em 3 dias às 09:00"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = schedulePaymentEnabled,
                            onCheckedChange = { checked ->
                                schedulePaymentEnabled = checked
                                if (checked) {
                                    dueDateTime = LocalDateTime.now(zoneId).plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0)
                                }
                            }
                        )
                    }

                    if (schedulePaymentEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            dueDateTime = dueDateTime
                                                .withYear(year)
                                                .withMonth(month + 1)
                                                .withDayOfMonth(dayOfMonth)
                                        },
                                        dueDateTime.year,
                                        dueDateTime.monthValue - 1,
                                        dueDateTime.dayOfMonth
                                    ).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Event,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(dueDateTime.format(pickerDateFormatter))
                            }

                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            dueDateTime = dueDateTime
                                                .withHour(hourOfDay)
                                                .withMinute(minute)
                                                .withSecond(0)
                                                .withNano(0)
                                        },
                                        dueDateTime.hour,
                                        dueDateTime.minute,
                                        true
                                    ).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(dueDateTime.format(pickerTimeFormatter))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Notificação sonora e visual no horário",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Switch(
                                checked = alarmEnabled,
                                onCheckedChange = { alarmEnabled = it }
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = {
                            val parsedCents = parseCurrencyToCents(amountInput)
                            if (parsedCents == null || parsedCents <= 0L) {
                                errorMessage = "Informe um valor válido maior que zero."
                                return@Button
                            }
                            val resolvedDueUtc = if (schedulePaymentEnabled) {
                                dueDateTime.atZone(zoneId).toInstant().toEpochMilli()
                            } else {
                                System.currentTimeMillis() + 3L * 24 * 3600_000L
                            }
                            val resolvedHasAlarm = schedulePaymentEnabled && alarmEnabled
                            scope.launch {
                                runCatching {
                                    val currentNow = System.currentTimeMillis()
                                    val savedId = createObligationUseCase(
                                        FinancialObligation(
                                            title = titleInput.trim(),
                                            amountCents = parsedCents,
                                            dueAtUtc = resolvedDueUtc,
                                            timezoneId = TimeZone.getDefault().id,
                                            status = ObligationStatus.OPEN,
                                            hasAlarm = resolvedHasAlarm,
                                            createdAtUtc = currentNow
                                        )
                                    )
                                    if (savedId > 0L) {
                                        TaskScheduler.scheduleObligation(
                                            context = context,
                                            obligationId = savedId,
                                            triggerAtMillis = resolvedDueUtc,
                                            hasAlarm = resolvedHasAlarm,
                                            isOpen = true
                                        )
                                    }
                                }.onSuccess {
                                    titleInput = ""
                                    amountInput = ""
                                    errorMessage = null
                                }.onFailure { err ->
                                    errorMessage = err.message ?: "Falha ao salvar obrigação."
                                }
                            }
                        },
                        enabled = titleInput.isNotBlank() && amountInput.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Adicionar obrigação", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (displayedObligations.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (onlyOpenFilter) "Nenhuma conta em aberto" else "Nenhuma obrigação registrada",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Cadastre suas contas acima para acompanhar vencimentos e pagamentos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(displayedObligations, key = { it.id }) { obligation ->
                val isPaid = obligation.status == ObligationStatus.PAID
                val dueFormatted = if (obligation.hasAlarm) {
                    dueDateTimeFormatter.format(Instant.ofEpochMilli(obligation.dueAtUtc))
                } else {
                    dueDateFormatter.format(Instant.ofEpochMilli(obligation.dueAtUtc))
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = obligation.title.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = FinanceRules.formatCentsBrl(obligation.amountCents),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isPaid) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (obligation.hasAlarm && !isPaid) Icons.Rounded.Alarm else Icons.Rounded.Event,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = if (obligation.hasAlarm && !isPaid) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = "Vencimento: $dueFormatted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isPaid) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            TaskScheduler.cancelObligation(context, obligation.id)
                                            NotificationHelper.cancelNotification(context, (obligation.id + 500_000L).toInt())
                                            confirmPaymentUseCase(
                                                obligation = obligation,
                                                paidAmountCents = obligation.amountCents,
                                                paidAtUtc = System.currentTimeMillis()
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Pagar", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Pago",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { obligationToDelete = obligation }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir conta",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun parseCurrencyToCents(raw: String): Long? {
    val cleaned = raw.trim()
        .replace("R$", "", ignoreCase = true)
        .replace(".", "")
        .replace(",", ".")
        .trim()
    if (cleaned.isEmpty()) return null
    val bd = cleaned.toBigDecimalOrNull() ?: return null
    return bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
}
