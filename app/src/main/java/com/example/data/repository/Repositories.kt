package com.example.data.repository

import com.example.data.local.ObstacleReportDao
import com.example.data.local.ObstacleReportEntity
import com.example.data.local.PlaceDao
import com.example.data.local.PlaceEntity
import com.example.model.ObstacleReport
import com.example.model.PlaceItem
import com.example.model.ReportStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Modular local-first repository interfaces designed so cloud backends
 * (e.g. Firebase Firestore or Supabase) can be plugged in later without changing ViewModels or UI.
 */
interface PlaceRepository {
    val savedPlaces: Flow<List<PlaceItem>>
    val recentPlaces: Flow<List<PlaceItem>>
    suspend fun recordRecent(place: PlaceItem)
    suspend fun toggleSaved(place: PlaceItem): Boolean
    suspend fun deletePlace(id: String)
    suspend fun clearAll()
}

interface ObstacleReportRepository {
    val reports: Flow<List<ObstacleReport>>
    suspend fun submitReport(report: ObstacleReport): Long
    suspend fun updateStatus(id: Long, status: ReportStatus)
    suspend fun deleteReport(id: Long)
    suspend fun clearAll()
}

class LocalPlaceRepository(private val placeDao: PlaceDao) : PlaceRepository {
    override val savedPlaces: Flow<List<PlaceItem>> =
        placeDao.getSavedPlaces().map { list -> list.map { it.toModel() } }

    override val recentPlaces: Flow<List<PlaceItem>> =
        placeDao.getRecentPlaces().map { list -> list.map { it.toModel() } }

    override suspend fun recordRecent(place: PlaceItem) {
        val existing = placeDao.getById(place.id)
        val merged = place.copy(
            isSaved = existing?.isSaved ?: place.isSaved,
            lastVisitedMillis = System.currentTimeMillis()
        )
        placeDao.upsert(PlaceEntity.fromModel(merged))
    }

    override suspend fun toggleSaved(place: PlaceItem): Boolean {
        val existing = placeDao.getById(place.id)
        val nextSaved = !(existing?.isSaved ?: place.isSaved)
        placeDao.upsert(
            PlaceEntity.fromModel(
                place.copy(
                    isSaved = nextSaved,
                    lastVisitedMillis = System.currentTimeMillis()
                )
            )
        )
        return nextSaved
    }

    override suspend fun deletePlace(id: String) = placeDao.deleteById(id)

    override suspend fun clearAll() = placeDao.clearAll()
}

class LocalObstacleReportRepository(
    private val dao: ObstacleReportDao
) : ObstacleReportRepository {
    override val reports: Flow<List<ObstacleReport>> =
        dao.getAllReports().map { list -> list.map { it.toModel() } }

    override suspend fun submitReport(report: ObstacleReport): Long {
        // Never auto-verify user-submitted reports
        val unverified = report.copy(status = ReportStatus.REPORTED_UNVERIFIED)
        return dao.insert(ObstacleReportEntity.fromModel(unverified))
    }

    override suspend fun updateStatus(id: Long, status: ReportStatus) {
        dao.updateStatus(id, status.name)
    }

    override suspend fun deleteReport(id: Long) = dao.deleteById(id)

    override suspend fun clearAll() = dao.clearAll()
}
