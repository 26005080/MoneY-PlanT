package com.arafat.moneyplant.data.remote

import android.content.Context
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.ThemeMode
import com.arafat.moneyplant.domain.TransactionType
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

object FirebaseAvailability {
    fun isConfigured(context: Context): Boolean {
        return try {
            val hasApp = FirebaseApp.getApps(context).isNotEmpty()
            val hasWebClient = context.getString(R.string.default_web_client_id).isNotBlank()
            val hasDbId = context.getString(R.string.firestore_database_id).isNotBlank()
            hasApp && hasWebClient && hasDbId
        } catch (_: Exception) {
            false
        }
    }
}

class FirestoreSyncDataSource(
    private val context: Context
) {
    private val db: FirebaseFirestore? by lazy {
        try {
            if (!FirebaseAvailability.isConfigured(context)) return@lazy null
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        } catch (_: Exception) {
            null
        }
    }

    private fun requireUid(expectedUid: String): String {
        val current = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        } ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(current == expectedUid) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return current
    }

    private fun requireDb(): FirebaseFirestore {
        return db ?: throw IllegalStateException("Firebase is not configured yet.")
    }

    suspend fun fetchTransactions(uid: String): Result<List<CashTransaction>> {
        val path = "users/$uid/transactions"
        return try {
            requireUid(uid)
            val firestore = requireDb()
            val snapshot = firestore.collection("users")
                .document(uid)
                .collection("transactions")
                .get()
                .await()

            val list = snapshot.documents.mapNotNull { doc ->
                parseTransactionDoc(doc, uid)
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertTransaction(uid: String, tx: CashTransaction, existsInCloud: Boolean): Result<Unit> {
        val path = "users/$uid/transactions/${tx.id}"
        return try {
            requireUid(uid)
            val firestore = requireDb()
            val docRef = firestore.collection("users")
                .document(uid)
                .collection("transactions")
                .document(tx.id)

            val itemMaps = tx.items.filter { it.count > 0 }.map { item ->
                mapOf(
                    "id" to item.id,
                    "kind" to item.kind.name,
                    "denomination" to item.denomination,
                    "count" to item.count
                )
            }

            if (!existsInCloud) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "type" to tx.type.name,
                    "date" to tx.date.toString(),
                    "items" to itemMaps,
                    "clientCreatedAt" to tx.createdAt,
                    "clientUpdatedAt" to tx.updatedAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.reason?.takeIf { it.isNotBlank() }?.let { createPayload["reason"] = it.take(120) }
                tx.note?.takeIf { it.isNotBlank() }?.let { createPayload["note"] = it.take(500) }
                tx.deletedAt?.let { createPayload["deletedAt"] = it }

                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "type" to tx.type.name,
                    "date" to tx.date.toString(),
                    "items" to itemMaps,
                    "clientUpdatedAt" to maxOf(tx.updatedAt, tx.createdAt),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "reason" to (tx.reason?.takeIf { it.isNotBlank() }?.take(120) ?: FieldValue.delete()),
                    "note" to (tx.note?.takeIf { it.isNotBlank() }?.take(500) ?: FieldValue.delete())
                )
                if (tx.deletedAt != null) {
                    updatePayload["deletedAt"] = tx.deletedAt
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsInCloud) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchProfileSettings(uid: String): Result<AppSettings?> {
        val path = "users/$uid/settings/profile"
        return try {
            requireUid(uid)
            val firestore = requireDb()
            val doc = firestore.collection("users")
                .document(uid)
                .collection("settings")
                .document("profile")
                .get()
                .await()

            if (!doc.exists()) return Result.success(null)
            val data = doc.data ?: return Result.success(null)

            val language = when (data["language"] as? String) {
                "en" -> "en"
                else -> "bn"
            }
            val themeMode = enumValues<ThemeMode>().firstOrNull {
                it.name == (data["themeMode"] as? String)
            } ?: ThemeMode.SYSTEM
            val reminderFreq = enumValues<ReminderFrequency>().firstOrNull {
                it.name == (data["reminderFrequency"] as? String)
            } ?: ReminderFrequency.OFF

            val settings = AppSettings(
                language = language,
                themeMode = themeMode,
                oneTakaNoteEnabled = data["oneTakaNoteEnabled"] as? Boolean ?: false,
                coinsEnabled = data["coinsEnabled"] as? Boolean ?: false,
                savingsGoalAmount = (data["savingsGoalAmount"] as? Number)?.toLong() ?: 0L,
                reminderEnabled = data["reminderEnabled"] as? Boolean ?: false,
                reminderFrequency = reminderFreq,
                reminderHour = ((data["reminderHour"] as? Number)?.toInt() ?: 20).coerceIn(0, 23),
                reminderMinute = ((data["reminderMinute"] as? Number)?.toInt() ?: 0).coerceIn(0, 59),
                appLockEnabled = data["appLockEnabled"] as? Boolean ?: false,
                pinHash = null,
                settingsUpdatedAt = (data["clientUpdatedAt"] as? Number)?.toLong() ?: 1L
            )
            Result.success(settings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProfileSettings(uid: String, settings: AppSettings, existsInCloud: Boolean): Result<Unit> {
        val path = "users/$uid/settings/profile"
        return try {
            requireUid(uid)
            val firestore = requireDb()
            val docRef = firestore.collection("users")
                .document(uid)
                .collection("settings")
                .document("profile")

            if (!existsInCloud) {
                val payload = mapOf(
                    "userId" to uid,
                    "language" to settings.language,
                    "themeMode" to settings.themeMode.name,
                    "oneTakaNoteEnabled" to settings.oneTakaNoteEnabled,
                    "coinsEnabled" to settings.coinsEnabled,
                    "savingsGoalAmount" to settings.savingsGoalAmount.coerceAtLeast(0L),
                    "reminderEnabled" to settings.reminderEnabled,
                    "reminderFrequency" to settings.reminderFrequency.name,
                    "reminderHour" to settings.reminderHour.coerceIn(0, 23),
                    "reminderMinute" to settings.reminderMinute.coerceIn(0, 59),
                    "appLockEnabled" to settings.appLockEnabled,
                    "clientUpdatedAt" to maxOf(settings.settingsUpdatedAt, 1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val payload = mapOf(
                    "language" to settings.language,
                    "themeMode" to settings.themeMode.name,
                    "oneTakaNoteEnabled" to settings.oneTakaNoteEnabled,
                    "coinsEnabled" to settings.coinsEnabled,
                    "savingsGoalAmount" to settings.savingsGoalAmount.coerceAtLeast(0L),
                    "reminderEnabled" to settings.reminderEnabled,
                    "reminderFrequency" to settings.reminderFrequency.name,
                    "reminderHour" to settings.reminderHour.coerceIn(0, 23),
                    "reminderMinute" to settings.reminderMinute.coerceIn(0, 59),
                    "appLockEnabled" to settings.appLockEnabled,
                    "clientUpdatedAt" to maxOf(settings.settingsUpdatedAt, 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsInCloud) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllCloudData(uid: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireUid(uid)
            val firestore = requireDb()
            val txCol = firestore.collection("users").document(uid).collection("transactions")
            val docs = txCol.get().await()
            val batch = firestore.batch()
            for (doc in docs.documents) {
                batch.delete(doc.reference)
            }
            val profileRef = firestore.collection("users").document(uid).collection("settings").document("profile")
            batch.delete(profileRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun parseTransactionDoc(doc: DocumentSnapshot, uid: String): CashTransaction? {
        val data = doc.data ?: return null
        val type = enumValues<TransactionType>().firstOrNull {
            it.name == (data["type"] as? String)
        } ?: TransactionType.DEPOSIT

        val dateStr = data["date"] as? String ?: return null
        val date = try {
            LocalDate.parse(dateStr)
        } catch (_: Exception) {
            return null
        }

        val rawItems = data["items"] as? List<*> ?: emptyList<Any>()
        val items = rawItems.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val itemId = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val kind = enumValues<MoneyKind>().firstOrNull { it.name == (map["kind"] as? String) }
                ?: MoneyKind.NOTE
            val denomination = (map["denomination"] as? Number)?.toInt() ?: 0
            val count = (map["count"] as? Number)?.toInt() ?: 0
            if (denomination <= 0 || count <= 0) return@mapNotNull null
            CashTransactionItem(
                id = itemId,
                transactionId = doc.id,
                kind = kind,
                denomination = denomination,
                count = count
            )
        }

        val clientCreatedAt = (data["clientCreatedAt"] as? Number)?.toLong() ?: 1L
        val clientUpdatedAt = (data["clientUpdatedAt"] as? Number)?.toLong() ?: clientCreatedAt
        val deletedAt = (data["deletedAt"] as? Number)?.toLong()

        return CashTransaction(
            id = doc.id,
            ownerUid = uid,
            type = type,
            date = date,
            reason = data["reason"] as? String,
            note = data["note"] as? String,
            createdAt = clientCreatedAt,
            updatedAt = clientUpdatedAt,
            deletedAt = deletedAt,
            syncState = SyncState.SYNCED,
            items = items
        )
    }
}
