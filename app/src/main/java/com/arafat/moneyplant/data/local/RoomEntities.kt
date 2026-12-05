package com.arafat.moneyplant.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.TransactionType
import java.time.LocalDate

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["ownerUid"]),
        Index(value = ["date"]),
        Index(value = ["syncState"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String?,
    val type: TransactionType,
    val date: LocalDate,
    val reason: String?,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val syncState: SyncState
)

@Entity(
    tableName = "transaction_items",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["transactionId"])]
)
data class TransactionItemEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val kind: MoneyKind,
    val denomination: Int,
    val count: Int
)

data class TransactionWithItems(
    @Embedded val transaction: TransactionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "transactionId"
    )
    val items: List<TransactionItemEntity>
) {
    fun toDomain(): CashTransaction = CashTransaction(
        id = transaction.id,
        ownerUid = transaction.ownerUid,
        type = transaction.type,
        date = transaction.date,
        reason = transaction.reason,
        note = transaction.note,
        createdAt = transaction.createdAt,
        updatedAt = transaction.updatedAt,
        deletedAt = transaction.deletedAt,
        syncState = transaction.syncState,
        items = items.map {
            CashTransactionItem(
                id = it.id,
                transactionId = it.transactionId,
                kind = it.kind,
                denomination = it.denomination,
                count = it.count
            )
        }
    )
}

fun CashTransaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    ownerUid = ownerUid,
    type = type,
    date = date,
    reason = reason,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncState = syncState
)

fun CashTransaction.toItemEntities(): List<TransactionItemEntity> = items
    .filter { it.count > 0 }
    .map {
        TransactionItemEntity(
            id = it.id,
            transactionId = id,
            kind = it.kind,
            denomination = it.denomination,
            count = it.count
        )
    }

class RoomTypeConverters {
    @TypeConverter
    fun fromLocalDate(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }

    @TypeConverter
    fun fromTransactionType(type: TransactionType): String = type.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType =
        enumValues<TransactionType>().firstOrNull { it.name == value } ?: TransactionType.DEPOSIT

    @TypeConverter
    fun fromMoneyKind(kind: MoneyKind): String = kind.name

    @TypeConverter
    fun toMoneyKind(value: String): MoneyKind =
        enumValues<MoneyKind>().firstOrNull { it.name == value } ?: MoneyKind.NOTE

    @TypeConverter
    fun fromSyncState(state: SyncState): String = state.name

    @TypeConverter
    fun toSyncState(value: String): SyncState =
        enumValues<SyncState>().firstOrNull { it.name == value } ?: SyncState.PENDING
}
