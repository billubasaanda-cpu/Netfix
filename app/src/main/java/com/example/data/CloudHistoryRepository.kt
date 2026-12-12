package com.example.data

import android.content.Context
import com.example.model.DetectedIssue
import com.example.model.GameProfile
import com.example.model.NetworkScanSnapshot
import com.example.model.RepairReport
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val FIRESTORE_DATABASE_ID_RES = "firestore_database_id"

fun resolveFirestoreDatabaseId(context: Context): String {
    val appCtx = context.applicationContext
    val resId = appCtx.resources.getIdentifier(
        FIRESTORE_DATABASE_ID_RES,
        "string",
        appCtx.packageName,
    )
    if (resId != 0) {
        val value = runCatching { appCtx.getString(resId).trim() }.getOrNull()
        if (!value.isNullOrBlank()) return value
    }
    error("Firestore database ID resource 'firestore_database_id' is not configured.")
}

/**
 * Authenticated Firestore repository targeting the provisioned named database ID
 * (`firestore_database_id`) with strict user-scoped isolation under `/users/{uid}`.
 */
class CloudHistoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(resolveFirestoreDatabaseId(context)),
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    fun observeReports(userId: String): Flow<List<CloudScanReport>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch; refusing cross-user read." }
        val path = "users/$uid/scan_reports"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("scan_reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudScanReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch; refusing cross-user profile read." }
        val path = "users/$uid"
        emitAll(
            db.collection("users")
                .document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        preferredGame: GameProfile,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user profile write." }
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val safeName = displayName.trim().take(80).ifBlank { "Netfix Gamer" }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredGame" to preferredGame.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredGame(userId: String, profile: GameProfile): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user profile update." }
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "preferredGame" to profile.id,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                val safeName = auth.currentUser?.displayName?.trim()?.take(80)
                    ?.ifBlank { "Netfix Gamer" } ?: "Netfix Gamer"
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredGame" to profile.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScanSnapshot(
        userId: String,
        snapshot: NetworkScanSnapshot,
        issues: List<DetectedIssue>,
        aiBrief: String?,
    ): Result<String> {
        var docPath = "users/$userId/scan_reports"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user report write." }
            val docRef = db.collection("users").document(uid).collection("scan_reports").document()
            docPath = docRef.path

            val summary = (aiBrief?.take(380) ?: if (issues.isEmpty()) {
                "Clean scan — no network issues detected."
            } else {
                "${issues.size} issue(s) detected: ${issues.take(2).joinToString(", ") { it.title }}"
            }).take(400)

            val ping = (snapshot.activeGameSummary.pingMs ?: snapshot.coreLatencyStats.avgPingMs)
                ?.toLong()?.coerceIn(0L, 60000L)
            val jitter = (snapshot.activeGameSummary.jitterMs ?: snapshot.coreLatencyStats.jitterMs)
                ?.toLong()?.coerceIn(0L, 60000L)
            val loss = maxOf(
                snapshot.coreLatencyStats.packetLossPercent,
                snapshot.activeGameSummary.packetLossPercent,
            ).toLong().coerceIn(0L, 100L)
            val dns = snapshot.systemDnsResolveMs?.toLong()?.coerceIn(0L, 60000L)
            val health = snapshot.healthScore.toLong().coerceIn(0L, 100L)

            val rawPayload: Map<String, Any?> = mapOf(
                "userId" to uid,
                "gameProfileId" to snapshot.activeGame.id,
                "gameDisplayName" to snapshot.activeGame.displayName.take(40).ifBlank { "Game" },
                "transportLabel" to snapshot.interfaceInfo.transportLabel.take(60).ifBlank { "Network" },
                "repairCompleted" to false,
                "beforeHealthScore" to health,
                "afterHealthScore" to health,
                "beforePingMs" to ping,
                "afterPingMs" to ping,
                "beforeJitterMs" to jitter,
                "afterJitterMs" to jitter,
                "beforePacketLoss" to loss,
                "afterPacketLoss" to loss,
                "beforeDnsMs" to dns,
                "afterDnsMs" to dns,
                "totalIssuesDetected" to issues.size.toLong().coerceIn(0L, 50L),
                "fixedCount" to 0L,
                "partialCount" to 0L,
                "manualCount" to 0L,
                "cannotFixCount" to 0L,
                "summaryNote" to summary,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            @Suppress("UNCHECKED_CAST")
            val cleanPayload = rawPayload.filterValues { it != null } as Map<String, Any>
            docRef.set(cleanPayload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRepairReport(
        userId: String,
        report: RepairReport,
    ): Result<String> {
        var docPath = "users/$userId/scan_reports"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user report write." }
            val docRef = db.collection("users").document(uid).collection("scan_reports").document()
            docPath = docRef.path

            val before = report.beforeSnapshot
            val after = report.afterSnapshot
            val delta = after.healthScore - before.healthScore
            val deltaText = when {
                delta > 0 -> "Health +$delta%"
                delta < 0 -> "Health $delta%"
                else -> "Health steady at ${after.healthScore}%"
            }
            val summary = "$deltaText • ${report.fixedCount} fixed, ${report.partialCount} partial, ${report.manualCount} manual"
                .take(400)

            val rawPayload: Map<String, Any?> = mapOf(
                "userId" to uid,
                "gameProfileId" to report.gameProfile.id,
                "gameDisplayName" to report.gameProfile.displayName.take(40).ifBlank { "Game" },
                "transportLabel" to after.interfaceInfo.transportLabel.take(60).ifBlank { "Network" },
                "repairCompleted" to true,
                "beforeHealthScore" to before.healthScore.toLong().coerceIn(0L, 100L),
                "afterHealthScore" to after.healthScore.toLong().coerceIn(0L, 100L),
                "beforePingMs" to (before.activeGameSummary.pingMs ?: before.coreLatencyStats.avgPingMs)
                    ?.toLong()?.coerceIn(0L, 60000L),
                "afterPingMs" to (after.activeGameSummary.pingMs ?: after.coreLatencyStats.avgPingMs)
                    ?.toLong()?.coerceIn(0L, 60000L),
                "beforeJitterMs" to (before.activeGameSummary.jitterMs ?: before.coreLatencyStats.jitterMs)
                    ?.toLong()?.coerceIn(0L, 60000L),
                "afterJitterMs" to (after.activeGameSummary.jitterMs ?: after.coreLatencyStats.jitterMs)
                    ?.toLong()?.coerceIn(0L, 60000L),
                "beforePacketLoss" to maxOf(
                    before.coreLatencyStats.packetLossPercent,
                    before.activeGameSummary.packetLossPercent,
                ).toLong().coerceIn(0L, 100L),
                "afterPacketLoss" to maxOf(
                    after.coreLatencyStats.packetLossPercent,
                    after.activeGameSummary.packetLossPercent,
                ).toLong().coerceIn(0L, 100L),
                "beforeDnsMs" to before.systemDnsResolveMs?.toLong()?.coerceIn(0L, 60000L),
                "afterDnsMs" to after.systemDnsResolveMs?.toLong()?.coerceIn(0L, 60000L),
                "totalIssuesDetected" to report.totalDetected.toLong().coerceIn(0L, 50L),
                "fixedCount" to report.fixedCount.toLong().coerceIn(0L, 50L),
                "partialCount" to report.partialCount.toLong().coerceIn(0L, 50L),
                "manualCount" to report.manualCount.toLong().coerceIn(0L, 50L),
                "cannotFixCount" to report.cannotFixCount.toLong().coerceIn(0L, 50L),
                "summaryNote" to summary,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            @Suppress("UNCHECKED_CAST")
            val cleanPayload = rawPayload.filterValues { it != null } as Map<String, Any>
            docRef.set(cleanPayload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(userId: String, reportId: String): Result<Unit> {
        val path = "users/$userId/scan_reports/$reportId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(reportId.isNotBlank()) { "Report ID must not be blank." }
            db.collection("users")
                .document(uid)
                .collection("scan_reports")
                .document(reportId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllReports(userId: String): Result<Unit> {
        val path = "users/$userId/scan_reports"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user clear." }
            val snap = db.collection("users")
                .document(uid)
                .collection("scan_reports")
                .limit(50)
                .get()
                .await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
