package com.arafat.moneyplant.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.arafat.moneyplant.data.export.ReportExporter
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.ChartBucketType
import com.arafat.moneyplant.domain.DenominationSpec
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReportEngine
import com.arafat.moneyplant.domain.ReportType
import com.arafat.moneyplant.ui.components.DenominationChip
import com.arafat.moneyplant.ui.components.ReportBarChart
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.LocalSemanticColors
import com.arafat.moneyplant.ui.theme.OutfitFontFamily
import com.example.R
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

private enum class DateTarget {
    DAILY, CUSTOM_START, CUSTOM_END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    transactions: List<CashTransaction>,
    enabledSpecs: List<DenominationSpec>,
    language: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current

    var reportType by remember { mutableStateOf(ReportType.MONTHLY) }
    var dailyDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedYearMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedYear by remember { mutableIntStateOf(LocalDate.now().year) }
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }

    var activeDateTarget by remember { mutableStateOf<DateTarget?>(null) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    val referenceDate = when (reportType) {
        ReportType.DAILY -> dailyDate
        ReportType.MONTHLY -> selectedYearMonth.atDay(1)
        ReportType.YEARLY -> LocalDate.of(selectedYear, 1, 1)
        ReportType.CUSTOM -> customStart
    }

    val report = remember(transactions, reportType, referenceDate, customStart, customEnd, enabledSpecs) {
        ReportEngine.generateReport(
            transactions = transactions,
            reportType = reportType,
            referenceDate = referenceDate,
            customStart = customStart,
            customEnd = customEnd,
            enabledSpecs = enabledSpecs
        )
    }

    val locale = remember(language) { Locale.forLanguageTag(language) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = strings.getString(R.string.report_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // Segmented control for Report Type
            item {
                val options = listOf(
                    ReportType.DAILY to strings.getString(R.string.report_daily),
                    ReportType.MONTHLY to strings.getString(R.string.report_monthly),
                    ReportType.YEARLY to strings.getString(R.string.report_yearly),
                    ReportType.CUSTOM to strings.getString(R.string.report_custom)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { idx, (type, label) ->
                        SegmentedButton(
                            selected = reportType == type,
                            onClick = { reportType = type },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                            modifier = Modifier.testTag("report_tab_${type.name.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Period Selector Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (reportType) {
                            ReportType.DAILY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { dailyDate = dailyDate.minusDays(1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                                    }
                                    TextButton(onClick = { activeDateTarget = DateTarget.DAILY }) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = MoneyFormatter.formatDate(dailyDate),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = OutfitFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(onClick = { dailyDate = dailyDate.plusDays(1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                    }
                                }
                            }
                            ReportType.MONTHLY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { selectedYearMonth = selectedYearMonth.minusMonths(1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                                    }
                                    TextButton(onClick = { showMonthYearPicker = true }) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val monthName = selectedYearMonth.month.getDisplayName(TextStyle.FULL, locale)
                                        Text(
                                            text = "$monthName ${selectedYearMonth.year}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(onClick = { selectedYearMonth = selectedYearMonth.plusMonths(1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                    }
                                }
                            }
                            ReportType.YEARLY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { selectedYear -= 1 }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                                    }
                                    Text(
                                        text = selectedYear.toString(),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(onClick = { selectedYear += 1 }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                    }
                                }
                            }
                            ReportType.CUSTOM -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { activeDateTarget = DateTarget.CUSTOM_START },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(strings.getString(R.string.report_start_date), style = MaterialTheme.typography.labelSmall)
                                            Text(MoneyFormatter.formatDate(customStart), fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { activeDateTarget = DateTarget.CUSTOM_END },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(strings.getString(R.string.report_end_date), style = MaterialTheme.typography.labelSmall)
                                            Text(MoneyFormatter.formatDate(customEnd), fontFamily = OutfitFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Exact DD-MM-YYYY period display
                        Text(
                            text = "${strings.getString(R.string.report_period_label)}: ${MoneyFormatter.formatDate(report.startDate)} – ${MoneyFormatter.formatDate(report.endDate)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = OutfitFontFamily,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }

            // Export PDF / CSV row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val pdfFile = ReportExporter.exportPdfFile(context, report, strings)
                            shareReportFile(context, pdfFile, "application/pdf")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_export_pdf")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.getString(R.string.report_export_pdf), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            val csvFile = ReportExporter.exportCsvFile(context, report, strings)
                            shareReportFile(context, csvFile, "text/csv")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_export_csv")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.getString(R.string.report_export_csv), maxLines = 1)
                    }
                }
            }

            // Empty period notice (while still showing opening & closing balances)
            if (!report.hasTransactionsInPeriod) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = strings.getString(R.string.report_empty_period),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Summary Cards Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryStatCard(
                            title = strings.getString(R.string.report_total_deposit),
                            value = MoneyFormatter.formatTaka(report.totals.depositedAmount),
                            subtitle = strings.getString(R.string.report_pieces_count, report.totals.depositedCount),
                            valueColor = semantic.deposit,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            title = strings.getString(R.string.report_total_withdrawal),
                            value = MoneyFormatter.formatTaka(report.totals.withdrawnAmount),
                            subtitle = strings.getString(R.string.report_pieces_count, report.totals.withdrawnCount),
                            valueColor = semantic.withdrawal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryStatCard(
                            title = strings.getString(R.string.report_net_change),
                            value = MoneyFormatter.formatSignedTaka(report.totals.netAmount),
                            subtitle = "${strings.getString(R.string.report_opening_balance)}: ${MoneyFormatter.formatTaka(report.totals.openingAmount)}",
                            valueColor = if (report.totals.netAmount >= 0L) semantic.deposit else semantic.withdrawal,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            title = strings.getString(R.string.report_closing_balance),
                            value = MoneyFormatter.formatTaka(report.totals.closingAmount),
                            subtitle = strings.getString(R.string.report_pieces_count, report.totals.closingCount),
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Comparison with previous period
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.getString(R.string.report_comparison_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val prevRange = "${MoneyFormatter.formatDate(report.comparison.prevStartDate)} – ${MoneyFormatter.formatDate(report.comparison.prevEndDate)}"
                        Text(
                            text = strings.getString(R.string.report_prev_period_range, prevRange),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ComparisonCol(
                                label = strings.getString(R.string.action_deposit),
                                delta = report.comparison.depositDelta,
                                positiveColor = semantic.deposit,
                                negativeColor = semantic.withdrawal
                            )
                            ComparisonCol(
                                label = strings.getString(R.string.action_withdraw),
                                delta = report.comparison.withdrawalDelta,
                                positiveColor = semantic.withdrawal,
                                negativeColor = semantic.deposit
                            )
                            ComparisonCol(
                                label = strings.getString(R.string.report_net_change),
                                delta = report.comparison.netDelta,
                                positiveColor = semantic.deposit,
                                negativeColor = semantic.withdrawal
                            )
                        }
                    }
                }
            }

            // Bar Chart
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
                            text = strings.getString(R.string.report_chart_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        ReportBarChart(
                            buckets = report.chartBuckets,
                            bucketLabelFormatter = { bucket ->
                                when (report.chartBucketType) {
                                    ChartBucketType.DENOMINATION -> bucket.key
                                    ChartBucketType.DAY -> bucket.key
                                    ChartBucketType.MONTH -> {
                                        val m = bucket.monthOfYear
                                        if (m != null && reportType == ReportType.YEARLY) {
                                            Month.of(m).getDisplayName(TextStyle.SHORT, locale)
                                        } else {
                                            bucket.key
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Most Deposited & Most Withdrawn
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
                            text = strings.getString(R.string.report_highlights_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = semantic.deposit, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = strings.getString(R.string.report_most_deposited),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                val md = report.mostDeposited
                                if (md != null) {
                                    DenominationChip(key = md.key, compact = true)
                                    Text(
                                        text = "${MoneyFormatter.formatTaka(md.depositedAmount)} (${md.depositedCount})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.deposit
                                    )
                                } else {
                                    Text(
                                        text = strings.getString(R.string.report_none),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, tint = semantic.withdrawal, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = strings.getString(R.string.report_most_withdrawn),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                val mw = report.mostWithdrawn
                                if (mw != null) {
                                    DenominationChip(key = mw.key, compact = true)
                                    Text(
                                        text = "${MoneyFormatter.formatTaka(mw.withdrawnAmount)} (${mw.withdrawnCount})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.withdrawal
                                    )
                                } else {
                                    Text(
                                        text = strings.getString(R.string.report_none),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Denomination-wise Table (9 columns, horizontally scrollable)
            item {
                Text(
                    text = strings.getString(R.string.report_denomination_table),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Column {
                            // Header Row
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TableCell(strings.getString(R.string.col_note_coin), 112.dp, bold = true, alignEnd = false)
                                TableCell(strings.getString(R.string.col_opening_count), 72.dp, bold = true)
                                TableCell(strings.getString(R.string.col_deposited_count), 72.dp, bold = true)
                                TableCell(strings.getString(R.string.col_deposited_amount), 96.dp, bold = true)
                                TableCell(strings.getString(R.string.col_withdrawn_count), 72.dp, bold = true)
                                TableCell(strings.getString(R.string.col_withdrawn_amount), 96.dp, bold = true)
                                TableCell(strings.getString(R.string.col_net_amount), 96.dp, bold = true)
                                TableCell(strings.getString(R.string.col_closing_count), 72.dp, bold = true)
                                TableCell(strings.getString(R.string.col_closing_amount), 104.dp, bold = true)
                            }

                            report.rows.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .background(
                                            if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.width(112.dp)) {
                                        DenominationChip(key = row.key, compact = true)
                                    }
                                    TableCell(row.openingCount.toString(), 72.dp)
                                    TableCell(row.depositedCount.toString(), 72.dp)
                                    TableCell(MoneyFormatter.formatTaka(row.depositedAmount), 96.dp)
                                    TableCell(row.withdrawnCount.toString(), 72.dp)
                                    TableCell(MoneyFormatter.formatTaka(row.withdrawnAmount), 96.dp)
                                    TableCell(MoneyFormatter.formatSignedTaka(row.netAmount), 96.dp)
                                    TableCell(row.closingCount.toString(), 72.dp)
                                    TableCell(MoneyFormatter.formatTaka(row.closingAmount), 104.dp, bold = true)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }

                            // Total Row
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TableCell(strings.getString(R.string.label_total), 112.dp, bold = true, alignEnd = false)
                                TableCell(report.totals.openingCount.toString(), 72.dp, bold = true)
                                TableCell(report.totals.depositedCount.toString(), 72.dp, bold = true)
                                TableCell(MoneyFormatter.formatTaka(report.totals.depositedAmount), 96.dp, bold = true)
                                TableCell(report.totals.withdrawnCount.toString(), 72.dp, bold = true)
                                TableCell(MoneyFormatter.formatTaka(report.totals.withdrawnAmount), 96.dp, bold = true)
                                TableCell(MoneyFormatter.formatSignedTaka(report.totals.netAmount), 96.dp, bold = true)
                                TableCell(report.totals.closingCount.toString(), 72.dp, bold = true)
                                TableCell(MoneyFormatter.formatTaka(report.totals.closingAmount), 104.dp, bold = true)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }

    // Date Picker for Daily or Custom Start/End
    val target = activeDateTarget
    if (target != null) {
        val current = when (target) {
            DateTarget.DAILY -> dailyDate
            DateTarget.CUSTOM_START -> customStart
            DateTarget.CUSTOM_END -> customEnd
        }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { activeDateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            when (target) {
                                DateTarget.DAILY -> dailyDate = picked
                                DateTarget.CUSTOM_START -> customStart = picked
                                DateTarget.CUSTOM_END -> customEnd = picked
                            }
                        }
                        activeDateTarget = null
                    }
                ) {
                    Text(strings.getString(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDateTarget = null }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showMonthYearPicker) {
        var tempYear by remember { mutableIntStateOf(selectedYearMonth.year) }
        var tempMonth by remember { mutableIntStateOf(selectedYearMonth.monthValue) }
        AlertDialog(
            onDismissRequest = { showMonthYearPicker = false },
            title = { Text(strings.getString(R.string.report_pick_month_year)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { tempYear -= 1 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                        }
                        Text(
                            text = tempYear.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { tempYear += 1 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }

                    // 4x3 Month Grid
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (rowIdx in 0..3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (colIdx in 1..3) {
                                    val m = rowIdx * 3 + colIdx
                                    val isSelected = m == tempMonth
                                    val mName = Month.of(m).getDisplayName(TextStyle.SHORT, locale)
                                    if (isSelected) {
                                        Button(
                                            onClick = { tempMonth = m },
                                            contentPadding = PaddingValues(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(mName, maxLines = 1)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { tempMonth = m },
                                            contentPadding = PaddingValues(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(mName, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedYearMonth = YearMonth.of(tempYear, tempMonth)
                        showMonthYearPicker = false
                    }
                ) {
                    Text(strings.getString(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMonthYearPicker = false }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    value: String,
    subtitle: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ComparisonCol(
    label: String,
    delta: Long,
    positiveColor: androidx.compose.ui.graphics.Color,
    negativeColor: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = MoneyFormatter.formatSignedTaka(delta),
            style = MaterialTheme.typography.titleSmall,
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.Bold,
            color = when {
                delta > 0L -> positiveColor
                delta < 0L -> negativeColor
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun TableCell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    alignEnd: Boolean = true
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = OutfitFontFamily,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}

private fun shareReportFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, file.name))
}
