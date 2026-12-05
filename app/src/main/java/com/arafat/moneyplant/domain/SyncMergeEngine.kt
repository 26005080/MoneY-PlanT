package com.arafat.moneyplant.domain

enum class FirstSignInChoice {
    MERGE_BY_UUID,
    KEEP_CLOUD_ONLY,
    KEEP_LOCAL_ONLY
}

data class SyncMergeResult(
    val mergedTransactions: List<CashTransaction>,
    val toUpload: List<CashTransaction>,
    val conflicts: List<StockConflict>
)

object SyncMergeEngine {

    /**
     * Resolves a single transaction between local and remote copies using:
     * - Last-write-wins by effective timestamp = max(updatedAt, deletedAt ?: 0L)
     * - A newer tombstone (deletedAt) wins over an older edit; ties with a tombstone preserve deletion (no resurrection)
     */
    fun resolveTransaction(
        local: CashTransaction?,
        remote: CashTransaction?,
        targetOwnerUid: String
    ): Pair<CashTransaction, Boolean> {
        if (local == null && remote != null) {
            return remote.copy(ownerUid = targetOwnerUid, syncState = SyncState.SYNCED) to false
        }
        if (local != null && remote == null) {
            return local.copy(ownerUid = targetOwnerUid, syncState = SyncState.PENDING) to true
        }
        requireNotNull(local)
        requireNotNull(remote)

        val localTs = maxOf(local.updatedAt, local.deletedAt ?: 0L)
        val remoteTs = maxOf(remote.updatedAt, remote.deletedAt ?: 0L)

        return when {
            remoteTs > localTs -> {
                remote.copy(ownerUid = targetOwnerUid, syncState = SyncState.SYNCED) to false
            }
            localTs > remoteTs -> {
                local.copy(ownerUid = targetOwnerUid, syncState = SyncState.PENDING) to true
            }
            else -> {
                // Equal timestamp: tombstone always wins to guarantee no resurrection
                val localDeleted = local.deletedAt != null
                val remoteDeleted = remote.deletedAt != null
                when {
                    remoteDeleted && !localDeleted -> {
                        remote.copy(ownerUid = targetOwnerUid, syncState = SyncState.SYNCED) to false
                    }
                    localDeleted && !remoteDeleted -> {
                        local.copy(ownerUid = targetOwnerUid, syncState = SyncState.PENDING) to true
                    }
                    else -> {
                        remote.copy(ownerUid = targetOwnerUid, syncState = SyncState.SYNCED) to false
                    }
                }
            }
        }
    }

    /**
     * Merges local and cloud transactions for a single account [targetOwnerUid] without mixing other accounts.
     */
    fun mergeAccountTransactions(
        localTransactions: List<CashTransaction>,
        remoteTransactions: List<CashTransaction>,
        targetOwnerUid: String,
        choice: FirstSignInChoice = FirstSignInChoice.MERGE_BY_UUID
    ): SyncMergeResult {
        val eligibleLocal = localTransactions.filter {
            it.ownerUid == null || it.ownerUid == targetOwnerUid
        }

        return when (choice) {
            FirstSignInChoice.KEEP_CLOUD_ONLY -> {
                val merged = remoteTransactions.map {
                    it.copy(ownerUid = targetOwnerUid, syncState = SyncState.SYNCED)
                }
                val conflicts = AccountingEngine.findAllStockConflicts(merged)
                SyncMergeResult(
                    mergedTransactions = merged,
                    toUpload = emptyList(),
                    conflicts = conflicts
                )
            }
            FirstSignInChoice.KEEP_LOCAL_ONLY -> {
                val merged = eligibleLocal.map {
                    it.copy(ownerUid = targetOwnerUid, syncState = SyncState.PENDING)
                }
                val conflicts = AccountingEngine.findAllStockConflicts(merged)
                SyncMergeResult(
                    mergedTransactions = merged,
                    toUpload = merged,
                    conflicts = conflicts
                )
            }
            FirstSignInChoice.MERGE_BY_UUID -> {
                val localById = eligibleLocal.associateBy { it.id }
                val remoteById = remoteTransactions.associateBy { it.id }
                val allIds = (localById.keys + remoteById.keys).toSet()

                val merged = mutableListOf<CashTransaction>()
                val toUpload = mutableListOf<CashTransaction>()

                for (id in allIds) {
                    val (winner, needsUpload) = resolveTransaction(
                        local = localById[id],
                        remote = remoteById[id],
                        targetOwnerUid = targetOwnerUid
                    )
                    merged.add(winner)
                    if (needsUpload) {
                        toUpload.add(winner)
                    }
                }

                val conflicts = AccountingEngine.findAllStockConflicts(merged)
                SyncMergeResult(
                    mergedTransactions = merged,
                    toUpload = toUpload,
                    conflicts = conflicts
                )
            }
        }
    }
}
