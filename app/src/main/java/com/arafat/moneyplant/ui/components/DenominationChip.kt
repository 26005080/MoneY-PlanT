package com.arafat.moneyplant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.OutfitFontFamily
import com.example.R

data class DenominationPalette(
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val content: Color
)

fun denominationPalette(key: MoneyKey): DenominationPalette {
    return when (key.kind) {
        MoneyKind.NOTE -> when (key.denomination) {
            1000 -> DenominationPalette(Color(0xFF7B1FA2), Color(0xFF512DA8), Color(0xFFFFD54F), Color.White)
            500 -> DenominationPalette(Color(0xFF00796B), Color(0xFF004D40), Color(0xFFB2DFDB), Color.White)
            200 -> DenominationPalette(Color(0xFFC68400), Color(0xFF996200), Color(0xFFFFECB3), Color.White)
            100 -> DenominationPalette(Color(0xFF1565C0), Color(0xFF0D47A1), Color(0xFFBBDEFB), Color.White)
            50 -> DenominationPalette(Color(0xFFD84315), Color(0xFFBF360C), Color(0xFFFFCCBC), Color.White)
            20 -> DenominationPalette(Color(0xFF2E7D32), Color(0xFF1B5E20), Color(0xFFC8E6C9), Color.White)
            10 -> DenominationPalette(Color(0xFFC2185B), Color(0xFF880E4F), Color(0xFFF8BBD0), Color.White)
            5 -> DenominationPalette(Color(0xFF5E35B1), Color(0xFF4527A0), Color(0xFFD1C4E9), Color.White)
            2 -> DenominationPalette(Color(0xFFA1421E), Color(0xFF702A10), Color(0xFFFFCCBC), Color.White)
            else -> DenominationPalette(Color(0xFF6D4C41), Color(0xFF4E342E), Color(0xFFD7CCC8), Color.White) // ৳1 note
        }
        MoneyKind.COIN -> when (key.denomination) {
            5 -> DenominationPalette(Color(0xFF546E7A), Color(0xFF37474F), Color(0xFFCFD8DC), Color.White)
            2 -> DenominationPalette(Color(0xFF6E7F8D), Color(0xFF4B5B66), Color(0xFFE2E8F0), Color.White)
            else -> DenominationPalette(Color(0xFF9E7B2F), Color(0xFF6E5319), Color(0xFFFDE68A), Color.White) // ৳1 brass coin
        }
    }
}

@Composable
fun DenominationChip(
    key: MoneyKey,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = denominationPalette(key)
    val strings = LocalAppStrings.current
    val kindLabel = if (key.kind == MoneyKind.NOTE) {
        strings.getString(R.string.kind_note)
    } else {
        strings.getString(R.string.kind_coin)
    }

    if (key.kind == MoneyKind.NOTE) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            modifier = modifier
                .defaultMinSize(minWidth = if (compact) 72.dp else 88.dp)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.primary, palette.secondary)
                    )
                )
                .border(1.dp, palette.accent.copy(alpha = 0.65f), shape)
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 5.dp else 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = if (compact) 14.dp else 18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accent)
                )
                Text(
                    text = "৳${key.denomination}",
                    color = palette.content,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 13.sp else 15.sp,
                    maxLines = 1
                )
                if (!compact || key.denomination <= 5) {
                    Text(
                        text = kindLabel,
                        color = palette.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
    } else {
        val pillShape = RoundedCornerShape(50)
        Box(
            modifier = modifier
                .defaultMinSize(minWidth = if (compact) 72.dp else 88.dp)
                .clip(pillShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.primary, palette.secondary)
                    )
                )
                .border(1.5.dp, palette.accent, pillShape)
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 5.dp else 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 10.dp else 12.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.9f))
                )
                Text(
                    text = "৳${key.denomination}",
                    color = palette.content,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 13.sp else 15.sp,
                    maxLines = 1
                )
                Text(
                    text = kindLabel,
                    color = palette.accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}
