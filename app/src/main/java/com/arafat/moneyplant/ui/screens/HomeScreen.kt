package com.arafat.moneyplant.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.arafat.moneyplant.data.local.SyncMetadata
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.PlantStage
import com.arafat.moneyplant.domain.StockRow
import com.arafat.moneyplant.ui.DashboardUiState
import com.arafat.moneyplant.ui.components.DenominationChip
import com.arafat.moneyplant.ui.components.MoneyPlantIllustration
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.LocalSemanticColors
import com.arafat.moneyplant.ui.theme.OutfitFontFamily
import com.example.R

@Composable
fun HomeScreen(
    dashboard: DashboardUiState,
    syncMetadata: SyncMetadata,
    pendingCount: Int,
    isSyncing: Boolean,
    signedInEmail: String?,
    signedInName: String?,
    signedInPhotoUrl: String?,
    isFirebaseConfigured: Boolean,
    isSigningIn: Boolean,
    onDepositClick: () -> Unit,
    onWithdrawClick: () -> Unit,
    onSetGoal: (Long) -> Unit,
    onGoogleSignInClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val semantic = LocalSemanticColors.current
    var showGoalDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Spa,
                                contentDescription = strings.getString(R.string.app_name),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = strings.getString(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Account / Sync status pill
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.testTag("home_account_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (signedInPhotoUrl != null) {
                                AsyncImage(
                                    model = signedInPhotoUrl,
                                    contentDescription = signedInName ?: signedInEmail,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (signedInEmail != null) {
                                Icon(
                                    imageVector = if (pendingCount > 0) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (pendingCount > 0) MaterialTheme.colorScheme.tertiary else semantic.deposit
                                )
                            }
                            Text(
                                text = signedInName?.substringBefore(" ")
                                    ?: signedInEmail?.substringBefore("@")
                                    ?: strings.getString(R.string.sync_status_guest),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Needs review warning after multi-device sync conflict
            if (syncMetadata.needsReviewWarning != null) {
                val parts = syncMetadata.needsReviewWarning.split("|")
                val datePart = parts.getOrNull(0) ?: ""
                val denomPart = parts.getOrNull(1) ?: ""
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenHistory)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.getString(R.string.home_needs_review_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.getString(R.string.home_needs_review_body, datePart, denomPart),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = strings.getString(R.string.nav_history),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Hero Savings + Money Plant Card
            item {
                val gradient = Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                    )
                )
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gradient)
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = strings.getString(R.string.home_total_savings),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = MoneyFormatter.formatTaka(dashboard.totalSavings),
                                        style = MaterialTheme.typography.displayLarge,
                                        fontFamily = OutfitFontFamily,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("home_total_savings")
                                    )
                                    Text(
                                        text = strings.getString(R.string.home_total_pieces_format, dashboard.totalPieces),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val stageLabel = when (dashboard.plantStage) {
                                        PlantStage.SEED -> strings.getString(R.string.home_plant_stage_seed)
                                        PlantStage.SPROUT -> strings.getString(R.string.home_plant_stage_sprout)
                                        PlantStage.SMALL_PLANT -> strings.getString(R.string.home_plant_stage_small)
                                        PlantStage.TREE -> strings.getString(R.string.home_plant_stage_tree)
                                        PlantStage.FRUIT_TREE -> strings.getString(R.string.home_plant_stage_fruit)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    ) {
                                        Text(
                                            text = stageLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                MoneyPlantIllustration(
                                    stage = dashboard.plantStage,
                                    modifier = Modifier.size(118.dp)
                                )
                            }

                            // Goal progress section
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (dashboard.goalAmount > 0L) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Flag,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "${strings.getString(R.string.home_goal_title)}: ${MoneyFormatter.formatTaka(dashboard.goalAmount)}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "${dashboard.goalPercentage}%",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontFamily = OutfitFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                IconButton(
                                                    onClick = { showGoalDialog = true },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Edit,
                                                        contentDescription = strings.getString(R.string.home_goal_set_action),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { (dashboard.goalPercentage / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(50)),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${strings.getString(R.string.home_goal_current)}: ${MoneyFormatter.formatTaka(dashboard.totalSavings)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = if (dashboard.remainingToGoal == 0L) {
                                                    strings.getString(R.string.home_goal_achieved)
                                                } else {
                                                    "${strings.getString(R.string.home_goal_remaining)}: ${MoneyFormatter.formatTaka(dashboard.remainingToGoal)}"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (dashboard.remainingToGoal == 0L) semantic.deposit else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showGoalDialog = true }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Flag,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = strings.getString(R.string.home_goal_set_action),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Prominent 1-Tap Deposit & Withdraw Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onDepositClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.deposit,
                            contentColor = Color.White
                        ),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_deposit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.getString(R.string.action_deposit),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onWithdrawClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.withdrawal,
                            contentColor = Color.White
                        ),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_withdraw_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.getString(R.string.action_withdraw),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Prominent Google Sign-In Banner when in Guest Mode
            if (signedInEmail == null) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.getString(R.string.home_guest_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isFirebaseConfigured) {
                                        strings.getString(R.string.home_guest_banner_subtitle)
                                    } else {
                                        strings.getString(R.string.sync_firebase_not_configured)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isFirebaseConfigured) {
                                FilledTonalButton(
                                    onClick = onGoogleSignInClick,
                                    enabled = !isSigningIn,
                                    modifier = Modifier.testTag("home_google_signin_button")
                                ) {
                                    if (isSigningIn) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(strings.getString(R.string.action_sign_in_google))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Friendly Empty State
            if (!dashboard.hasAnyTransactions) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.getString(R.string.home_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = strings.getString(R.string.home_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Today & This Month Summary Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.getString(R.string.home_today_summary),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+${MoneyFormatter.formatTaka(dashboard.todayTotals.depositAmount)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = semantic.deposit
                            )
                            Text(
                                text = "-${MoneyFormatter.formatTaka(dashboard.todayTotals.withdrawalAmount)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = semantic.withdrawal
                            )
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.getString(R.string.home_month_summary),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${strings.getString(R.string.action_deposit)}: ${MoneyFormatter.formatTaka(dashboard.monthTotals.depositAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.deposit,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.getString(R.string.action_withdraw)}: ${MoneyFormatter.formatTaka(dashboard.monthTotals.withdrawalAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.withdrawal,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.getString(R.string.home_net_change)}: ${MoneyFormatter.formatSignedTaka(dashboard.monthTotals.netChange)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (dashboard.monthTotals.netChange >= 0L) semantic.deposit else semantic.withdrawal
                            )
                        }
                    }
                }
            }

            // Current Stock Table Header
            item {
                Text(
                    text = strings.getString(R.string.home_current_stock),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Current Stock Table Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Header row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.getString(R.string.col_note_coin),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1.3f)
                            )
                            Text(
                                text = strings.getString(R.string.col_count),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.7f)
                            )
                            Text(
                                text = strings.getString(R.string.col_amount),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        dashboard.stockSummary.rows.forEachIndexed { index, row ->
                            StockTableRow(row = row)
                            if (index < dashboard.stockSummary.rows.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.getString(R.string.label_total),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1.3f)
                            )
                            Text(
                                text = dashboard.stockSummary.totalCount.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.7f)
                            )
                            Text(
                                text = MoneyFormatter.formatTaka(dashboard.stockSummary.totalAmount),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showGoalDialog) {
        GoalEditorDialog(
            initialGoal = dashboard.goalAmount,
            onDismiss = { showGoalDialog = false },
            onSave = { newGoal ->
                onSetGoal(newGoal)
                showGoalDialog = false
            }
        )
    }
}

@Composable
private fun StockTableRow(row: StockRow) {
    val isZero = row.count == 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1.3f)) {
            DenominationChip(key = row.key, compact = true)
        }
        Text(
            text = row.count.toString(),
            style = MaterialTheme.typography.titleSmall,
            fontFamily = OutfitFontFamily,
            fontWeight = if (isZero) FontWeight.Normal else FontWeight.SemiBold,
            color = if (isZero) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.7f)
        )
        Text(
            text = MoneyFormatter.formatTaka(row.amount),
            style = MaterialTheme.typography.titleSmall,
            fontFamily = OutfitFontFamily,
            fontWeight = if (isZero) FontWeight.Normal else FontWeight.SemiBold,
            color = if (isZero) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun GoalEditorDialog(
    initialGoal: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val strings = LocalAppStrings.current
    var text by remember { mutableStateOf(if (initialGoal > 0L) initialGoal.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.getString(R.string.home_goal_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() }.take(11)
                    text = filtered
                },
                label = { Text(strings.getString(R.string.settings_savings_goal)) },
                placeholder = { Text("100000") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = text.toLongOrNull() ?: 0L
                    onSave(amount.coerceAtLeast(0L))
                }
            ) {
                Text(strings.getString(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (initialGoal > 0L) {
                    TextButton(onClick = { onSave(0L) }) {
                        Text(strings.getString(R.string.action_clear))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        }
    )
}
