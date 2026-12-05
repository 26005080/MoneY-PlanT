package com.arafat.moneyplant

import android.app.Application
import com.arafat.moneyplant.data.local.MoneyPlantDatabase
import com.arafat.moneyplant.data.local.SettingsDataStore
import com.arafat.moneyplant.data.remote.FirestoreSyncDataSource
import com.arafat.moneyplant.data.repository.MoneyPlantRepository
import com.arafat.moneyplant.worker.SyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MoneyPlantApplication : Application() {
    val database: MoneyPlantDatabase by lazy { MoneyPlantDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val remoteDataSource: FirestoreSyncDataSource by lazy { FirestoreSyncDataSource(this) }
    val repository: MoneyPlantRepository by lazy {
        MoneyPlantRepository(
            context = this,
            transactionDao = database.transactionDao(),
            settingsDataStore = settingsDataStore,
            remoteDataSource = remoteDataSource
        )
    }

    override fun onCreate() {
        super.onCreate()
        if (repository.isFirebaseConfigured()) {
            val uid = try {
                Firebase.auth.currentUser?.uid
            } catch (_: Exception) {
                null
            }
            if (uid != null) {
                SyncWorker.enqueue(this)
            }
        }
    }
}
