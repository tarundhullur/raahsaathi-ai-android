package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.ObstacleCategory
import com.example.model.ObstacleReport
import com.example.model.PlaceItem
import com.example.model.ReportStatus

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val category: String,
    val isSaved: Boolean,
    val lastVisitedMillis: Long
) {
    fun toModel(): PlaceItem = PlaceItem(
        id = id,
        name = name,
        address = address,
        latitude = latitude,
        longitude = longitude,
        category = category,
        isSaved = isSaved,
        lastVisitedMillis = lastVisitedMillis
    )

    companion object {
        fun fromModel(item: PlaceItem): PlaceEntity = PlaceEntity(
            id = item.id,
            name = item.name,
            address = item.address,
            latitude = item.latitude,
            longitude = item.longitude,
            category = item.category,
            isSaved = item.isSaved,
            lastVisitedMillis = item.lastVisitedMillis
        )
    }
}

@Entity(tableName = "obstacle_reports")
data class ObstacleReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryName: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val description: String,
    val photoUri: String?,
    val statusName: String
) {
    fun toModel(): ObstacleReport = ObstacleReport(
        id = id,
        category = runCatching { ObstacleCategory.valueOf(categoryName) }
            .getOrDefault(ObstacleCategory.OTHER),
        latitude = latitude,
        longitude = longitude,
        timestampMillis = timestampMillis,
        description = description,
        photoUri = photoUri,
        status = runCatching { ReportStatus.valueOf(statusName) }
            .getOrDefault(ReportStatus.REPORTED_UNVERIFIED)
    )

    companion object {
        fun fromModel(report: ObstacleReport): ObstacleReportEntity = ObstacleReportEntity(
            id = report.id,
            categoryName = report.category.name,
            latitude = report.latitude,
            longitude = report.longitude,
            timestampMillis = report.timestampMillis,
            description = report.description,
            photoUri = report.photoUri,
            statusName = report.status.name
        )
    }
}
