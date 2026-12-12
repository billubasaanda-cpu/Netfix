package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredGame: String = "bgmi",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudScanReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameProfileId: String = "bgmi",
    val gameDisplayName: String = "BGMI",
    val transportLabel: String = "Network",
    val repairCompleted: Boolean = false,
    val beforeHealthScore: Long = 0L,
    val afterHealthScore: Long = 0L,
    val beforePingMs: Long? = null,
    val afterPingMs: Long? = null,
    val beforeJitterMs: Long? = null,
    val afterJitterMs: Long? = null,
    val beforePacketLoss: Long = 0L,
    val afterPacketLoss: Long = 0L,
    val beforeDnsMs: Long? = null,
    val afterDnsMs: Long? = null,
    val totalIssuesDetected: Long = 0L,
    val fixedCount: Long = 0L,
    val partialCount: Long = 0L,
    val manualCount: Long = 0L,
    val cannotFixCount: Long = 0L,
    val summaryNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun displayTimestampMs(): Long =
        (updatedAt ?: createdAt ?: Timestamp.now()).toDate().time
}

sealed interface CloudHistoryUiState {
    data object Loading : CloudHistoryUiState
    data class Success(val reports: List<CloudScanReport>) : CloudHistoryUiState
    data class Error(val message: String) : CloudHistoryUiState
}
