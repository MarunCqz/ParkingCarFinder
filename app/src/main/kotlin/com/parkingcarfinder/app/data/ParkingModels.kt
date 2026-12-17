package com.parkingcarfinder.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.util.concurrent.TimeUnit

enum class ParkingStatus {
    CURRENT,
    HISTORY,
    FOUND,
}

@Entity(tableName = "parking_records")
data class ParkingRecordEntity(
    @PrimaryKey val id: String,
    val vehicleId: String,
    val createdAt: Long,
    val expiresAt: Long,
    val floor: String,
    val zone: String,
    val space: String,
    val nearby: String,
    val status: String,
    val triggerSource: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracy: Float? = null,
    val locationCapturedAt: Long? = null,
)

@Entity(
    tableName = "parking_photos",
    foreignKeys = [
        ForeignKey(
            entity = ParkingRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recordId")],
)
data class ParkingPhotoEntity(
    @PrimaryKey val id: String,
    val recordId: String,
    val filePath: String,
    val sortOrder: Int,
    val isCover: Boolean,
)

data class RecordWithPhotos(
    @Embedded val record: ParkingRecordEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "recordId",
    )
    val photos: List<ParkingPhotoEntity>,
)

data class ParkingPhoto(
    val id: String,
    val filePath: String,
    val isCover: Boolean,
)

data class ParkingLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val capturedAt: Long,
)

data class SavedPlace(
    val latitude: Double,
    val longitude: Double,
)

enum class FrequentPlaceKind(val label: String) {
    HOME("家"),
    COMPANY("公司"),
}

data class ParkingRecord(
    val id: String,
    val createdAt: Long,
    val expiresAt: Long,
    val floor: String,
    val zone: String,
    val space: String,
    val nearby: String,
    val status: ParkingStatus,
    val triggerSource: String,
    val photos: List<ParkingPhoto>,
    val location: ParkingLocation? = null,
) {
    val coverPhoto: ParkingPhoto?
        get() = photos.firstOrNull { it.isCover } ?: photos.firstOrNull()

    val title: String
        get() = buildList {
            if (floor.isNotBlank()) add(floor)
            if (zone.isNotBlank()) add(zone)
            if (space.isNotBlank()) add(space)
        }.joinToString(" · ").ifBlank { "未填写位置" }

    val isDemo: Boolean
        get() = triggerSource == "demo"
}

data class RecordDraft(
    val recordId: String? = null,
    val floor: String = "",
    val zone: String = "",
    val space: String = "",
    val nearby: String = "",
    val photoPaths: List<String> = emptyList(),
    val coverPath: String? = null,
    val location: ParkingLocation? = null,
) {
    val hasLocationText: Boolean
        get() = floor.isNotBlank() || zone.isNotBlank() || space.isNotBlank() || nearby.isNotBlank()

    val isValid: Boolean
        get() = photoPaths.isNotEmpty() || hasLocationText
}

data class AppPreferences(
    val retentionDays: Int = 7,
    val initialized: Boolean = false,
    val vehicleAddress: String? = null,
    val vehicleName: String? = null,
    val home: SavedPlace? = null,
    val company: SavedPlace? = null,
    val lastDisconnectAt: Long = 0L,
)

object ParkingRules {
    val retentionOptions = listOf(3, 7, 30)
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun expiryFrom(createdAt: Long, retentionDays: Int = 7): Long =
        createdAt + retentionDays.coerceIn(retentionOptions.first(), retentionOptions.last()) * DAY_MILLIS

    fun extensionFrom(now: Long, days: Int): Long =
        now + days.coerceIn(1, 365) * DAY_MILLIS

    fun remainingMillis(expiresAt: Long, now: Long): Long =
        (expiresAt - now).coerceAtLeast(0L)

    fun remainingLabel(expiresAt: Long, now: Long): String {
        val remaining = remainingMillis(expiresAt, now)
        if (remaining <= 0L) return "已到期"
        val totalMinutes = remaining / TimeUnit.MINUTES.toMillis(1)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "还剩 $days 天 $hours 小时"
            hours > 0 -> "还剩 $hours 小时 $minutes 分钟"
            else -> "还剩 $minutes 分钟"
        }
    }
}
