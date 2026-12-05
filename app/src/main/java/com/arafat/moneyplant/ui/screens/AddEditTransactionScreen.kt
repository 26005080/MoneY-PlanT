package com.arafat.moneyplant.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafat.moneyplant.data.repository.SaveResult
import com.arafat.moneyplant.domain.AccountingEngine
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.DenominationSpec
import com.arafat.moneyplant.domain.Denominations
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.StockConflict
import com.arafat.moneyplant.domain.TransactionType
import com.arafat.moneyplant.ui.components.DenominationChip
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.LocalSemanticColors
import com.arafat.moneyplant.ui.theme.OutfitFontFamily
import com.example.R
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionScreen(
    initialType: TransactionType,
    editingTransaction: CashTransaction?,
    allTransactions: List<CashTransaction>,
    enabledSpecs: List<DenominationSpec>,
    onSave: suspend (TransactionType, LocalDate, Map<MoneyKey, Int>, String?, String?) -> SaveResult,
    formatConflictMessage: (StockConflict) -> String,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val strings = LocalAppStrings.current
    val semantic = LocalSemanticColors.current
    val scope = rememberCoroutineScope()

    var type by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.type ?: initialType)
    }
    var date by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.date ?: LocalDate.now())
    }
    var reason by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.reason ?: "")
    }
    var note by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.note ?: "")
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // Ensure any denomination present in an edited transaction is also visible even if toggled off
    val displaySpecs = remember(enabledSpecs, editingTransaction) {
        val keys = linkedSetOf<MoneyKey>()
        enabledSpecs.forEach { keys.add(it.key) }
        editingTransaction?.items?.forEach { keys.add(it.key) }
        keys.sortedBy { Denominations.sortOrder(it) }
            .map { DenominationSpec(it.kind, it.denomination, isDefault = true) }
    }

    val textInputs = remember(editingTransaction?.id) {
        mutableStateMapOf<MoneyKey, String>().apply {
            editingTransaction?.items?.forEach { item ->
                if (item.count > 0) {
                    put(item.key, item.count.toString())
                }
            }
        }
    }

    // Current available stock (excluding the transaction being edited if editing)
    val availableStockMap = remember(allTransactions, editingTransaction?.id) {
        val base = if (editingTransaction != null) {
            allTransactions.filterNot { it.id == editingTransaction.id }
        } else {
            allTransactions
        }
        AccountingEngine.computeStockMap(base)
    }

    val parsedCounts: Map<MoneyKey, Int> = displaySpecs.associate { spec ->
        val raw = textInputs[spec.key].orEmpty()
        val parsed = raw.toIntOrNull()?.coerceAtLeast(0) ?: 0
        spec.key to parsed
    }
    val totalPieces = parsedCounts.values.sum()
    val totalAmount = parsedCounts.entries.sumOf { (key, cnt) ->
        key.denomination.toLong() * cnt.toLong()
    }

    val quickReasons = listOf(
        strings.getString(R.string.reason_salary),
        strings.getString(R.string.reason_business),
        strings.getString(R.string.reason_gift),
        strings.getString(R.string.reason_savings),
        strings.getString(R.string.reason_expense),
        strings.getString(R.string.reason_emergency)
    )

    val activeAccent = if (type == TransactionType.DEPOSIT) semantic.deposit else semantic.withdrawal

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingTransaction == null) {
                            strings.getString(R.string.tx_add_title)
                        } else {
                            strings.getString(R.string.tx_edit_title)
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.getString(R.string.action_back)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.testTag("tx_error_message")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.getString(R.string.tx_total_pieces_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = totalPieces.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = strings.getString(R.string.tx_total_amount_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyFormatter.formatTaka(totalAmount),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = activeAccent,
                                modifier = Modifier.testTag("tx_total_amount")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (totalPieces <= 0) {
                                errorMessage = strings.getString(R.string.err_empty_transaction)
                                return@Button
                            }
                            errorMessage = null
                            isSaving = true
                            scope.launch {
                                val result = onSave(type, date, parsedCounts, reason, note)
                                isSaving = false
                                when (result) {
                                    SaveResult.Success -> onClose()
                                    is SaveResult.Conflict -> {
                                        errorMessage = formatConflictMessage(result.conflict)
                                    }
                                }
                            }
                        },
                        enabled = totalPieces > 0 && !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeAccent,
                            contentColor = Color.White
                        ),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_save_button")
                    ) {
                        Text(
                            text = strings.getString(R.string.action_save),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Deposit / Withdrawal Segmented Toggle
                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = type == TransactionType.DEPOSIT,
                            onClick = {
                                type = TransactionType.DEPOSIT
                                errorMessage = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = semantic.depositContainer,
                                activeContentColor = semantic.deposit
                            ),
                            modifier = Modifier.testTag("toggle_deposit")
                        ) {
                            Text(
                                text = strings.getString(R.string.action_deposit),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        SegmentedButton(
                            selected = type == TransactionType.WITHDRAWAL,
                            onClick = {
                                type = TransactionType.WITHDRAWAL
                                errorMessage = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = semantic.withdrawalContainer,
                                activeContentColor = semantic.withdrawal
                            ),
                            modifier = Modifier.testTag("toggle_withdraw")
                        ) {
                            Text(
                                text = strings.getString(R.string.action_withdraw),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Date Picker Row
                item {
                    OutlinedCard(
                        onClick = { showDatePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_date_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = strings.getString(R.string.tx_date_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = MoneyFormatter.formatDate(date),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = strings.getString(R.string.tx_date_label),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Denomination Rows
                items(displaySpecs, key = { "${it.kind.name}_${it.denomination}" }) { spec ->
                    val currentText = textInputs[spec.key].orEmpty()
                    val currentCount = currentText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val subtotal = spec.denomination.toLong() * currentCount.toLong()
                    val available = availableStockMap[spec.key] ?: 0
                    val isOverAvailable = type == TransactionType.WITHDRAWAL && currentCount > available

                    val denomLabelRes = if (spec.kind == com.arafat.moneyplant.domain.MoneyKind.NOTE) {
                        R.string.denomination_note_format
                    } else {
                        R.string.denomination_coin_format
                    }
                    val denomName = strings.getString(denomLabelRes, spec.denomination)

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = if (isOverAvailable) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                DenominationChip(key = spec.key, compact = false)

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyFormatter.formatTaka(subtotal),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (currentCount > 0) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (type == TransactionType.WITHDRAWAL) {
                                        Text(
                                            text = strings.getString(R.string.tx_available_format, available),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOverAvailable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val next = (currentCount - 1).coerceAtLeast(0)
                                        if (next == 0) textInputs.remove(spec.key)
                                        else textInputs[spec.key] = next.toString()
                                        errorMessage = null
                                    },
                                    enabled = currentCount > 0,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("minus_${spec.kind.name}_${spec.denomination}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = strings.getString(R.string.cd_decrease_count, denomName)
                                    )
                                }

                                OutlinedTextField(
                                    value = currentText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }
                                        when {
                                            digits.isEmpty() -> {
                                                textInputs.remove(spec.key)
                                                errorMessage = null
                                            }
                                            digits.length > 6 || (digits.toLongOrNull() ?: Long.MAX_VALUE) > 999_999L -> {
                                                errorMessage = strings.getString(R.string.err_count_too_large)
                                            }
                                            else -> {
                                                val clean = digits.toInt().toString()
                                                if (clean == "0") textInputs.remove(spec.key) else textInputs[spec.key] = clean
                                                errorMessage = null
                                            }
                                        }
                                    },
                                    placeholder = {
                                        Text(
                                            text = "0",
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_${spec.kind.name}_${spec.denomination}")
                                )

                                FilledTonalIconButton(
                                    onClick = {
                                        val next = (currentCount + 1).coerceAtMost(999_999)
                                        textInputs[spec.key] = next.toString()
                                        errorMessage = null
                                    },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = activeAccent.copy(alpha = 0.16f),
                                        contentColor = activeAccent
                                    ),
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("plus_${spec.kind.name}_${spec.denomination}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = strings.getString(R.string.cd_increase_count, denomName)
                                    )
                                }
                            }
                        }
                    }
                }

                // Reason Quick Chips & Free-Text Input
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.getString(R.string.tx_reason_label),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickReasons.forEach { label ->
                                    FilterChip(
                                        selected = reason == label,
                                        onClick = {
                                            reason = if (reason == label) "" else label
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = reason,
                                onValueChange = { if (it.length <= 120) reason = it },
                                placeholder = { Text(strings.getString(R.string.tx_reason_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = note,
                                onValueChange = { if (it.length <= 500) note = it },
                                label = { Text(strings.getString(R.string.tx_note_label)) },
                                placeholder = { Text(strings.getString(R.string.tx_note_hint)) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            errorMessage = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(strings.getString(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
