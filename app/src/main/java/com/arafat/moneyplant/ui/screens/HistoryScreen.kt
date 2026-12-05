package com.arafat.moneyplant.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arafat.moneyplant.data.repository.SaveResult
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.Denominations
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.StockConflict
import com.arafat.moneyplant.domain.SyncState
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

private enum class HistoryTypeFilter {
    ALL, DEPOSIT, WITHDRAWAL
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    transactions: List<CashTransaction>,
    isSignedIn: Boolean,
    onEditTransaction: (CashTransaction) -> Unit,
    onDeleteTransaction: suspend (String) -> SaveResult,
    formatDeleteConflict: (StockConflict) -> String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val semantic = LocalSemanticColors.current
    val scope = rememberCoroutineScope()

    var typeFilter by remember { mutableStateOf(HistoryTypeFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf<LocalDate?>(null) }
    var endDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    var selectedTransaction by remember { mutableStateOf<CashTransaction?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    val filtered = remember(transactions, typeFilter, searchQuery, startDate, endDate) {
        val q = searchQuery.trim().lowercase()
        transactions.filter { tx ->
            val matchesType = when (typeFilter) {
                HistoryTypeFilter.ALL -> true
                HistoryTypeFilter.DEPOSIT -> tx.type == TransactionType.DEPOSIT
                HistoryTypeFilter.WITHDRAWAL -> tx.type == TransactionType.WITHDRAWAL
            }
            val matchesDate = (startDate == null || !tx.date.isBefore(startDate)) &&
                (endDate == null || !tx.date.isAfter(endDate))
            val matchesQuery = q.isEmpty() ||
                (tx.reason?.lowercase()?.contains(q) == true) ||
                (tx.note?.lowercase()?.contains(q) == true)
            matchesType && matchesDate && matchesQuery
        }.sortedWith(compareByDescending<CashTransaction> { it.date }.thenByDescending { it.createdAt })
    }

    val grouped = remember(filtered) {
        filtered.groupBy { it.date }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Top Filters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.getString(R.string.history_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.getString(R.string.history_search_hint)) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = strings.getString(R.string.action_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = typeFilter == HistoryTypeFilter.ALL,
                        onClick = { typeFilter = HistoryTypeFilter.ALL },
                        label = { Text(strings.getString(R.string.history_filter_all)) }
                    )
                    FilterChip(
                        selected = typeFilter == HistoryTypeFilter.DEPOSIT,
                        onClick = { typeFilter = HistoryTypeFilter.DEPOSIT },
                        label = { Text(strings.getString(R.string.history_filter_deposit)) }
                    )
                    FilterChip(
                        selected = typeFilter == HistoryTypeFilter.WITHDRAWAL,
                        onClick = { typeFilter = HistoryTypeFilter.WITHDRAWAL },
                        label = { Text(strings.getString(R.string.history_filter_withdraw)) }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    FilterChip(
                        selected = startDate != null || endDate != null,
                        onClick = { showDateRangeDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = strings.getString(R.string.history_date_range),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            val label = if (startDate != null && endDate != null) {
                                "${MoneyFormatter.formatDate(startDate!!).take(5)}–${MoneyFormatter.formatDate(endDate!!).take(5)}"
                            } else {
                                strings.getString(R.string.history_date_range_all)
                            }
                            Text(label, maxLines = 1)
                        }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = strings.getString(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.getString(R.string.history_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    grouped.forEach { (date, dayList) ->
                        stickyHeader(key = "header_$date") {
                            Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = MoneyFormatter.formatDate(date),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = OutfitFontFamily,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }

                        items(dayList, key = { it.id }) { tx ->
                            val isDeposit = tx.type == TransactionType.DEPOSIT
                            val accent = if (isDeposit) semantic.deposit else semantic.withdrawal
                            val container = if (isDeposit) semantic.depositContainer else semantic.withdrawalContainer

                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        deleteError = null
                                        selectedTransaction = tx
                                    }
                                    .testTag("history_item_${tx.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(container),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isDeposit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                            contentDescription = if (isDeposit) {
                                                strings.getString(R.string.action_deposit)
                                            } else {
                                                strings.getString(R.string.action_withdraw)
                                            },
                                            tint = accent
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = tx.reason?.takeIf { it.isNotBlank() }
                                                ?: if (isDeposit) strings.getString(R.string.action_deposit)
                                                else strings.getString(R.string.action_withdraw),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${MoneyFormatter.formatDate(tx.date)} • ${strings.getString(R.string.history_pieces_format, tx.totalCount)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isSignedIn) {
                                                val syncIcon = when (tx.syncState) {
                                                    SyncState.SYNCED -> Icons.Filled.CloudDone
                                                    SyncState.PENDING -> Icons.Filled.CloudUpload
                                                    SyncState.ERROR -> Icons.Filled.CloudOff
                                                }
                                                Icon(
                                                    imageVector = syncIcon,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = when (tx.syncState) {
                                                        SyncState.SYNCED -> semantic.deposit
                                                        SyncState.PENDING -> MaterialTheme.colorScheme.tertiary
                                                        SyncState.ERROR -> MaterialTheme.colorScheme.error
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = (if (isDeposit) "+" else "-") + MoneyFormatter.formatTaka(tx.totalAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }

    // Detail Bottom Sheet
    val detailTx = selectedTransaction
    if (detailTx != null) {
        val isDeposit = detailTx.type == TransactionType.DEPOSIT
        val accent = if (isDeposit) semantic.deposit else semantic.withdrawal

        ModalBottomSheet(
            onDismissRequest = {
                selectedTransaction = null
                deleteError = null
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = strings.getString(R.string.tx_detail_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = MoneyFormatter.formatDate(detailTx.date),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = (if (isDeposit) "+" else "-") + MoneyFormatter.formatTaka(detailTx.totalAmount),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }

                if (!detailTx.reason.isNullOrBlank()) {
                    Text(
                        text = "${strings.getString(R.string.tx_reason_label)}: ${detailTx.reason}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (!detailTx.note.isNullOrBlank()) {
                    Text(
                        text = "${strings.getString(R.string.tx_note_label)}: ${detailTx.note}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isSignedIn) {
                    val syncLabel = when (detailTx.syncState) {
                        SyncState.SYNCED -> strings.getString(R.string.tx_sync_synced)
                        SyncState.PENDING -> strings.getString(R.string.tx_sync_pending)
                        SyncState.ERROR -> strings.getString(R.string.tx_sync_error)
                    }
                    Text(
                        text = syncLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                detailTx.items
                    .sortedBy { Denominations.sortOrder(it.key) }
                    .forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DenominationChip(key = item.key, compact = true)
                            Text(
                                text = "× ${item.count}",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = MoneyFormatter.formatTaka(item.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.getString(R.string.label_total)} (${detailTx.totalCount})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = MoneyFormatter.formatTaka(detailTx.totalAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }

                if (deleteError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = deleteError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedTransaction = null
                            onEditTransaction(detailTx)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_edit_button")
                    ) {
                        Icon(imageVector = Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(strings.getString(R.string.action_edit))
                    }

                    Button(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_delete_button")
                    ) {
                        Icon(imageVector = Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(strings.getString(R.string.action_delete))
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && detailTx != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.getString(R.string.tx_delete_confirm_title)) },
            text = { Text(strings.getString(R.string.tx_delete_confirm_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            when (val res = onDeleteTransaction(detailTx.id)) {
                                SaveResult.Success -> {
                                    selectedTransaction = null
                                    deleteError = null
                                }
                                is SaveResult.Conflict -> {
                                    deleteError = formatDeleteConflict(res.conflict)
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.getString(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        )
    }

    if (showDateRangeDialog) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = startDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialSelectedEndDateMillis = endDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        )
        AlertDialog(
            onDismissRequest = { showDateRangeDialog = false },
            title = { Text(strings.getString(R.string.history_date_range)) },
            text = {
                Box(modifier = Modifier.height(380.dp)) {
                    DateRangePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        startDate = state.selectedStartDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        endDate = state.selectedEndDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDateRangeDialog = false
                    }
                ) {
                    Text(strings.getString(R.string.action_ok))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            startDate = null
                            endDate = null
                            showDateRangeDialog = false
                        }
                    ) {
                        Text(strings.getString(R.string.action_clear))
                    }
                    TextButton(onClick = { showDateRangeDialog = false }) {
                        Text(strings.getString(R.string.action_cancel))
                    }
                }
            }
        )
    }
}
