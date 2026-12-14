package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places WHERE isSaved = 1 ORDER BY lastVisitedMillis DESC")
    fun getSavedPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places ORDER BY lastVisitedMillis DESC LIMIT 12")
    fun getRecentPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: PlaceEntity)

    @Query("UPDATE places SET isSaved = :saved WHERE id = :id")
    suspend fun setSaved(id: String, saved: Boolean)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM places")
    suspend fun clearAll()
}

@Dao
interface ObstacleReportDao {
    @Query("SELECT * FROM obstacle_reports ORDER BY timestampMillis DESC")
    fun getAllReports(): Flow<List<ObstacleReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: ObstacleReportEntity): Long

    @Query("UPDATE obstacle_reports SET statusName = :statusName WHERE id = :id")
    suspend fun updateStatus(id: Long, statusName: String)

    @Query("DELETE FROM obstacle_reports WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM obstacle_reports")
    suspend fun clearAll()
}
