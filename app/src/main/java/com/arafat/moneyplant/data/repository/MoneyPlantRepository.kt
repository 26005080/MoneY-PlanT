package com.arafat.moneyplant.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.arafat.moneyplant.data.backup.BackupCodec
import com.arafat.moneyplant.data.local.SettingsDataStore
import com.arafat.moneyplant.data.local.SyncMetadata
import com.arafat.moneyplant.data.local.TransactionDao
import com.arafat.moneyplant.data.local.toEntity
import com.arafat.moneyplant.data.local.toItemEntities
import com.arafat.moneyplant.data.remote.FirebaseAvailability
import com.arafat.moneyplant.data.remote.FirestoreSyncDataSource
import com.arafat.moneyplant.domain.AccountingEngine
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.FirstSignInChoice
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.StockConflict
import com.arafat.moneyplant.domain.SyncMergeEngine
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.ValidationResult
import com.arafat.moneyplant.worker.ReminderScheduler
import com.arafat.moneyplant.worker.SyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

sealed interface SaveResult {
    data object Success : SaveResult
    data class Conflict(val conflict: StockConflict) : SaveResult
}

data class PendingMergePrompt(
    val uid: String,
    val localCount: Int,
    val cloudCount: Int,
    val remoteTransactions: List<CashTransaction>,
    val remoteSettings: AppSettings?
)

class MoneyPlantRepository(
    private val context: Context,
    private val transactionDao: TransactionDao,
    private val settingsDataStore: SettingsDataStore,
    private val remoteDataSource: FirestoreSyncDataSource
) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _pendingMergePrompt = MutableStateFlow<PendingMergePrompt?>(null)
    val pendingMergePrompt: StateFlow<PendingMergePrompt?> = _pendingMergePrompt.asStateFlow()

    val settingsFlow: Flow<AppSettings> = settingsDataStore.settingsFlow
    val syncMetadataFlow: Flow<SyncMetadata> = settingsDataStore.syncMetadataFlow

    init {
        registerConnectivitySyncCallback()
    }

    fun isFirebaseConfigured(): Boolean = FirebaseAvailability.isConfigured(context)

    private fun registerConnectivitySyncCallback() {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val uid = currentAuthUid()
                    if (uid != null && isFirebaseConfigured()) {
                        appScope.launch {
                            syncNow(uid)
                        }
                    }
                }
            })
        } catch (_: Exception) {
            // Safe fallback if network callback unavailable
        }
    }

    private fun currentAuthUid(): String? {
        return try {
            if (!isFirebaseConfigured()) null else Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTransactions(authUid: String?): Flow<List<CashTransaction>> {
        return if (authUid != null) {
            transactionDao.observeActiveForOwner(authUid).map { list ->
                list.map { it.toDomain() }
            }
        } else {
            settingsDataStore.syncMetadataFlow.flatMapLatest { meta ->
                transactionDao.observeActiveForOwner(meta.guestDisplayUid).map { list ->
                    list.map { it.toDomain() }
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePendingCount(authUid: String?): Flow<Int> {
        return if (authUid != null) {
            combine(
                transactionDao.observePendingCount(authUid),
                settingsDataStore.syncMetadataFlow
            ) { txPending, meta ->
                txPending + if (meta.pendingSettingsUpload) 1 else 0
            }
        } else {
            flowOf(0)
        }
    }

    suspend fun getTransactionById(id: String): CashTransaction? {
        return transactionDao.getById(id)?.toDomain()
    }

    suspend fun resolveEffectiveOwnerUid(authUid: String?): String? {
        if (authUid != null) return authUid
        return settingsDataStore.getSyncMetadata().guestDisplayUid
    }

    suspend fun saveTransaction(
        authUid: String?,
        candidate: CashTransaction
    ): SaveResult {
        val ownerUid = resolveEffectiveOwnerUid(authUid)
        val existing = transactionDao.getAllForOwner(ownerUid).map { it.toDomain() }
        val normalized = candidate.copy(
            ownerUid = ownerUid,
            syncState = SyncState.PENDING,
            items = candidate.items.filter { it.count > 0 }
        )

        when (val validation = AccountingEngine.validateSave(existing, normalized)) {
            is ValidationResult.Invalid -> return SaveResult.Conflict(validation.conflict)
            ValidationResult.Valid -> Unit
        }

        transactionDao.upsertTransactionWithItems(
            entity = normalized.toEntity(),
            items = normalized.toItemEntities()
        )
        refreshNeedsReviewWarning(ownerUid)

        if (authUid != null && isFirebaseConfigured()) {
            SyncWorker.enqueue(context)
            appScope.launch { syncNow(authUid) }
        }
        return SaveResult.Success
    }

    suspend fun deleteTransaction(
        authUid: String?,
        transactionId: String
    ): SaveResult {
        val ownerUid = resolveEffectiveOwnerUid(authUid)
        val all = transactionDao.getAllForOwner(ownerUid).map { it.toDomain() }
        val target = all.firstOrNull { it.id == transactionId } ?: return SaveResult.Success

        when (val validation = AccountingEngine.validateDelete(all, transactionId)) {
            is ValidationResult.Invalid -> return SaveResult.Conflict(validation.conflict)
            ValidationResult.Valid -> Unit
        }

        val now = System.currentTimeMillis()
        if (target.ownerUid == null) {
            // Purely local unsynced guest transaction can be removed directly
            transactionDao.hardDeleteById(transactionId)
        } else {
            // Tombstone for synced/account transactions so deletions propagate without resurrection
            val tombstoned = target.copy(
                deletedAt = now,
                updatedAt = now,
                syncState = SyncState.PENDING
            )
            transactionDao.upsertTransactionWithItems(
                entity = tombstoned.toEntity(),
                items = emptyList()
            )
        }
        refreshNeedsReviewWarning(ownerUid)

        if (authUid != null && isFirebaseConfigured()) {
            SyncWorker.enqueue(context)
            appScope.launch { syncNow(authUid) }
        }
        return SaveResult.Success
    }

    suspend fun updateSettings(
        authUid: String?,
        transform: (AppSettings) -> AppSettings
    ) {
        settingsDataStore.updateSettings(markPendingSync = authUid != null, transform = transform)
        val updated = settingsDataStore.getSettings()
        ReminderScheduler.scheduleOrCancel(context, updated)

        if (authUid != null && isFirebaseConfigured()) {
            SyncWorker.enqueue(context)
            appScope.launch { syncNow(authUid) }
        }
    }

    suspend fun onUserSignedIn(uid: String) {
        if (!isFirebaseConfigured()) return
        syncMutex.withLock {
            _isSyncing.value = true
            try {
                // Clear guest view of any previously signed-out account so accounts never mix
                settingsDataStore.setSyncMetadata { it.copy(guestDisplayUid = null, lastSyncError = null) }

                val guestActive = transactionDao.getAllForOwner(null)
                    .map { it.toDomain() }
                    .filter { it.deletedAt == null }

                val remoteTxResult = remoteDataSource.fetchTransactions(uid)
                val remoteSettingsResult = remoteDataSource.fetchProfileSettings(uid)

                if (remoteTxResult.isFailure) {
                    val msg = remoteTxResult.exceptionOrNull()?.localizedMessage ?: "Sync failed"
                    settingsDataStore.setSyncMetadata { it.copy(lastSyncError = msg) }
                    return
                }

                val remoteTx = remoteTxResult.getOrNull().orEmpty()
                val remoteSettings = remoteSettingsResult.getOrNull()
                val hasActiveCloud = remoteTx.any { it.deletedAt == null }

                if (guestActive.isNotEmpty() && hasActiveCloud) {
                    _pendingMergePrompt.value = PendingMergePrompt(
                        uid = uid,
                        localCount = guestActive.size,
                        cloudCount = remoteTx.count { it.deletedAt == null },
                        remoteTransactions = remoteTx,
                        remoteSettings = remoteSettings
                    )
                } else if (guestActive.isNotEmpty() && !hasActiveCloud) {
                    executeMergeLocked(
                        uid = uid,
                        choice = FirstSignInChoice.MERGE_BY_UUID,
                        remoteTransactions = remoteTx,
                        remoteSettings = remoteSettings
                    )
                } else {
                    // Local guest empty (or only account's existing rows): merge/download cloud
                    executeMergeLocked(
                        uid = uid,
                        choice = FirstSignInChoice.MERGE_BY_UUID,
                        remoteTransactions = remoteTx,
                        remoteSettings = remoteSettings
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                settingsDataStore.setSyncMetadata {
                    it.copy(lastSyncError = e.localizedMessage ?: "Sync failed")
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    suspend fun resolveFirstSignInMerge(choice: FirstSignInChoice) {
        val prompt = _pendingMergePrompt.value ?: return
        syncMutex.withLock {
            _isSyncing.value = true
            try {
                executeMergeLocked(
                    uid = prompt.uid,
                    choice = choice,
                    remoteTransactions = prompt.remoteTransactions,
                    remoteSettings = prompt.remoteSettings
                )
                _pendingMergePrompt.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                settingsDataStore.setSyncMetadata {
                    it.copy(lastSyncError = e.localizedMessage ?: "Merge failed")
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun dismissPendingMergePrompt() {
        _pendingMergePrompt.value = null
    }

    suspend fun syncNow(uid: String): Result<Unit> {
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("Firebase not configured"))
        }
        return syncMutex.withLock {
            _isSyncing.value = true
            try {
                val remoteTxResult = remoteDataSource.fetchTransactions(uid)
                if (remoteTxResult.isFailure) {
                    val err = remoteTxResult.exceptionOrNull() ?: IllegalStateException("Sync failed")
                    settingsDataStore.setSyncMetadata { it.copy(lastSyncError = err.localizedMessage ?: "Sync failed") }
                    return@withLock Result.failure(err)
                }
                val remoteSettingsResult = remoteDataSource.fetchProfileSettings(uid)
                executeMergeLocked(
                    uid = uid,
                    choice = FirstSignInChoice.MERGE_BY_UUID,
                    remoteTransactions = remoteTxResult.getOrNull().orEmpty(),
                    remoteSettings = remoteSettingsResult.getOrNull()
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                settingsDataStore.setSyncMetadata { it.copy(lastSyncError = e.localizedMessage ?: "Sync failed") }
                Result.failure(e)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun executeMergeLocked(
        uid: String,
        choice: FirstSignInChoice,
        remoteTransactions: List<CashTransaction>,
        remoteSettings: AppSettings?
    ) {
        val accountLocal = transactionDao.getAllForOwner(uid).map { it.toDomain() }
        val guestLocal = transactionDao.getAllForOwner(null).map { it.toDomain() }

        val combinedEligibleLocal = when (choice) {
            FirstSignInChoice.KEEP_CLOUD_ONLY -> accountLocal
            else -> accountLocal + guestLocal
        }

        val mergeResult = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = combinedEligibleLocal,
            remoteTransactions = remoteTransactions,
            targetOwnerUid = uid,
            choice = choice
        )

        val remoteIds = remoteTransactions.map { it.id }.toSet()

        // Upload items that won locally or haven't been uploaded yet
        var firstError: String? = null
        val uploadedIds = mutableSetOf<String>()

        for (tx in mergeResult.toUpload) {
            val uploadRes = remoteDataSource.upsertTransaction(
                uid = uid,
                tx = tx,
                existsInCloud = tx.id in remoteIds
            )
            if (uploadRes.isSuccess) {
                uploadedIds.add(tx.id)
            } else {
                firstError = uploadRes.exceptionOrNull()?.localizedMessage ?: "Upload failed"
            }
        }

        // If KEEP_LOCAL_ONLY, delete remote transactions not in local
        if (choice == FirstSignInChoice.KEEP_LOCAL_ONLY) {
            val localIds = mergeResult.mergedTransactions.map { it.id }.toSet()
            for (remoteTx in remoteTransactions) {
                if (remoteTx.id !in localIds) {
                    val tomb = remoteTx.copy(
                        deletedAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                    remoteDataSource.upsertTransaction(uid, tomb, existsInCloud = true)
                }
            }
        }

        val finalMerged = mergeResult.mergedTransactions.map { tx ->
            if (tx.id in uploadedIds) {
                tx.copy(syncState = SyncState.SYNCED)
            } else if (tx.syncState == SyncState.PENDING && firstError != null) {
                tx.copy(syncState = SyncState.ERROR)
            } else {
                tx
            }
        }

        // Persist merged state for uid, and clear pure-guest rows that were merged/discarded
        transactionDao.deleteAllGuest()
        transactionDao.replaceAllForOwner(
            ownerUid = uid,
            entries = finalMerged.map { it.toEntity() to it.toItemEntities() }
        )

        // Sync settings (last-write-wins by settingsUpdatedAt)
        val localSettings = settingsDataStore.getSettings()
        if (remoteSettings != null && remoteSettings.settingsUpdatedAt > localSettings.settingsUpdatedAt && choice != FirstSignInChoice.KEEP_LOCAL_ONLY) {
            settingsDataStore.applyRemoteSettings(remoteSettings)
            ReminderScheduler.scheduleOrCancel(context, settingsDataStore.getSettings())
        } else {
            val res = remoteDataSource.upsertProfileSettings(
                uid = uid,
                settings = localSettings,
                existsInCloud = remoteSettings != null
            )
            if (res.isSuccess) {
                settingsDataStore.setSyncMetadata { it.copy(pendingSettingsUpload = false) }
            }
        }

        val warningText = buildConflictWarning(mergeResult.conflicts)
        settingsDataStore.setSyncMetadata {
            it.copy(
                lastSyncedAt = if (firstError == null) System.currentTimeMillis() else it.lastSyncedAt,
                lastSyncError = firstError,
                needsReviewWarning = warningText
            )
        }
    }

    private suspend fun refreshNeedsReviewWarning(ownerUid: String?) {
        val list = transactionDao.getAllForOwner(ownerUid).map { it.toDomain() }
        val conflicts = AccountingEngine.findAllStockConflicts(list)
        settingsDataStore.setSyncMetadata {
            it.copy(needsReviewWarning = buildConflictWarning(conflicts))
        }
    }

    private fun buildConflictWarning(conflicts: List<StockConflict>): String? {
        val first = conflicts.firstOrNull() ?: return null
        val kindLabel = if (first.key.kind == MoneyKind.NOTE) "Note" else "Coin"
        return "${MoneyFormatter.formatDate(first.date)}|৳${first.key.denomination} $kindLabel"
    }

    suspend fun handleSignOut(uid: String?, keepLocalCopy: Boolean) {
        _pendingMergePrompt.value = null
        if (uid != null) {
            if (keepLocalCopy) {
                settingsDataStore.setSyncMetadata {
                    it.copy(guestDisplayUid = uid, lastSyncError = null)
                }
            } else {
                transactionDao.deleteAllForOwner(uid)
                settingsDataStore.setSyncMetadata {
                    it.copy(guestDisplayUid = null, lastSyncedAt = null, lastSyncError = null, needsReviewWarning = null)
                }
            }
        }
    }

    suspend fun deleteCloudData(uid: String): Result<Unit> {
        val result = remoteDataSource.deleteAllCloudData(uid)
        if (result.isSuccess) {
            settingsDataStore.setSyncMetadata {
                it.copy(lastSyncedAt = null, pendingSettingsUpload = false, lastSyncError = null)
            }
        }
        return result
    }

    suspend fun exportBackupJson(authUid: String?): String {
        val ownerUid = resolveEffectiveOwnerUid(authUid)
        val transactions = transactionDao.getAllForOwner(ownerUid).map { it.toDomain() }
        val settings = settingsDataStore.getSettings()
        return BackupCodec.exportToJson(transactions, settings)
    }

    suspend fun previewRestoreCount(json: String, authUid: String?): Result<Int> {
        val existingSettings = settingsDataStore.getSettings()
        val parsed = BackupCodec.parseAndValidate(
            json = json,
            targetOwnerUid = resolveEffectiveOwnerUid(authUid),
            existingPinHash = existingSettings.pinHash
        )
        return parsed.map { restored ->
            if (AccountingEngine.validateHistory(restored.transactions) is ValidationResult.Invalid) {
                throw IllegalArgumentException("Backup contains invalid negative stock history")
            }
            restored.transactions.size
        }
    }

    suspend fun restoreBackupJson(json: String, authUid: String?): Result<Unit> {
        val ownerUid = resolveEffectiveOwnerUid(authUid)
        val existingSettings = settingsDataStore.getSettings()
        val parsed = BackupCodec.parseAndValidate(
            json = json,
            targetOwnerUid = ownerUid,
            existingPinHash = existingSettings.pinHash
        )
        val restored = parsed.getOrElse { return Result.failure(it) }

        if (AccountingEngine.validateHistory(restored.transactions) is ValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException("Backup contains invalid negative stock history"))
        }

        transactionDao.replaceAllForOwner(
            ownerUid = ownerUid,
            entries = restored.transactions.map { it.toEntity() to it.toItemEntities() }
        )
        settingsDataStore.updateSettings(markPendingSync = authUid != null) {
            restored.settings.copy(pinHash = existingSettings.pinHash)
        }
        ReminderScheduler.scheduleOrCancel(context, restored.settings)
        refreshNeedsReviewWarning(ownerUid)

        if (authUid != null && isFirebaseConfigured()) {
            SyncWorker.enqueue(context)
            appScope.launch { syncNow(authUid) }
        }
        return Result.success(Unit)
    }
}
