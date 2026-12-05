package com.arafat.moneyplant.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.arafat.moneyplant.domain.PlantStage

@Composable
fun MoneyPlantIllustration(
    stage: PlantStage,
    modifier: Modifier = Modifier
) {
    val targetStageIndex = when (stage) {
        PlantStage.SEED -> 1f
        PlantStage.SPROUT -> 2f
        PlantStage.SMALL_PLANT -> 3f
        PlantStage.TREE -> 4f
        PlantStage.FRUIT_TREE -> 5f
    }
    val growth by animateFloatAsState(
        targetValue = targetStageIndex,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "plant_growth"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f

        val potTopY = h * 0.72f
        val potBottomY = h * 0.94f
        val potTopWidth = w * 0.44f
        val potBottomWidth = w * 0.30f

        // Soft ground glow
        drawOval(
            color = Color(0x22146C43),
            topLeft = Offset(cx - potBottomWidth * 0.72f, potBottomY - h * 0.03f),
            size = Size(potBottomWidth * 1.44f, h * 0.06f)
        )

        // Pot body
        val potPath = Path().apply {
            moveTo(cx - potTopWidth / 2f, potTopY)
            lineTo(cx + potTopWidth / 2f, potTopY)
            lineTo(cx + potBottomWidth / 2f, potBottomY)
            lineTo(cx - potBottomWidth / 2f, potBottomY)
            close()
        }
        drawPath(potPath, color = Color(0xFFC86D44))

        // Pot rim
        drawRoundRect(
            color = Color(0xFFD98258),
            topLeft = Offset(cx - potTopWidth * 0.56f, potTopY - h * 0.045f),
            size = Size(potTopWidth * 1.12f, h * 0.065f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )

        // Soil mound
        drawOval(
            color = Color(0xFF4E342E),
            topLeft = Offset(cx - potTopWidth * 0.42f, potTopY - h * 0.03f),
            size = Size(potTopWidth * 0.84f, h * 0.04f)
        )

        // Coin emblem on pot
        drawCircle(
            color = Color(0xFFF5B700),
            radius = w * 0.06f,
            center = Offset(cx, (potTopY + potBottomY) * 0.52f)
        )
        drawCircle(
            color = Color(0xFFFFE082),
            radius = w * 0.035f,
            center = Offset(cx, (potTopY + potBottomY) * 0.52f),
            style = Stroke(width = w * 0.01f)
        )

        val soilBaseY = potTopY - h * 0.02f

        when {
            growth < 1.5f -> {
                // Stage 1: Seed nestled in soil
                drawOval(
                    color = Color(0xFF8D6E63),
                    topLeft = Offset(cx - w * 0.055f, soilBaseY - h * 0.06f),
                    size = Size(w * 0.11f, h * 0.07f)
                )
                drawArc(
                    color = Color(0xFF66BB6A),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - w * 0.03f, soilBaseY - h * 0.09f),
                    size = Size(w * 0.06f, h * 0.06f),
                    style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
                )
            }
            growth < 2.5f -> {
                // Stage 2: Fresh Sprout
                val stemTop = soilBaseY - h * 0.24f
                drawLine(
                    color = Color(0xFF2E7D32),
                    start = Offset(cx, soilBaseY),
                    end = Offset(cx, stemTop),
                    strokeWidth = w * 0.032f,
                    cap = StrokeCap.Round
                )
                drawLeaf(Offset(cx, stemTop + h * 0.04f), -w * 0.15f, -h * 0.10f, Color(0xFF43A047))
                drawLeaf(Offset(cx, stemTop + h * 0.02f), w * 0.16f, -h * 0.11f, Color(0xFF66BB6A))
            }
            growth < 3.5f -> {
                // Stage 3: Small Plant with 4 leaves
                val stemTop = soilBaseY - h * 0.36f
                drawStemCurve(cx, soilBaseY, cx, stemTop, w * 0.04f, Color(0xFF1B5E20))
                drawLeaf(Offset(cx, soilBaseY - h * 0.15f), -w * 0.19f, -h * 0.10f, Color(0xFF2E7D32))
                drawLeaf(Offset(cx, soilBaseY - h * 0.20f), w * 0.20f, -h * 0.11f, Color(0xFF388E3C))
                drawLeaf(Offset(cx, stemTop + h * 0.04f), -w * 0.16f, -h * 0.13f, Color(0xFF43A047))
                drawLeaf(Offset(cx, stemTop + h * 0.02f), w * 0.16f, -h * 0.14f, Color(0xFF66BB6A))
            }
            growth < 4.5f -> {
                // Stage 4: Lush Tree
                val trunkTop = soilBaseY - h * 0.34f
                drawStemCurve(cx, soilBaseY, cx, trunkTop, w * 0.068f, Color(0xFF5D4037))
                drawCanopyCluster(cx, trunkTop - h * 0.08f, w * 0.26f, Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF43A047))
            }
            else -> {
                // Stage 5: Flourishing Fruit Tree with golden taka coins!
                val trunkTop = soilBaseY - h * 0.36f
                drawStemCurve(cx, soilBaseY, cx, trunkTop, w * 0.075f, Color(0xFF5D4037))
                drawCanopyCluster(cx, trunkTop - h * 0.10f, w * 0.30f, Color(0xFF145A32), Color(0xFF229954), Color(0xFF52BE80))

                val coinOffsets = listOf(
                    Offset(cx - w * 0.16f, trunkTop - h * 0.08f),
                    Offset(cx + w * 0.17f, trunkTop - h * 0.11f),
                    Offset(cx - w * 0.05f, trunkTop - h * 0.22f),
                    Offset(cx + w * 0.07f, trunkTop + h * 0.01f),
                    Offset(cx - w * 0.19f, trunkTop - h * 0.19f)
                )
                for (pos in coinOffsets) {
                    drawCircle(
                        color = Color(0xFFF59E0B),
                        radius = w * 0.036f,
                        center = pos
                    )
                    drawCircle(
                        color = Color(0xFFFEF08A),
                        radius = w * 0.022f,
                        center = pos
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawStemCurve(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    strokeWidth: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(startX, startY)
        cubicTo(
            startX - strokeWidth * 0.6f,
            (startY + endY) * 0.55f,
            endX + strokeWidth * 0.6f,
            (startY + endY) * 0.35f,
            endX,
            endY
        )
    }
    drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
}

private fun DrawScope.drawLeaf(
    anchor: Offset,
    dx: Float,
    dy: Float,
    color: Color
) {
    val tip = Offset(anchor.x + dx, anchor.y + dy)
    val path = Path().apply {
        moveTo(anchor.x, anchor.y)
        quadraticTo(
            anchor.x + dx * 0.25f,
            anchor.y + dy * 1.15f,
            tip.x,
            tip.y
        )
        quadraticTo(
            anchor.x + dx * 0.95f,
            anchor.y + dy * 0.15f,
            anchor.x,
            anchor.y
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawCanopyCluster(
    cx: Float,
    cy: Float,
    radius: Float,
    backColor: Color,
    midColor: Color,
    frontColor: Color
) {
    drawCircle(color = backColor, radius = radius * 0.85f, center = Offset(cx - radius * 0.55f, cy + radius * 0.15f))
    drawCircle(color = backColor, radius = radius * 0.85f, center = Offset(cx + radius * 0.55f, cy + radius * 0.15f))
    drawCircle(color = midColor, radius = radius * 0.95f, center = Offset(cx, cy - radius * 0.25f))
    drawCircle(color = frontColor, radius = radius * 0.72f, center = Offset(cx - radius * 0.22f, cy - radius * 0.05f))
    drawCircle(color = frontColor, radius = radius * 0.68f, center = Offset(cx + radius * 0.26f, cy + radius * 0.02f))
}
