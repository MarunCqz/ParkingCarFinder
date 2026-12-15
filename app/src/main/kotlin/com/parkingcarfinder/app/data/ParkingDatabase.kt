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
        SET floor = :floor, zone = :zone, space = :space, nearby = :nearby
        WHERE id = :recordId
        """,
    )
    suspend fun updateDetails(
        recordId: String,
        floor: String,
        zone: String,
        space: String,
        nearby: String,
    )

    @Query("UPDATE parking_records SET status = :status WHERE id = :recordId")
    suspend fun updateStatus(recordId: String, status: String)

    @Query("UPDATE parking_records SET expiresAt = :expiresAt WHERE id = :recordId")
    suspend fun updateExpiry(recordId: String, expiresAt: Long)

    @Query("DELETE FROM parking_photos WHERE recordId = :recordId")
    suspend fun deletePhotosFor(recordId: String)

    @Query("DELETE FROM parking_records WHERE id = :recordId")
    suspend fun deleteRecord(recordId: String)

    @Query("SELECT COUNT(*) FROM parking_records")
    suspend fun countRecords(): Int
}

@Database(
    entities = [ParkingRecordEntity::class, ParkingPhotoEntity::class],
    version = 1,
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
                ).build().also { instance = it }
            }
    }
}
