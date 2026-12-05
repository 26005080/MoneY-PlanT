package com.arafat.moneyplant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.arafat.moneyplant.domain.SyncState
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE deletedAt IS NULL
          AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
        ORDER BY date DESC, createdAt DESC
        """
    )
    fun observeActiveForOwner(ownerUid: String?): Flow<List<TransactionWithItems>>

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE (:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid
        ORDER BY date ASC, createdAt ASC
        """
    )
    suspend fun getAllForOwner(ownerUid: String?): List<TransactionWithItems>

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE ownerUid = :ownerUid AND syncState != :syncedState
        ORDER BY updatedAt ASC
        """
    )
    suspend fun getUnsyncedForOwner(
        ownerUid: String,
        syncedState: SyncState = SyncState.SYNCED
    ): List<TransactionWithItems>

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE ownerUid = :ownerUid AND syncState != :syncedState
        """
    )
    fun observePendingCount(
        ownerUid: String,
        syncedState: SyncState = SyncState.SYNCED
    ): Flow<Int>

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionWithItems?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<TransactionItemEntity>)

    @Query("DELETE FROM transaction_items WHERE transactionId = :transactionId")
    suspend fun deleteItemsForTransaction(transactionId: String)

    @Transaction
    suspend fun upsertTransactionWithItems(
        entity: TransactionEntity,
        items: List<TransactionItemEntity>
    ) {
        insertTransaction(entity)
        deleteItemsForTransaction(entity.id)
        if (items.isNotEmpty()) {
            insertItems(items)
        }
    }

    @Transaction
    suspend fun replaceAllForOwner(
        ownerUid: String?,
        entries: List<Pair<TransactionEntity, List<TransactionItemEntity>>>
    ) {
        if (ownerUid == null) {
            deleteAllGuest()
        } else {
            deleteAllForOwner(ownerUid)
        }
        for ((tx, items) in entries) {
            insertTransaction(tx)
            if (items.isNotEmpty()) {
                insertItems(items)
            }
        }
    }

    @Query("DELETE FROM transactions WHERE ownerUid IS NULL")
    suspend fun deleteAllGuest()

    @Query("DELETE FROM transactions WHERE ownerUid = :ownerUid")
    suspend fun deleteAllForOwner(ownerUid: String)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun hardDeleteById(id: String)

    @Query("UPDATE transactions SET syncState = :syncState WHERE id = :id")
    suspend fun updateSyncState(id: String, syncState: SyncState)
}
