package com.arafat.moneyplant.data.export

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.arafat.moneyplant.domain.FinancialReport
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReportType
import com.example.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

object ReportExporter {

    private fun denominationLabel(res: Resources, key: MoneyKey): String {
        val resId = if (key.kind == MoneyKind.NOTE) R.string.denomination_note_format else R.string.denomination_coin_format
        return res.getString(resId, key.denomination)
    }

    private fun reportTitle(res: Resources, reportType: ReportType): String {
        val typeLabel = when (reportType) {
            ReportType.DAILY -> res.getString(R.string.report_daily)
            ReportType.MONTHLY -> res.getString(R.string.report_monthly)
            ReportType.YEARLY -> res.getString(R.string.report_yearly)
            ReportType.CUSTOM -> res.getString(R.string.report_custom)
        }
        return "${res.getString(R.string.app_name)} - ${res.getString(R.string.report_title)} ($typeLabel)"
    }

    private fun escapeCsv(cell: String): String {
        val needsQuotes = cell.contains(',') || cell.contains('"') || cell.contains('\n') || cell.contains('\r')
        if (!needsQuotes) return cell
        return "\"${cell.replace("\"", "\"\"")}\""
    }

    fun buildCsvString(report: FinancialReport, res: Resources): String {
        val sb = StringBuilder()
        val periodText = "${MoneyFormatter.formatDate(report.startDate)} - ${MoneyFormatter.formatDate(report.endDate)}"

        sb.appendLine(listOf(reportTitle(res, report.reportType)).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_period_label), periodText).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_opening_balance), MoneyFormatter.formatTaka(report.totals.openingAmount)).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_total_deposit), MoneyFormatter.formatTaka(report.totals.depositedAmount)).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_total_withdrawal), MoneyFormatter.formatTaka(report.totals.withdrawnAmount)).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_net_change), MoneyFormatter.formatSignedTaka(report.totals.netAmount)).joinToString(",") { escapeCsv(it) })
        sb.appendLine(listOf(res.getString(R.string.report_closing_balance), MoneyFormatter.formatTaka(report.totals.closingAmount)).joinToString(",") { escapeCsv(it) })
        sb.appendLine()

        val headers = listOf(
            res.getString(R.string.col_note_coin),
            res.getString(R.string.col_opening_count),
            res.getString(R.string.col_deposited_count),
            res.getString(R.string.col_deposited_amount),
            res.getString(R.string.col_withdrawn_count),
            res.getString(R.string.col_withdrawn_amount),
            res.getString(R.string.col_net_amount),
            res.getString(R.string.col_closing_count),
            res.getString(R.string.col_closing_amount)
        )
        sb.appendLine(headers.joinToString(",") { escapeCsv(it) })

        for (row in report.rows) {
            val line = listOf(
                denominationLabel(res, row.key),
                row.openingCount.toString(),
                row.depositedCount.toString(),
                MoneyFormatter.formatTaka(row.depositedAmount),
                row.withdrawnCount.toString(),
                MoneyFormatter.formatTaka(row.withdrawnAmount),
                MoneyFormatter.formatSignedTaka(row.netAmount),
                row.closingCount.toString(),
                MoneyFormatter.formatTaka(row.closingAmount)
            )
            sb.appendLine(line.joinToString(",") { escapeCsv(it) })
        }

        val totalLine = listOf(
            res.getString(R.string.label_total),
            report.totals.openingCount.toString(),
            report.totals.depositedCount.toString(),
            MoneyFormatter.formatTaka(report.totals.depositedAmount),
            report.totals.withdrawnCount.toString(),
            MoneyFormatter.formatTaka(report.totals.withdrawnAmount),
            MoneyFormatter.formatSignedTaka(report.totals.netAmount),
            report.totals.closingCount.toString(),
            MoneyFormatter.formatTaka(report.totals.closingAmount)
        )
        sb.appendLine(totalLine.joinToString(",") { escapeCsv(it) })

        return sb.toString()
    }

    fun generateCsvBytes(report: FinancialReport, res: Resources): ByteArray {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val contentBytes = buildCsvString(report, res).toByteArray(Charsets.UTF_8)
        return ByteArrayOutputStream(bom.size + contentBytes.size).apply {
            write(bom)
            write(contentBytes)
        }.toByteArray()
    }

    fun exportCsvFile(context: Context, report: FinancialReport, res: Resources): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "moneyplant_report_${report.startDate}_${report.endDate}.csv"
        val file = File(dir, fileName)
        file.writeBytes(generateCsvBytes(report, res))
        return file
    }

    fun exportPdfFile(context: Context, report: FinancialReport, res: Resources): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "moneyplant_report_${report.startDate}_${report.endDate}.pdf"
        val file = File(dir, fileName)

        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply {
            color = Color.rgb(27, 94, 32)
            style = Paint.Style.FILL
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 242, 224)
            textSize = 11f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(27, 94, 32)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(33, 37, 41)
            textSize = 9.5f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 28)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderBgPaint = Paint().apply {
            color = Color.rgb(232, 245, 233)
            style = Paint.Style.FILL
        }
        val altRowBgPaint = Paint().apply {
            color = Color.rgb(248, 250, 248)
            style = Paint.Style.FILL
        }
        val linePaint = Paint().apply {
            color = Color.rgb(200, 215, 202)
            strokeWidth = 0.8f
        }

        // Top banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 74f, headerPaint)
        canvas.drawText(reportTitle(res, report.reportType), margin, 32f, titlePaint)
        val periodText = "${res.getString(R.string.report_period_label)}: ${MoneyFormatter.formatDate(report.startDate)} - ${MoneyFormatter.formatDate(report.endDate)}"
        canvas.drawText(periodText, margin, 54f, subtitlePaint)

        var y = 98f
        // Summary lines
        canvas.drawText(
            "${res.getString(R.string.report_opening_balance)}: ${MoneyFormatter.formatTaka(report.totals.openingAmount)}   |   " +
                "${res.getString(R.string.report_closing_balance)}: ${MoneyFormatter.formatTaka(report.totals.closingAmount)}",
            margin,
            y,
            boldPaint
        )
        y += 18f
        canvas.drawText(
            "${res.getString(R.string.report_total_deposit)}: ${MoneyFormatter.formatTaka(report.totals.depositedAmount)} (${report.totals.depositedCount})   |   " +
                "${res.getString(R.string.report_total_withdrawal)}: ${MoneyFormatter.formatTaka(report.totals.withdrawnAmount)} (${report.totals.withdrawnCount})   |   " +
                "${res.getString(R.string.report_net_change)}: ${MoneyFormatter.formatSignedTaka(report.totals.netAmount)}",
            margin,
            y,
            bodyPaint
        )
        y += 18f
        val prevRange = "${MoneyFormatter.formatDate(report.comparison.prevStartDate)} - ${MoneyFormatter.formatDate(report.comparison.prevEndDate)}"
        canvas.drawText(
            "${res.getString(R.string.report_comparison_title)} ($prevRange): " +
                "${res.getString(R.string.report_total_deposit)} ${MoneyFormatter.formatSignedTaka(report.comparison.depositDelta)}, " +
                "${res.getString(R.string.report_total_withdrawal)} ${MoneyFormatter.formatSignedTaka(report.comparison.withdrawalDelta)}, " +
                "${res.getString(R.string.report_net_change)} ${MoneyFormatter.formatSignedTaka(report.comparison.netDelta)}",
            margin,
            y,
            bodyPaint
        )

        y += 24f
        canvas.drawText(res.getString(R.string.report_denomination_table), margin, y, sectionPaint)
        y += 10f

        // 9 columns across available width (595 - 56 = 539)
        val colX = floatArrayOf(
            margin,       // Note/Coin
            margin + 78f, // Opening
            margin + 126f,// Dep Qty
            margin + 174f,// Dep Amt
            margin + 236f,// Wdr Qty
            margin + 284f,// Wdr Amt
            margin + 346f,// Net Amt
            margin + 412f,// Closing
            margin + 462f // Closing Amt
        )

        val headers = listOf(
            res.getString(R.string.col_note_coin),
            res.getString(R.string.col_opening_count),
            res.getString(R.string.col_deposited_count),
            res.getString(R.string.col_deposited_amount),
            res.getString(R.string.col_withdrawn_count),
            res.getString(R.string.col_withdrawn_amount),
            res.getString(R.string.col_net_amount),
            res.getString(R.string.col_closing_count),
            res.getString(R.string.col_closing_amount)
        )

        val rowHeight = 22f
        canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, tableHeaderBgPaint)
        val headerTextPaint = Paint(boldPaint).apply { textSize = 8f }
        headers.forEachIndexed { idx, h ->
            canvas.drawText(h, colX[idx] + 2f, y + 14f, headerTextPaint)
        }
        y += rowHeight

        val cellPaint = Paint(bodyPaint).apply { textSize = 8.2f }
        report.rows.forEachIndexed { index, row ->
            if (index % 2 == 1) {
                canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altRowBgPaint)
            }
            val values = listOf(
                denominationLabel(res, row.key),
                row.openingCount.toString(),
                row.depositedCount.toString(),
                MoneyFormatter.formatTaka(row.depositedAmount),
                row.withdrawnCount.toString(),
                MoneyFormatter.formatTaka(row.withdrawnAmount),
                MoneyFormatter.formatSignedTaka(row.netAmount),
                row.closingCount.toString(),
                MoneyFormatter.formatTaka(row.closingAmount)
            )
            values.forEachIndexed { colIdx, text ->
                canvas.drawText(text, colX[colIdx] + 2f, y + 14f, cellPaint)
            }
            canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, linePaint)
            y += rowHeight
        }

        // Total row
        canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, tableHeaderBgPaint)
        val totalValues = listOf(
            res.getString(R.string.label_total),
            report.totals.openingCount.toString(),
            report.totals.depositedCount.toString(),
            MoneyFormatter.formatTaka(report.totals.depositedAmount),
            report.totals.withdrawnCount.toString(),
            MoneyFormatter.formatTaka(report.totals.withdrawnAmount),
            MoneyFormatter.formatSignedTaka(report.totals.netAmount),
            report.totals.closingCount.toString(),
            MoneyFormatter.formatTaka(report.totals.closingAmount)
        )
        totalValues.forEachIndexed { colIdx, text ->
            canvas.drawText(text, colX[colIdx] + 2f, y + 14f, headerTextPaint)
        }
        y += rowHeight + 18f

        val generatedText = res.getString(R.string.report_generated_at, MoneyFormatter.formatDate(LocalDate.now()))
        canvas.drawText(generatedText, margin, (pageHeight - 24).toFloat(), bodyPaint)

        document.finishPage(page)
        FileOutputStream(file).use { out ->
            document.writeTo(out)
        }
        document.close()
        return file
    }
}
