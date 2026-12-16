package com.parkingcarfinder.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ParkingDao {
    @Transaction
    @Query("SELECT * FROM parking_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RecordWithPhotos>>

    @Query("SELECT * FROM parking_records WHERE id = :id")
    suspend fun getRecord(id: String): ParkingRecordEntity?

    @Query("SELECT * FROM parking_records WHERE expiresAt <= :now")
    suspend fun getExpired(now: Long): List<ParkingRecordEntity>

    @Query("SELECT filePath FROM parking_photos WHERE recordId = :recordId")
    suspend fun getPhotoPaths(recordId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecord(record: ParkingRecordEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPhotos(photos: List<ParkingPhotoEntity>)

    @Query("UPDATE parking_records SET status = 'HISTORY' WHERE status = 'CURRENT' AND id != :keepId")
    suspend fun archiveOtherCurrent(keepId: String)

    @Query(
        """
        UPDATE parking_records
        SET floor = :floor, zone = :zone, space = :space, nearby = :nearby,
            latitude = :latitude, longitude = :longitude,
            locationAccuracy = :locationAccuracy, locationCapturedAt = :locationCapturedAt
        WHERE id = :recordId
        """,
    )
    suspend fun updateDetails(
        recordId: String,
        floor: String,
        zone: String,
        space: String,
        nearby: String,
        latitude: Double?,
        longitude: Double?,
        locationAccuracy: Float?,
        locationCapturedAt: Long?,
    )

    @Query("UPDATE parking_records SET status = :status WHERE id = :recordId")
    suspend fun updateStatus(recordId: String, status: String)

    @Query("UPDATE parking_records SET expiresAt = :expiresAt WHERE id = :recordId")
    suspend fun updateExpiry(recordId: String, expiresAt: Long)

    @Query(
        """
        UPDATE parking_records
        SET latitude = :latitude, longitude = :longitude,
            locationAccuracy = :accuracy, locationCapturedAt = :capturedAt
        WHERE id = :recordId
        """,
    )
    suspend fun updateLocation(
        recordId: String,
        latitude: Double,
        longitude: Double,
        accuracy: Float,
        capturedAt: Long,
    )

    @Query("DELETE FROM parking_photos WHERE recordId = :recordId")
    suspend fun deletePhotosFor(recordId: String)

    @Query("DELETE FROM parking_records WHERE id = :recordId")
    suspend fun deleteRecord(recordId: String)

    @Query("SELECT COUNT(*) FROM parking_records")
    suspend fun countRecords(): Int
}

@Database(
    entities = [ParkingRecordEntity::class, ParkingPhotoEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class ParkingDatabase : RoomDatabase() {
    abstract fun parkingDao(): ParkingDao

    companion object {
        @Volatile
        private var instance: ParkingDatabase? = null

        fun get(context: Context): ParkingDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ParkingDatabase::class.java,
                    "parking.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parking_records ADD COLUMN latitude REAL")
                db.execSQL("ALTER TABLE parking_records ADD COLUMN longitude REAL")
                db.execSQL("ALTER TABLE parking_records ADD COLUMN locationAccuracy REAL")
                db.execSQL("ALTER TABLE parking_records ADD COLUMN locationCapturedAt INTEGER")
            }
        }
    }
}
