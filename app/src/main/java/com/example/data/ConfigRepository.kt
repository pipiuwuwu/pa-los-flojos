package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "autopulso_prefs")

class ConfigRepository(private val context: Context) {

    private object Keys {
        val MODE = stringPreferencesKey("mode")
        val PRESET = stringPreferencesKey("preset")
        val AUTO_LOOP = booleanPreferencesKey("auto_loop")
        val USE_VISION = booleanPreferencesKey("use_vision")
        val SHOW_TOUCH_DOTS = booleanPreferencesKey("show_touch_dots")

        val CAST_X = floatPreferencesKey("cast_x")
        val CAST_Y = floatPreferencesKey("cast_y")
        val SHAKE1_X = floatPreferencesKey("shake1_x")
        val SHAKE1_Y = floatPreferencesKey("shake1_y")
        val SHAKE2_X = floatPreferencesKey("shake2_x")
        val SHAKE2_Y = floatPreferencesKey("shake2_y")
        val SHAKE3_X = floatPreferencesKey("shake3_x")
        val SHAKE3_Y = floatPreferencesKey("shake3_y")
        val REEL_X = floatPreferencesKey("reel_x")
        val REEL_Y = floatPreferencesKey("reel_y")

        val ROI_LEFT = floatPreferencesKey("roi_left")
        val ROI_TOP = floatPreferencesKey("roi_top")
        val ROI_RIGHT = floatPreferencesKey("roi_right")
        val ROI_BOTTOM = floatPreferencesKey("roi_bottom")

        val CAST_ROI_LEFT = floatPreferencesKey("cast_roi_left")
        val CAST_ROI_TOP = floatPreferencesKey("cast_roi_top")
        val CAST_ROI_RIGHT = floatPreferencesKey("cast_roi_right")
        val CAST_ROI_BOTTOM = floatPreferencesKey("cast_roi_bottom")

        val CAST_HOLD_MS = intPreferencesKey("cast_hold_ms")
        val POST_CAST_WAIT_MS = intPreferencesKey("post_cast_wait_ms")
        val SHAKE_TAP_COUNT = intPreferencesKey("shake_tap_count")
        val SHAKE_INTERVAL_MS = intPreferencesKey("shake_interval_ms")
        val PULSE_ON_MS = intPreferencesKey("pulse_on_ms")
        val PULSE_OFF_MS = intPreferencesKey("pulse_off_ms")
        val REEL_MAX_DURATION_MS = intPreferencesKey("reel_max_duration_ms")
        val HUMAN_TIME_JITTER_MS = intPreferencesKey("human_time_jitter_ms")
        val HUMAN_SPATIAL_JITTER_PX = intPreferencesKey("human_spatial_jitter_px")
        val VISION_DEADZONE = floatPreferencesKey("vision_deadzone")
    }

    val configFlow: Flow<MacroConfig> = context.dataStore.data.map { prefs ->
        val defaults = MacroConfig()
        MacroConfig(
            mode = prefs[Keys.MODE]?.let { runCatching { AutomationMode.valueOf(it) }.getOrNull() } ?: defaults.mode,
            preset = prefs[Keys.PRESET]?.let { runCatching { RodPreset.valueOf(it) }.getOrNull() } ?: defaults.preset,
            autoLoop = prefs[Keys.AUTO_LOOP] ?: defaults.autoLoop,
            useVisionTracking = prefs[Keys.USE_VISION] ?: defaults.useVisionTracking,
            showTouchDots = prefs[Keys.SHOW_TOUCH_DOTS] ?: defaults.showTouchDots,
            castPoint = NormalizedPoint(
                prefs[Keys.CAST_X] ?: defaults.castPoint.x,
                prefs[Keys.CAST_Y] ?: defaults.castPoint.y
            ).clamped(),
            shakePoint1 = NormalizedPoint(
                prefs[Keys.SHAKE1_X] ?: defaults.shakePoint1.x,
                prefs[Keys.SHAKE1_Y] ?: defaults.shakePoint1.y
            ).clamped(),
            shakePoint2 = NormalizedPoint(
                prefs[Keys.SHAKE2_X] ?: defaults.shakePoint2.x,
                prefs[Keys.SHAKE2_Y] ?: defaults.shakePoint2.y
            ).clamped(),
            shakePoint3 = NormalizedPoint(
                prefs[Keys.SHAKE3_X] ?: defaults.shakePoint3.x,
                prefs[Keys.SHAKE3_Y] ?: defaults.shakePoint3.y
            ).clamped(),
            reelTapPoint = NormalizedPoint(
                prefs[Keys.REEL_X] ?: defaults.reelTapPoint.x,
                prefs[Keys.REEL_Y] ?: defaults.reelTapPoint.y
            ).clamped(),
            fishBarRoi = NormalizedRect(
                left = prefs[Keys.ROI_LEFT] ?: defaults.fishBarRoi.left,
                top = prefs[Keys.ROI_TOP] ?: defaults.fishBarRoi.top,
                right = prefs[Keys.ROI_RIGHT] ?: defaults.fishBarRoi.right,
                bottom = prefs[Keys.ROI_BOTTOM] ?: defaults.fishBarRoi.bottom
            ).clamped(),
            castButtonRoi = NormalizedRect(
                left = prefs[Keys.CAST_ROI_LEFT] ?: defaults.castButtonRoi.left,
                top = prefs[Keys.CAST_ROI_TOP] ?: defaults.castButtonRoi.top,
                right = prefs[Keys.CAST_ROI_RIGHT] ?: defaults.castButtonRoi.right,
                bottom = prefs[Keys.CAST_ROI_BOTTOM] ?: defaults.castButtonRoi.bottom
            ).clamped(),
            castHoldMs = prefs[Keys.CAST_HOLD_MS] ?: defaults.castHoldMs,
            postCastWaitMs = prefs[Keys.POST_CAST_WAIT_MS] ?: defaults.postCastWaitMs,
            shakeTapCount = prefs[Keys.SHAKE_TAP_COUNT] ?: defaults.shakeTapCount,
            shakeIntervalMs = prefs[Keys.SHAKE_INTERVAL_MS] ?: defaults.shakeIntervalMs,
            pulseOnMs = prefs[Keys.PULSE_ON_MS] ?: defaults.pulseOnMs,
            pulseOffMs = prefs[Keys.PULSE_OFF_MS] ?: defaults.pulseOffMs,
            reelMaxDurationMs = prefs[Keys.REEL_MAX_DURATION_MS] ?: defaults.reelMaxDurationMs,
            humanTimeJitterMs = prefs[Keys.HUMAN_TIME_JITTER_MS] ?: defaults.humanTimeJitterMs,
            humanSpatialJitterPx = prefs[Keys.HUMAN_SPATIAL_JITTER_PX] ?: defaults.humanSpatialJitterPx,
            visionDeadzone = prefs[Keys.VISION_DEADZONE] ?: defaults.visionDeadzone
        )
    }

    suspend fun saveConfig(config: MacroConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MODE] = config.mode.name
            prefs[Keys.PRESET] = config.preset.name
            prefs[Keys.AUTO_LOOP] = config.autoLoop
            prefs[Keys.USE_VISION] = config.useVisionTracking
            prefs[Keys.SHOW_TOUCH_DOTS] = config.showTouchDots

            prefs[Keys.CAST_X] = config.castPoint.x
            prefs[Keys.CAST_Y] = config.castPoint.y
            prefs[Keys.SHAKE1_X] = config.shakePoint1.x
            prefs[Keys.SHAKE1_Y] = config.shakePoint1.y
            prefs[Keys.SHAKE2_X] = config.shakePoint2.x
            prefs[Keys.SHAKE2_Y] = config.shakePoint2.y
            prefs[Keys.SHAKE3_X] = config.shakePoint3.x
            prefs[Keys.SHAKE3_Y] = config.shakePoint3.y
            prefs[Keys.REEL_X] = config.reelTapPoint.x
            prefs[Keys.REEL_Y] = config.reelTapPoint.y

            prefs[Keys.ROI_LEFT] = config.fishBarRoi.left
            prefs[Keys.ROI_TOP] = config.fishBarRoi.top
            prefs[Keys.ROI_RIGHT] = config.fishBarRoi.right
            prefs[Keys.ROI_BOTTOM] = config.fishBarRoi.bottom

            prefs[Keys.CAST_ROI_LEFT] = config.castButtonRoi.left
            prefs[Keys.CAST_ROI_TOP] = config.castButtonRoi.top
            prefs[Keys.CAST_ROI_RIGHT] = config.castButtonRoi.right
            prefs[Keys.CAST_ROI_BOTTOM] = config.castButtonRoi.bottom

            prefs[Keys.CAST_HOLD_MS] = config.castHoldMs
            prefs[Keys.POST_CAST_WAIT_MS] = config.postCastWaitMs
            prefs[Keys.SHAKE_TAP_COUNT] = config.shakeTapCount
            prefs[Keys.SHAKE_INTERVAL_MS] = config.shakeIntervalMs
            prefs[Keys.PULSE_ON_MS] = config.pulseOnMs
            prefs[Keys.PULSE_OFF_MS] = config.pulseOffMs
            prefs[Keys.REEL_MAX_DURATION_MS] = config.reelMaxDurationMs
            prefs[Keys.HUMAN_TIME_JITTER_MS] = config.humanTimeJitterMs
            prefs[Keys.HUMAN_SPATIAL_JITTER_PX] = config.humanSpatialJitterPx
            prefs[Keys.VISION_DEADZONE] = config.visionDeadzone
        }
    }

    suspend fun applyPreset(preset: RodPreset, current: MacroConfig): MacroConfig {
        val updated = when (preset) {
            RodPreset.NATES_BLADE -> current.copy(
                preset = preset,
                castHoldMs = 680,
                postCastWaitMs = 1100,
                shakeTapCount = 12,
                shakeIntervalMs = 145,
                pulseOnMs = 44,
                pulseOffMs = 44,
                visionDeadzone = 0.045f,
                humanTimeJitterMs = 9,
                humanSpatialJitterPx = 5
            )
            RodPreset.FAST_PULSE -> current.copy(
                preset = preset,
                castHoldMs = 560,
                postCastWaitMs = 950,
                shakeTapCount = 14,
                shakeIntervalMs = 115,
                pulseOnMs = 36,
                pulseOffMs = 36,
                visionDeadzone = 0.035f,
                humanTimeJitterMs = 7,
                humanSpatialJitterPx = 4
            )
            RodPreset.CUSTOM -> current.copy(preset = preset)
        }
        saveConfig(updated)
        return updated
    }
}
