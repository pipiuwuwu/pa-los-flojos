package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AutomationMode
import com.example.data.ConfigRepository
import com.example.data.MacroConfig
import com.example.data.MacroTelemetry
import com.example.data.RodPreset
import com.example.service.AutoTouchAccessibilityService
import com.example.service.MediaProjectionTokenStore
import com.example.service.OverlayControllerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionSnapshot(
    val accessibilityEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val visionEnabled: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ConfigRepository(application.applicationContext)

    val config: StateFlow<MacroConfig> = repository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MacroConfig())

    val telemetry: StateFlow<MacroTelemetry> = OverlayControllerService.telemetry

    val accessibilityConnected: StateFlow<Boolean> = AutoTouchAccessibilityService.isConnected
    val visionTokenReady: StateFlow<Boolean> = MediaProjectionTokenStore.hasPermission

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    init {
        refreshPermissions()
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index.coerceIn(0, 1)
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        val overlayOk = Settings.canDrawOverlays(ctx)
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accOk = AutoTouchAccessibilityService.isConnected.value || isAccessibilityEnabledInSettings()
        val visionOk = MediaProjectionTokenStore.hasPermission.value

        _permissions.value = PermissionSnapshot(
            accessibilityEnabled = accOk,
            overlayEnabled = overlayOk,
            notificationsEnabled = notifOk,
            visionEnabled = visionOk
        )
    }

    private fun isAccessibilityEnabledInSettings(): Boolean {
        val ctx = getApplication<Application>()
        val expectedComponent = "${ctx.packageName}/${AutoTouchAccessibilityService::class.java.name}"
        val expectedShort = "${ctx.packageName}/.service.AutoTouchAccessibilityService"
        val enabledServices = Settings.Secure.getString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(expectedComponent, ignoreCase = true) ||
            enabledServices.contains(expectedShort, ignoreCase = true)
    }

    fun updateConfig(transform: (MacroConfig) -> MacroConfig) {
        viewModelScope.launch {
            val updated = transform(config.value)
            repository.saveConfig(updated)
        }
    }

    fun selectMode(mode: AutomationMode) {
        updateConfig { it.copy(mode = mode) }
    }

    fun applyPreset(preset: RodPreset) {
        viewModelScope.launch {
            repository.applyPreset(preset, config.value)
        }
    }

    fun launchFloatingOverlay() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) {
            openOverlaySettings()
            return
        }
        OverlayControllerService.startOverlay(ctx, OverlayControllerService.ACTION_SHOW_OVERLAY)
    }

    fun openOnScreenCalibration() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) {
            openOverlaySettings()
            return
        }
        OverlayControllerService.startOverlay(ctx, OverlayControllerService.ACTION_OPEN_CALIBRATION)
    }

    fun toggleMacroFromApp() {
        val ctx = getApplication<Application>()
        if (!Settings.canDrawOverlays(ctx)) {
            openOverlaySettings()
            return
        }
        OverlayControllerService.startOverlay(ctx, OverlayControllerService.ACTION_TOGGLE_MACRO)
    }

    fun stopOverlayService() {
        val ctx = getApplication<Application>()
        OverlayControllerService.startOverlay(ctx, OverlayControllerService.ACTION_STOP_SERVICE)
    }

    fun onVisionTokenGranted(resultCode: Int, data: Intent?) {
        MediaProjectionTokenStore.setToken(resultCode, data)
        refreshPermissions()
        val ctx = getApplication<Application>()
        if (Settings.canDrawOverlays(ctx)) {
            OverlayControllerService.startOverlay(ctx, OverlayControllerService.ACTION_ENABLE_VISION)
        }
    }

    fun openAccessibilitySettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    fun openOverlaySettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${ctx.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    fun openAppInfoSettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${ctx.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}
