package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccessibilityMode
import com.example.model.AppLanguage
import com.example.model.CameraAiMode
import com.example.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "raahsaathi_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val ACCESSIBILITY_MODE = stringPreferencesKey("accessibility_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val CAMERA_AI_MODE = stringPreferencesKey("camera_ai_mode")
        val CAMERA_UPLOAD_CONSENT = booleanPreferencesKey("camera_upload_consent")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val LARGE_TEXT = booleanPreferencesKey("large_text")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val MAP_ZOOM_DEFAULT = intPreferencesKey("map_zoom_default")
        val HOME_NAME = stringPreferencesKey("home_name")
        val HOME_LAT = doublePreferencesKey("home_lat")
        val HOME_LNG = doublePreferencesKey("home_lng")
        val EMERGENCY_NAME = stringPreferencesKey("emergency_name")
        val EMERGENCY_PHONE = stringPreferencesKey("emergency_phone")
        val EMERGENCY_RELATION = stringPreferencesKey("emergency_relation")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            accessibilityMode = prefs[Keys.ACCESSIBILITY_MODE]
                ?.let { runCatching { AccessibilityMode.valueOf(it) }.getOrNull() }
                ?: AccessibilityMode.STANDARD,
            language = prefs[Keys.LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ENGLISH,
            voiceSpeed = (prefs[Keys.VOICE_SPEED] ?: 1.0f).coerceIn(0.6f, 1.8f),
            voiceVolume = (prefs[Keys.VOICE_VOLUME] ?: 1.0f).coerceIn(0.2f, 1.0f),
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            cameraAiMode = prefs[Keys.CAMERA_AI_MODE]
                ?.let { runCatching { CameraAiMode.valueOf(it) }.getOrNull() }
                ?: CameraAiMode.DEMO,
            cameraUploadConsentGranted = prefs[Keys.CAMERA_UPLOAD_CONSENT] ?: false,
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            largeText = prefs[Keys.LARGE_TEXT] ?: false,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            mapZoomDefault = (prefs[Keys.MAP_ZOOM_DEFAULT] ?: 16).coerceIn(13, 18),
            savedHomeName = prefs[Keys.HOME_NAME] ?: "",
            savedHomeLat = prefs[Keys.HOME_LAT],
            savedHomeLng = prefs[Keys.HOME_LNG],
            emergencyContactName = prefs[Keys.EMERGENCY_NAME] ?: "",
            emergencyContactPhone = prefs[Keys.EMERGENCY_PHONE] ?: "",
            emergencyContactRelation = prefs[Keys.EMERGENCY_RELATION] ?: ""
        )
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = UserSettings(
                onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
                accessibilityMode = prefs[Keys.ACCESSIBILITY_MODE]
                    ?.let { runCatching { AccessibilityMode.valueOf(it) }.getOrNull() }
                    ?: AccessibilityMode.STANDARD,
                language = prefs[Keys.LANGUAGE]
                    ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                    ?: AppLanguage.ENGLISH,
                voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
                voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
                vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
                cameraAiMode = prefs[Keys.CAMERA_AI_MODE]
                    ?.let { runCatching { CameraAiMode.valueOf(it) }.getOrNull() }
                    ?: CameraAiMode.DEMO,
                cameraUploadConsentGranted = prefs[Keys.CAMERA_UPLOAD_CONSENT] ?: false,
                highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
                largeText = prefs[Keys.LARGE_TEXT] ?: false,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                mapZoomDefault = prefs[Keys.MAP_ZOOM_DEFAULT] ?: 16,
                savedHomeName = prefs[Keys.HOME_NAME] ?: "",
                savedHomeLat = prefs[Keys.HOME_LAT],
                savedHomeLng = prefs[Keys.HOME_LNG],
                emergencyContactName = prefs[Keys.EMERGENCY_NAME] ?: "",
                emergencyContactPhone = prefs[Keys.EMERGENCY_PHONE] ?: "",
                emergencyContactRelation = prefs[Keys.EMERGENCY_RELATION] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.ONBOARDING_DONE] = updated.onboardingCompleted
            prefs[Keys.ACCESSIBILITY_MODE] = updated.accessibilityMode.name
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.VOICE_SPEED] = updated.voiceSpeed.coerceIn(0.6f, 1.8f)
            prefs[Keys.VOICE_VOLUME] = updated.voiceVolume.coerceIn(0.2f, 1.0f)
            prefs[Keys.VIBRATION_ENABLED] = updated.vibrationEnabled
            prefs[Keys.CAMERA_AI_MODE] = updated.cameraAiMode.name
            prefs[Keys.CAMERA_UPLOAD_CONSENT] = updated.cameraUploadConsentGranted
            prefs[Keys.HIGH_CONTRAST] = updated.highContrast
            prefs[Keys.LARGE_TEXT] = updated.largeText
            prefs[Keys.REDUCED_MOTION] = updated.reducedMotion
            prefs[Keys.MAP_ZOOM_DEFAULT] = updated.mapZoomDefault.coerceIn(13, 18)
            prefs[Keys.HOME_NAME] = updated.savedHomeName
            if (updated.savedHomeLat != null && updated.savedHomeLng != null) {
                prefs[Keys.HOME_LAT] = updated.savedHomeLat
                prefs[Keys.HOME_LNG] = updated.savedHomeLng
            } else {
                prefs.remove(Keys.HOME_LAT)
                prefs.remove(Keys.HOME_LNG)
            }
            prefs[Keys.EMERGENCY_NAME] = updated.emergencyContactName
            prefs[Keys.EMERGENCY_PHONE] = updated.emergencyContactPhone
            prefs[Keys.EMERGENCY_RELATION] = updated.emergencyContactRelation
        }
    }

    suspend fun clearAll() {
        context.settingsDataStore.edit { it.clear() }
    }
}
