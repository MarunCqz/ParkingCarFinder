package com.parkingcarfinder.app.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

private val Context.parkingDataStore by preferencesDataStore(name = "parking_preferences")

class ParkingRepository(private val context: Context) {
    private val database = ParkingDatabase.get(context)
    private val dao = database.parkingDao()

    private object PreferenceKeys {
        val retentionDays = intPreferencesKey("retention_days")
        val initialized = booleanPreferencesKey("initialized")
        val vehicleAddress = stringPreferencesKey("vehicle_address")
        val vehicleName = stringPreferencesKey("vehicle_name")
        val homeLatitude = doublePreferencesKey("home_latitude")
        val homeLongitude = doublePreferencesKey("home_longitude")
        val companyLatitude = doublePreferencesKey("company_latitude")
        val companyLongitude = doublePreferencesKey("company_longitude")
        val lastDisconnectAt = longPreferencesKey("last_disconnect_at")
    }

    val records: Flow<List<ParkingRecord>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val preferences: Flow<AppPreferences> =
        context.parkingDataStore.data
            .catch { error ->
                if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error
            }
            .map { values ->
                AppPreferences(
                    retentionDays = values[PreferenceKeys.retentionDays]
                        ?.takeIf { it in ParkingRules.retentionOptions }
                        ?: 7,
                    initialized = values[PreferenceKeys.initialized] ?: false,
                    vehicleAddress = values[PreferenceKeys.vehicleAddress],
                    vehicleName = values[PreferenceKeys.vehicleName],
                    home = if (values[PreferenceKeys.homeLatitude] != null && values[PreferenceKeys.homeLongitude] != null) {
                        SavedPlace(
                            latitude = values[PreferenceKeys.homeLatitude]!!,
                            longitude = values[PreferenceKeys.homeLongitude]!!,
                        )
                    } else {
                        null
                    },
                    company = if (values[PreferenceKeys.companyLatitude] != null && values[PreferenceKeys.companyLongitude] != null) {
                        SavedPlace(
                            latitude = values[PreferenceKeys.companyLatitude]!!,
                            longitude = values[PreferenceKeys.companyLongitude]!!,
                        )
                    } else {
                        null
                    },
                    lastDisconnectAt = values[PreferenceKeys.lastDisconnectAt] ?: 0L,
                )
            }

    suspend fun initialize(now: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.IO) {
            cleanupExpired(now)
            if (!preferences.first().initialized) {
                insertDemoRecord(now)
                context.parkingDataStore.edit { values ->
                    values[PreferenceKeys.initialized] = true
                    if (values[PreferenceKeys.retentionDays] == null) {
                        values[PreferenceKeys.retentionDays] = 7
                    }
                }
            }
        }
    }

    suspend fun createRecord(
        draft: RecordDraft,
        now: Long = System.currentTimeMillis(),
    ): String = withContext(Dispatchers.IO) {
        require(draft.isValid) { "至少保存一张照片或填写一项位置信息" }
        val retentionDays = preferences.first().retentionDays
        val recordId = UUID.randomUUID().toString()
        val staged = stagePhotos(recordId, draft.photoPaths, draft.coverPath)
        val entity = ParkingRecordEntity(
            id = recordId,
            vehicleId = DEFAULT_VEHICLE_ID,
            createdAt = now,
            expiresAt = ParkingRules.expiryFrom(now, retentionDays),
            floor = draft.floor.trim(),
            zone = draft.zone.trim(),
            space = draft.space.trim(),
            nearby = draft.nearby.trim(),
            status = ParkingStatus.CURRENT.name,
            triggerSource = SOURCE_MANUAL,
            latitude = draft.location?.latitude,
            longitude = draft.location?.longitude,
            locationAccuracy = draft.location?.accuracyMeters,
            locationCapturedAt = draft.location?.capturedAt,
        )
        try {
            database.withTransaction {
                dao.archiveOtherCurrent(recordId)
                dao.insertRecord(entity)
                if (staged.isNotEmpty()) dao.insertPhotos(staged)
            }
            recordId
        } catch (error: Throwable) {
            recordDirectory(recordId).deleteRecursively()
            throw error
        }
    }

    suspend fun updateRecord(draft: RecordDraft): String = withContext(Dispatchers.IO) {
        val recordId = requireNotNull(draft.recordId) { "缺少记录标识" }
        require(draft.isValid) { "至少保存一张照片或填写一项位置信息" }
        val existing = dao.getRecord(recordId) ?: error("这条停车记录已不存在")
        val oldPaths = dao.getPhotoPaths(recordId)
        val oldPathSet = oldPaths.toSet()
        val staged = stagePhotos(recordId, draft.photoPaths, draft.coverPath, oldPathSet)
        val finalPaths = staged.map { it.filePath }.toSet()

        try {
            database.withTransaction {
                dao.updateDetails(
                    recordId = recordId,
                    floor = draft.floor.trim(),
                    zone = draft.zone.trim(),
                    space = draft.space.trim(),
                    nearby = draft.nearby.trim(),
                    latitude = draft.location?.latitude,
                    longitude = draft.location?.longitude,
                    locationAccuracy = draft.location?.accuracyMeters,
                    locationCapturedAt = draft.location?.capturedAt,
                )
                dao.deletePhotosFor(recordId)
                if (staged.isNotEmpty()) dao.insertPhotos(staged)
            }
        } catch (error: Throwable) {
            staged.filter { it.filePath !in oldPathSet }.forEach { File(it.filePath).delete() }
            throw error
        }

        oldPaths.filter { it !in finalPaths }.forEach { File(it).delete() }
        existing.id
    }

    suspend fun markFound(recordId: String) = withContext(Dispatchers.IO) {
        dao.updateStatus(recordId, ParkingStatus.FOUND.name)
    }

    suspend fun extendRecord(
        recordId: String,
        days: Int,
        now: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        dao.updateExpiry(recordId, ParkingRules.extensionFrom(now, days))
    }

    suspend fun updateRecordLocation(
        recordId: String,
        location: ParkingLocation,
    ) = withContext(Dispatchers.IO) {
        if (dao.getRecord(recordId) == null) throw IOException("这条停车记录已不存在")
        dao.updateLocation(
            recordId = recordId,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracyMeters,
            capturedAt = location.capturedAt,
        )
    }

    suspend fun deleteRecord(recordId: String) = withContext(Dispatchers.IO) {
        dao.getRecord(recordId) ?: return@withContext
        val directory = recordDirectory(recordId)
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("照片文件暂时无法删除")
        }
        dao.deleteRecord(recordId)
    }

    /**
     * Deletes records one by one so one damaged file cannot block removal of the
     * other selected entries. Returns the IDs that were actually removed.
     */
    suspend fun deleteRecords(recordIds: Collection<String>): List<String> =
        withContext(Dispatchers.IO) {
            val deleted = mutableListOf<String>()
            recordIds.distinct().forEach { recordId ->
                try {
                    deleteRecord(recordId)
                    deleted += recordId
                } catch (_: Throwable) {
                    // Keep failed records so the user can retry or inspect them.
                }
            }
            deleted
        }

    suspend fun cleanupExpired(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val expired = dao.getExpired(now)
        var removed = 0
        expired.forEach { record ->
            val directory = recordDirectory(record.id)
            if (directory.exists() && !directory.deleteRecursively()) {
                throw IOException("到期照片暂时无法清理")
            }
            dao.deleteRecord(record.id)
            removed += 1
        }
        removed
    }

    suspend fun loadDemoRecord(now: Long = System.currentTimeMillis()): String =
        withContext(Dispatchers.IO) { insertDemoRecord(now) }

    suspend fun setRetentionDays(days: Int) {
        require(days in ParkingRules.retentionOptions)
        context.parkingDataStore.edit { values ->
            values[PreferenceKeys.retentionDays] = days
        }
    }

    suspend fun selectVehicle(address: String, name: String) {
        context.parkingDataStore.edit { values ->
            values[PreferenceKeys.vehicleAddress] = address
            values[PreferenceKeys.vehicleName] = name
        }
    }

    suspend fun clearVehicle() {
        context.parkingDataStore.edit { values ->
            values.remove(PreferenceKeys.vehicleAddress)
            values.remove(PreferenceKeys.vehicleName)
        }
    }

    suspend fun saveFrequentPlace(kind: FrequentPlaceKind, location: ParkingLocation) {
        context.parkingDataStore.edit { values ->
            val latKey = if (kind == FrequentPlaceKind.HOME) {
                PreferenceKeys.homeLatitude
            } else {
                PreferenceKeys.companyLatitude
            }
            val lonKey = if (kind == FrequentPlaceKind.HOME) {
                PreferenceKeys.homeLongitude
            } else {
                PreferenceKeys.companyLongitude
            }
            values[latKey] = location.latitude
            values[lonKey] = location.longitude
        }
    }

    suspend fun clearFrequentPlace(kind: FrequentPlaceKind) {
        context.parkingDataStore.edit { values ->
            if (kind == FrequentPlaceKind.HOME) {
                values.remove(PreferenceKeys.homeLatitude)
                values.remove(PreferenceKeys.homeLongitude)
            } else {
                values.remove(PreferenceKeys.companyLatitude)
                values.remove(PreferenceKeys.companyLongitude)
            }
        }
    }

    suspend fun setLastDisconnectAt(timestamp: Long) {
        context.parkingDataStore.edit { values ->
            values[PreferenceKeys.lastDisconnectAt] = timestamp
        }
    }

    suspend fun exportToGallery(photoPath: String): String = withContext(Dispatchers.IO) {
        val source = File(photoPath)
        require(source.isFile) { "照片文件不存在" }
        val displayName = "泊记_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/泊记")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法创建相册文件")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                source.inputStream().buffered().use { input -> input.copyTo(output) }
            } ?: throw IOException("无法写入相册文件")
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, ready, null, null)
            "已导出到相册 Pictures/泊记"
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    fun storageBytes(): Long =
        File(context.filesDir, PHOTO_ROOT).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private suspend fun insertDemoRecord(now: Long): String {
        val recordId = UUID.randomUUID().toString()
        val directory = recordDirectory(recordId)
        return try {
            val paths = DemoPhotoFactory.generate(directory)
            val photos = paths.mapIndexed { index, path ->
                ParkingPhotoEntity(
                    id = UUID.randomUUID().toString(),
                    recordId = recordId,
                    filePath = path,
                    sortOrder = index,
                    isCover = index == 0,
                )
            }
            val record = ParkingRecordEntity(
                id = recordId,
                vehicleId = DEFAULT_VEHICLE_ID,
                createdAt = now - 36 * 60 * 1000L,
                expiresAt = ParkingRules.expiryFrom(now - 36 * 60 * 1000L, 7),
                floor = "B2",
                zone = "C 区",
                space = "C-128",
                nearby = "3 号电梯厅旁，靠近蓝色立柱",
                status = ParkingStatus.CURRENT.name,
                triggerSource = SOURCE_DEMO,
            )
            database.withTransaction {
                dao.archiveOtherCurrent(recordId)
                dao.insertRecord(record)
                dao.insertPhotos(photos)
            }
            recordId
        } catch (error: Throwable) {
            directory.deleteRecursively()
            throw error
        }
    }

    /**
     * Moves/copies draft photos into the record's durable directory. Existing paths are
     * retained when editing. Newly created files are removed if staging fails.
     */
    private fun stagePhotos(
        recordId: String,
        sourcePaths: List<String>,
        coverPath: String?,
        existingPaths: Set<String> = emptySet(),
    ): List<ParkingPhotoEntity> {
        val directory = recordDirectory(recordId)
        if (!directory.exists() && !directory.mkdirs()) throw IOException("无法创建照片目录")
        val newlyCreated = mutableListOf<File>()
        return try {
            val finalPaths = sourcePaths.map { sourcePath ->
                if (sourcePath in existingPaths) {
                    sourcePath
                } else {
                    val source = File(sourcePath)
                    if (!source.isFile) error("待保存的照片不存在")
                    val extension = source.extension.lowercase()
                        .takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
                    val destination = File(directory, "${UUID.randomUUID()}.$extension")
                    if (!source.renameTo(destination)) {
                        source.copyTo(destination, overwrite = false)
                        source.delete()
                    }
                    newlyCreated += destination
                    destination.absolutePath
                }
            }
            val selectedCover = coverPath
                ?.takeIf { it in sourcePaths }
                ?: sourcePaths.firstOrNull()
            finalPaths.mapIndexed { index, path ->
                ParkingPhotoEntity(
                    id = UUID.randomUUID().toString(),
                    recordId = recordId,
                    filePath = path,
                    sortOrder = index,
                    isCover = path == selectedCover,
                )
            }
        } catch (error: Throwable) {
            newlyCreated.forEach { it.delete() }
            if (existingPaths.isEmpty()) directory.deleteRecursively()
            throw error
        }
    }

    private fun recordDirectory(recordId: String) =
        File(File(context.filesDir, PHOTO_ROOT), recordId)

    private fun RecordWithPhotos.toDomain(): ParkingRecord {
        val parsedStatus = runCatching { ParkingStatus.valueOf(record.status) }
            .getOrDefault(ParkingStatus.HISTORY)
        return ParkingRecord(
            id = record.id,
            createdAt = record.createdAt,
            expiresAt = record.expiresAt,
            floor = record.floor,
            zone = record.zone,
            space = record.space,
            nearby = record.nearby,
            status = parsedStatus,
            triggerSource = record.triggerSource,
            photos = photos.sortedBy { it.sortOrder }.map {
                ParkingPhoto(id = it.id, filePath = it.filePath, isCover = it.isCover)
            },
            location = if (record.latitude != null && record.longitude != null) {
                ParkingLocation(
                    latitude = record.latitude,
                    longitude = record.longitude,
                    accuracyMeters = record.locationAccuracy ?: 0f,
                    capturedAt = record.locationCapturedAt ?: record.createdAt,
                )
            } else {
                null
            },
        )
    }

    companion object {
        const val PHOTO_ROOT = "parking_photos"
        const val DRAFT_ROOT = "draft_photos"
        const val DEFAULT_VEHICLE_ID = "my-car"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_DEMO = "demo"
    }
}
