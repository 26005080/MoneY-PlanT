package com.arafat.moneyplant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.ReportChartBucket
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.LocalSemanticColors
import com.example.R

@Composable
fun ReportBarChart(
    buckets: List<ReportChartBucket>,
    bucketLabelFormatter: (ReportChartBucket) -> String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val strings = LocalAppStrings.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    val maxValue = buckets.maxOfOrNull { maxOf(it.depositAmount, it.withdrawalAmount) }?.coerceAtLeast(1L) ?: 1L
    val slotWidth = if (buckets.size <= 10) 54.dp else 40.dp
    val totalChartWidth = (slotWidth * buckets.size.coerceAtLeast(1)).coerceAtLeast(260.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendItem(color = semantic.deposit, label = strings.getString(R.string.action_deposit))
            LegendItem(color = semantic.withdrawal, label = strings.getString(R.string.action_withdraw))
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Max: ${MoneyFormatter.formatTaka(maxValue)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.width(totalChartWidth)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                ) {
                    val h = size.height
                    val w = size.width
                    val count = buckets.size.coerceAtLeast(1)
                    val slotW = w / count
                    val barW = (slotW * 0.28f).coerceIn(6f, 22f)
                    val gap = (barW * 0.28f).coerceAtLeast(3f)

                    // Horizontal guidelines
                    for (step in 0..3) {
                        val y = h * (step / 3f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.55f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }

                    buckets.forEachIndexed { idx, bucket ->
                        val centerX = slotW * idx + slotW / 2f
                        val depH = ((bucket.depositAmount.toFloat() / maxValue.toFloat()) * (h - 8f)).coerceAtLeast(0f)
                        val wdrH = ((bucket.withdrawalAmount.toFloat() / maxValue.toFloat()) * (h - 8f)).coerceAtLeast(0f)

                        if (bucket.depositAmount > 0L) {
                            drawRoundRect(
                                color = semantic.deposit,
                                topLeft = Offset(centerX - barW - gap / 2f, h - depH.coerceAtLeast(4f)),
                                size = Size(barW, depH.coerceAtLeast(4f)),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                        if (bucket.withdrawalAmount > 0L) {
                            drawRoundRect(
                                color = semantic.withdrawal,
                                topLeft = Offset(centerX + gap / 2f, h - wdrH.coerceAtLeast(4f)),
                                size = Size(barW, wdrH.coerceAtLeast(4f)),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEach { bucket ->
                        Text(
                            text = bucketLabelFormatter(bucket),
                            modifier = Modifier.width(slotWidth),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
