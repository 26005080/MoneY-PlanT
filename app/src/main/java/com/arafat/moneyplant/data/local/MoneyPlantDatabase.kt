package com.arafat.moneyplant.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [TransactionEntity::class, TransactionItemEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomTypeConverters::class)
abstract class MoneyPlantDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: MoneyPlantDatabase? = null

        fun getInstance(context: Context): MoneyPlantDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoneyPlantDatabase::class.java,
                    "moneyplant.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
