package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.AccessibilityMode
import com.example.model.AppLanguage
import com.example.model.ObstacleCategory
import com.example.model.ObstacleReport
import com.example.model.PlaceItem
import com.example.model.ReportStatus
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

const val BOOTSTRAPPED_ADMIN_EMAIL = "sakrammahullur12@gmail.com"

enum class UserRole(val firestoreValue: String, val label: String) {
    MEMBER("member", "Member"),
    ADMIN("admin", "Admin");

    companion object {
        fun fromFirestore(value: String?): UserRole =
            if (value.equals("admin", ignoreCase = true)) ADMIN else MEMBER
    }
}

data class AuthenticatedProfile(
    val userId: String,
    val displayName: String,
    val email: String,
    val emailVerified: Boolean,
    val photoUrl: String? = null,
    val role: UserRole = UserRole.MEMBER,
    val accessibilityMode: AccessibilityMode = AccessibilityMode.STANDARD,
    val language: AppLanguage = AppLanguage.ENGLISH
) {
    val isAdmin: Boolean get() = role == UserRole.ADMIN
}

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val role: String = "member",
    val accessibilityMode: String = AccessibilityMode.STANDARD.name,
    val language: String = AppLanguage.ENGLISH.displayName,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPlaceDoc(
    val userId: String = "",
    val name: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val category: String = "Place",
    val saved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudObstacleReportDoc(
    val userId: String = "",
    val reporterName: String = "",
    val category: String = ObstacleCategory.OTHER.name,
    val description: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val status: String = ReportStatus.REPORTED_UNVERIFIED.name,
    val visibility: String = "community",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class RaahSaathiFirestoreRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun userDocRef(userId: String) = db.collection("users").document(userId)
    private fun placesCollection(userId: String) = userDocRef(userId).collection("places")
    private fun reportsCollection() = db.collection("obstacle_reports")

    private fun isBootstrappedAdmin(user: FirebaseUser): Boolean =
        user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified

    suspend fun ensureUserProfile(
        user: FirebaseUser,
        accessibilityMode: AccessibilityMode,
        language: AppLanguage
    ): Result<AuthenticatedProfile> {
        val path = "users/${user.uid}"
        val safeName = user.displayName?.trim().takeIf { !it.isNullOrBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "RaahSaathi Pedestrian"
        val email = user.email?.trim().orEmpty()
        val photoUrl = user.photoUrl?.toString()?.take(500)

        return try {
            val ref = userDocRef(user.uid)
            val snap = ref.get().await()
            val adminEligible = isBootstrappedAdmin(user) || runCatching {
                db.collection("admins").document(user.uid).get().await().exists()
            }.getOrDefault(false)

            if (!snap.exists()) {
                val roleValue = if (adminEligible) UserRole.ADMIN.firestoreValue else UserRole.MEMBER.firestoreValue
                val payload = mutableMapOf<String, Any>(
                    "userId" to user.uid,
                    "displayName" to safeName.take(120),
                    "role" to roleValue,
                    "accessibilityMode" to accessibilityMode.name,
                    "language" to language.displayName.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email.isNotEmpty()) payload["email"] = email.take(254)
                if (!photoUrl.isNullOrBlank()) payload["photoUrl"] = photoUrl

                ref.set(payload).await()
                Result.success(
                    AuthenticatedProfile(
                        userId = user.uid,
                        displayName = safeName.take(120),
                        email = email,
                        emailVerified = user.isEmailVerified,
                        photoUrl = photoUrl,
                        role = UserRole.fromFirestore(roleValue),
                        accessibilityMode = accessibilityMode,
                        language = language
                    )
                )
            } else {
                val existing = snap.toObject(UserProfileDoc::class.java)
                val existingRole = UserRole.fromFirestore(existing?.role)
                val effectiveRole = if (adminEligible) UserRole.ADMIN else existingRole

                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email.isNotEmpty()) updates["email"] = email.take(254)
                if (!photoUrl.isNullOrBlank()) updates["photoUrl"] = photoUrl
                if (adminEligible && existingRole != UserRole.ADMIN) {
                    updates["role"] = UserRole.ADMIN.firestoreValue
                }
                ref.update(updates).await()

                val parsedMode = runCatching {
                    AccessibilityMode.valueOf(existing?.accessibilityMode ?: accessibilityMode.name)
                }.getOrDefault(accessibilityMode)
                val parsedLang = if (existing?.language.equals(AppLanguage.HINDI.displayName, ignoreCase = true)) {
                    AppLanguage.HINDI
                } else {
                    AppLanguage.ENGLISH
                }

                Result.success(
                    AuthenticatedProfile(
                        userId = user.uid,
                        displayName = safeName.take(120),
                        email = email.ifBlank { existing?.email.orEmpty() },
                        emailVerified = user.isEmailVerified,
                        photoUrl = photoUrl ?: existing?.photoUrl,
                        role = effectiveRole,
                        accessibilityMode = parsedMode,
                        language = parsedLang
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    fun observeUserProfile(user: FirebaseUser): Flow<AuthenticatedProfile?> {
        val path = "users/${user.uid}"
        val adminEmailMatch = isBootstrappedAdmin(user)
        return userDocRef(user.uid).snapshots()
            .map { snap ->
                if (!snap.exists()) return@map null
                val doc = snap.toObject(UserProfileDoc::class.java) ?: return@map null
                val role = if (adminEmailMatch) UserRole.ADMIN else UserRole.fromFirestore(doc.role)
                val mode = runCatching { AccessibilityMode.valueOf(doc.accessibilityMode) }
                    .getOrDefault(AccessibilityMode.STANDARD)
                val lang = if (doc.language.equals(AppLanguage.HINDI.displayName, ignoreCase = true)) {
                    AppLanguage.HINDI
                } else {
                    AppLanguage.ENGLISH
                }
                AuthenticatedProfile(
                    userId = doc.userId.ifBlank { user.uid },
                    displayName = doc.displayName.ifBlank { user.displayName ?: "RaahSaathi Pedestrian" },
                    email = doc.email.ifBlank { user.email.orEmpty() },
                    emailVerified = user.isEmailVerified,
                    photoUrl = doc.photoUrl ?: user.photoUrl?.toString(),
                    role = role,
                    accessibilityMode = mode,
                    language = lang
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, path)
            }
    }

    suspend fun updateUserPreferences(
        userId: String,
        accessibilityMode: AccessibilityMode,
        language: AppLanguage
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            userDocRef(userId).update(
                mapOf(
                    "accessibilityMode" to accessibilityMode.name,
                    "language" to language.displayName.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    // --- Private User Places (/users/{userId}/places/{placeId}) ---

    fun observePlaces(userId: String): Flow<List<PlaceItem>> {
        val path = "users/$userId/places"
        return placesCollection(userId)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val data = doc.toObject(CloudPlaceDoc::class.java) ?: return@mapNotNull null
                    val ts = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: System.currentTimeMillis()
                    PlaceItem(
                        id = doc.id,
                        name = data.name,
                        address = data.address,
                        latitude = data.latitude,
                        longitude = data.longitude,
                        category = data.category,
                        isSaved = data.saved,
                        lastVisitedMillis = ts
                    )
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
            }
    }

    suspend fun upsertPlace(userId: String, place: PlaceItem, saved: Boolean): Result<Unit> {
        val safeDocId = sanitizeDocId(place.id)
        val path = "users/$userId/places/$safeDocId"
        return try {
            val ref = placesCollection(userId).document(safeDocId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to place.name.trim().ifEmpty { "Destination" }.take(160),
                        "address" to place.address.trim().take(300),
                        "latitude" to place.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to place.longitude.coerceIn(-180.0, 180.0),
                        "category" to place.category.trim().ifEmpty { "Place" }.take(48),
                        "saved" to saved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to userId,
                        "name" to place.name.trim().ifEmpty { "Destination" }.take(160),
                        "address" to place.address.trim().take(300),
                        "latitude" to place.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to place.longitude.coerceIn(-180.0, 180.0),
                        "category" to place.category.trim().ifEmpty { "Place" }.take(48),
                        "saved" to saved,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    suspend fun deletePlace(userId: String, placeId: String): Result<Unit> {
        val safeDocId = sanitizeDocId(placeId)
        val path = "users/$userId/places/$safeDocId"
        return try {
            placesCollection(userId).document(safeDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.DELETE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    // --- Community Obstacle Reports (/obstacle_reports/{reportId}) ---

    fun observeCommunityReports(): Flow<List<ObstacleReport>> {
        val path = "obstacle_reports"
        return reportsCollection()
            .whereEqualTo("visibility", "community")
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val data = doc.toObject(CloudObstacleReportDoc::class.java) ?: return@mapNotNull null
                    val ts = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: System.currentTimeMillis()
                    val category = runCatching { ObstacleCategory.valueOf(data.category) }
                        .getOrDefault(ObstacleCategory.OTHER)
                    val status = runCatching { ReportStatus.valueOf(data.status) }
                        .getOrDefault(ReportStatus.REPORTED_UNVERIFIED)
                    ObstacleReport(
                        id = doc.id.hashCode().toLong() and 0x7fffffffL,
                        cloudId = doc.id,
                        reporterId = data.userId,
                        reporterName = data.reporterName,
                        category = category,
                        latitude = data.latitude,
                        longitude = data.longitude,
                        timestampMillis = ts,
                        description = data.description,
                        photoUri = null,
                        status = status
                    )
                }.sortedByDescending { it.timestampMillis }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
            }
    }

    suspend fun submitObstacleReport(
        userId: String,
        reporterName: String,
        category: ObstacleCategory,
        description: String,
        latitude: Double,
        longitude: Double
    ): Result<String> {
        val docId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "obstacle_reports/$docId"
        return try {
            val payload = mapOf(
                "userId" to userId,
                "reporterName" to reporterName.trim().ifEmpty { "Community Pedestrian" }.take(120),
                "category" to category.name,
                "description" to description.trim().take(600),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "status" to ReportStatus.REPORTED_UNVERIFIED.name,
                "visibility" to "community",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reportsCollection().document(docId).set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.CREATE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    suspend fun updateObstacleReportStatus(
        cloudId: String,
        status: ReportStatus
    ): Result<Unit> {
        if (cloudId.isBlank()) return Result.failure(IllegalArgumentException("Missing cloud report ID"))
        val path = "obstacle_reports/$cloudId"
        return try {
            reportsCollection().document(cloudId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    suspend fun deleteObstacleReport(cloudId: String): Result<Unit> {
        if (cloudId.isBlank()) return Result.failure(IllegalArgumentException("Missing cloud report ID"))
        val path = "obstacle_reports/$cloudId"
        return try {
            reportsCollection().document(cloudId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { handleFirestoreError(e, OperationType.DELETE, path) }
                .fold(onSuccess = { Result.failure(e) }, onFailure = { Result.failure(it) })
        }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(100)
        return cleaned.ifBlank { "place_${UUID.randomUUID().toString().take(12)}" }
    }
}
