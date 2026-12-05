package com.arafat.moneyplant.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.arafat.moneyplant.data.local.SyncMetadata
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.ThemeMode
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.LocalSemanticColors
import com.arafat.moneyplant.ui.theme.OutfitFontFamily
import com.example.R
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(
    settings: AppSettings,
    syncMetadata: SyncMetadata,
    pendingCount: Int,
    isSyncing: Boolean,
    signedInEmail: String?,
    signedInName: String?,
    signedInPhotoUrl: String?,
    isFirebaseConfigured: Boolean,
    isSigningIn: Boolean,
    onGoogleSignInClick: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOutConfirmed: (keepLocalCopy: Boolean) -> Unit,
    onDeleteCloudData: suspend () -> Result<Unit>,
    onLanguageChange: (String) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOneTakaNoteToggle: (Boolean) -> Unit,
    onCoinsToggle: (Boolean) -> Unit,
    onGoalChange: (Long) -> Unit,
    onReminderChange: (ReminderFrequency, Int, Int) -> Unit,
    onSetupOrChangePin: (String) -> Unit,
    onDisableAppLock: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onPreviewRestoreCount: suspend (String) -> Result<Int>,
    onRestoreBackupJson: suspend (String) -> Result<Unit>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showGoalDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteCloudDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }

    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreCount by remember { mutableStateOf(0) }

    var pendingReminderFreq by remember { mutableStateOf<ReminderFrequency?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val freq = pendingReminderFreq ?: ReminderFrequency.DAILY
        pendingReminderFreq = null
        if (granted) {
            onReminderChange(freq, settings.reminderHour, settings.reminderMinute)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = onExportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(context, strings.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.localizedMessage ?: "Export failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalArgumentException("Cannot read file")
                    val countRes = onPreviewRestoreCount(json)
                    if (countRes.isSuccess) {
                        pendingRestoreJson = json
                        pendingRestoreCount = countRes.getOrDefault(0)
                    } else {
                        Toast.makeText(context, strings.getString(R.string.backup_invalid_file), Toast.LENGTH_LONG).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, strings.getString(R.string.backup_invalid_file), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = strings.getString(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // 1. Account & Sync Section
            item {
                SectionHeader(strings.getString(R.string.settings_section_account))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (signedInEmail == null) {
                            Text(
                                text = strings.getString(R.string.sync_status_guest),
                                style = MaterialTheme.typography.titleMedium,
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
                            if (isFirebaseConfigured) {
                                Button(
                                    onClick = onGoogleSignInClick,
                                    enabled = !isSigningIn,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_google_signin_button")
                                ) {
                                    if (isSigningIn) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(strings.getString(R.string.action_sign_in_google))
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (signedInPhotoUrl != null) {
                                    AsyncImage(
                                        model = signedInPhotoUrl,
                                        contentDescription = signedInName ?: signedInEmail,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(48.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = signedInName ?: strings.getString(R.string.sync_status_signed_in),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = signedInEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val lastSyncText = syncMetadata.lastSyncedAt?.let {
                                MoneyFormatter.formatTimestamp(it)
                            } ?: strings.getString(R.string.sync_never)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.getString(R.string.sync_last_synced, lastSyncText),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = strings.getString(R.string.sync_pending_count, pendingCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (pendingCount > 0) MaterialTheme.colorScheme.tertiary else semantic.deposit
                                )
                            }

                            if (syncMetadata.lastSyncError != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = syncMetadata.lastSyncError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onSyncNow) {
                                            Text(strings.getString(R.string.action_retry))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !isSyncing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_sync_now_button")
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.getString(R.string.sync_in_progress))
                                    } else {
                                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.getString(R.string.sync_now))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showSignOutDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(strings.getString(R.string.sync_sign_out))
                                }
                            }

                            TextButton(
                                onClick = { showDeleteCloudDialog = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.getString(R.string.sync_delete_cloud))
                            }
                        }
                    }
                }
            }

            // 2. Appearance & Language
            item {
                SectionHeader(strings.getString(R.string.settings_section_general))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.getString(R.string.settings_language),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = settings.language == "bn",
                                onClick = { onLanguageChange("bn") },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("lang_bn")
                            ) {
                                Text(strings.getString(R.string.language_bengali))
                            }
                            SegmentedButton(
                                selected = settings.language == "en",
                                onClick = { onLanguageChange("en") },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("lang_en")
                            ) {
                                Text(strings.getString(R.string.language_english))
                            }
                        }

                        HorizontalDivider()

                        Text(
                            text = strings.getString(R.string.settings_theme),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val themes = listOf(
                            ThemeMode.SYSTEM to strings.getString(R.string.theme_system),
                            ThemeMode.LIGHT to strings.getString(R.string.theme_light),
                            ThemeMode.DARK to strings.getString(R.string.theme_dark)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            themes.forEachIndexed { idx, (mode, label) ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, themes.size)
                                ) {
                                    Text(label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Denominations
            item {
                SectionHeader(strings.getString(R.string.settings_section_denominations))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwitchRow(
                            title = strings.getString(R.string.settings_one_taka_note),
                            subtitle = strings.getString(R.string.settings_one_taka_note_desc),
                            checked = settings.oneTakaNoteEnabled,
                            onCheckedChange = onOneTakaNoteToggle,
                            testTag = "switch_one_taka_note"
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SwitchRow(
                            title = strings.getString(R.string.settings_coins_enabled),
                            subtitle = strings.getString(R.string.settings_coins_enabled_desc),
                            checked = settings.coinsEnabled,
                            onCheckedChange = onCoinsToggle,
                            testTag = "switch_coins_enabled"
                        )
                    }
                }
            }

            // 4. Goal & Reminders
            item {
                SectionHeader(strings.getString(R.string.settings_section_goal_reminder))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showGoalDialog = true }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(strings.getString(R.string.settings_savings_goal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (settings.savingsGoalAmount > 0L) {
                                            MoneyFormatter.formatTaka(settings.savingsGoalAmount)
                                        } else {
                                            strings.getString(R.string.settings_savings_goal_unset)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { showGoalDialog = true }) {
                                Text(strings.getString(R.string.action_edit))
                            }
                        }

                        HorizontalDivider()

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = strings.getString(R.string.settings_reminder_frequency),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val freqs = listOf(
                            ReminderFrequency.OFF to strings.getString(R.string.reminder_off),
                            ReminderFrequency.DAILY to strings.getString(R.string.reminder_daily),
                            ReminderFrequency.WEEKLY to strings.getString(R.string.reminder_weekly)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            freqs.forEachIndexed { idx, (freq, label) ->
                                SegmentedButton(
                                    selected = settings.reminderFrequency == freq,
                                    onClick = {
                                        if (freq != ReminderFrequency.OFF &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            pendingReminderFreq = freq
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            onReminderChange(freq, settings.reminderHour, settings.reminderMinute)
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(idx, freqs.size)
                                ) {
                                    Text(label, maxLines = 1)
                                }
                            }
                        }

                        if (settings.reminderFrequency != ReminderFrequency.OFF) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        TimePickerDialog(
                                            context,
                                            { _, hour, minute ->
                                                onReminderChange(settings.reminderFrequency, hour, minute)
                                            },
                                            settings.reminderHour,
                                            settings.reminderMinute,
                                            false
                                        ).show()
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.getString(R.string.settings_reminder_time), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "%02d:%02d".format(settings.reminderHour, settings.reminderMinute),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 5. Security (App Lock)
            item {
                SectionHeader(strings.getString(R.string.settings_section_security))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwitchRow(
                            title = strings.getString(R.string.settings_app_lock),
                            subtitle = strings.getString(R.string.settings_app_lock_desc),
                            checked = settings.appLockEnabled && !settings.pinHash.isNullOrBlank(),
                            onCheckedChange = { enable ->
                                if (enable) {
                                    showPinSetupDialog = true
                                } else {
                                    onDisableAppLock()
                                }
                            },
                            testTag = "switch_app_lock"
                        )
                        if (settings.appLockEnabled && !settings.pinHash.isNullOrBlank()) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showPinSetupDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = strings.getString(R.string.settings_change_pin),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 6. Backup & Restore
            item {
                SectionHeader(strings.getString(R.string.settings_section_backup))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                exportBackupLauncher.launch("moneyplant_backup_${LocalDate.now()}.json")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_export_backup")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.getString(R.string.settings_export_json))
                        }

                        OutlinedButton(
                            onClick = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_import_backup")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.getString(R.string.settings_import_json))
                        }
                    }
                }
            }

            // 7. About
            item {
                SectionHeader(strings.getString(R.string.settings_section_about))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${strings.getString(R.string.app_name)} • ${strings.getString(R.string.about_version_format, "1.0")}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.getString(R.string.about_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showGoalDialog) {
        GoalEditorDialog(
            initialGoal = settings.savingsGoalAmount,
            onDismiss = { showGoalDialog = false },
            onSave = {
                onGoalChange(it)
                showGoalDialog = false
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(strings.getString(R.string.sync_signout_title)) },
            text = { Text(strings.getString(R.string.sync_signout_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOutConfirmed(true)
                    }
                ) {
                    Text(strings.getString(R.string.sync_signout_keep))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showSignOutDialog = false
                            onSignOutConfirmed(false)
                        }
                    ) {
                        Text(
                            text = strings.getString(R.string.sync_signout_clear),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    TextButton(onClick = { showSignOutDialog = false }) {
                        Text(strings.getString(R.string.action_cancel))
                    }
                }
            }
        )
    }

    if (showDeleteCloudDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudDialog = false },
            title = { Text(strings.getString(R.string.sync_delete_cloud_title)) },
            text = { Text(strings.getString(R.string.sync_delete_cloud_message)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteCloudDialog = false
                        scope.launch {
                            val res = onDeleteCloudData()
                            val msg = if (res.isSuccess) {
                                strings.getString(R.string.sync_delete_cloud_success)
                            } else {
                                res.exceptionOrNull()?.localizedMessage ?: "Delete failed"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text(strings.getString(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCloudDialog = false }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        )
    }

    if (pendingRestoreJson != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = { Text(strings.getString(R.string.backup_restore_confirm_title)) },
            text = {
                Text(strings.getString(R.string.backup_restore_confirm_message, pendingRestoreCount))
            },
            confirmButton = {
                Button(
                    onClick = {
                        val json = pendingRestoreJson ?: return@Button
                        pendingRestoreJson = null
                        scope.launch {
                            val res = onRestoreBackupJson(json)
                            val msg = if (res.isSuccess) {
                                strings.getString(R.string.backup_restore_success)
                            } else {
                                strings.getString(R.string.backup_invalid_file)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text(strings.getString(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreJson = null }) {
                    Text(strings.getString(R.string.action_cancel))
                }
            }
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = { showPinSetupDialog = false },
            onPinConfirmed = { pin ->
                showPinSetupDialog = false
                onSetupOrChangePin(pin)
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
