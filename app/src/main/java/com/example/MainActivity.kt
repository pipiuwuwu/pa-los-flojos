package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RodPreset
import com.example.service.OverlayControllerService
import com.example.ui.MainViewModel
import com.example.ui.screens.CalibrationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.AutoPulsoTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val requestVisionOnLaunch = intent?.getBooleanExtra(OverlayControllerService.EXTRA_REQUEST_VISION, false) == true
        setContent {
            AutoPulsoTheme {
                AutoPulsoApp(
                    viewModel = viewModel,
                    requestVisionOnLaunch = requestVisionOnLaunch
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(OverlayControllerService.EXTRA_REQUEST_VISION, false)) {
            setContent {
                AutoPulsoTheme {
                    AutoPulsoApp(viewModel = viewModel, requestVisionOnLaunch = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoPulsoApp(
    viewModel: MainViewModel,
    requestVisionOnLaunch: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val config by viewModel.config.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()

    // Refresh permissions whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVisionTokenGranted(result.resultCode, result.data)
        }
    }

    LaunchedEffect(requestVisionOnLaunch) {
        if (requestVisionOnLaunch && !permissions.visionEnabled) {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
        }
    }

    // Handle back from Calibration tab back to Dashboard
    BackHandler(enabled = selectedTab != 0) {
        viewModel.selectTab(0)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "AutoPulso · Hoja de Nates",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { viewModel.selectTab(0) },
                            modifier = Modifier.testTag("nav_dashboard"),
                            icon = {
                                Icon(
                                    if (selectedTab == 0) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                                    contentDescription = "Control"
                                )
                            },
                            label = { Text("Control") }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { viewModel.selectTab(1) },
                            modifier = Modifier.testTag("nav_calibration"),
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.Tune else Icons.Outlined.Tune,
                                    contentDescription = "Calibración"
                                )
                            },
                            label = { Text("Calibración") }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = selectedTab == 0,
                            onClick = { viewModel.selectTab(0) },
                            modifier = Modifier.testTag("rail_dashboard"),
                            icon = {
                                Icon(
                                    if (selectedTab == 0) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                                    contentDescription = "Control"
                                )
                            },
                            label = { Text("Control") }
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = { viewModel.selectTab(1) },
                            modifier = Modifier.testTag("rail_calibration"),
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.Tune else Icons.Outlined.Tune,
                                    contentDescription = "Calibración"
                                )
                            },
                            label = { Text("Calibración") }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> DashboardScreen(
                        config = config,
                        telemetry = telemetry,
                        permissions = permissions,
                        onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                        onOpenAppInfoSettings = viewModel::openAppInfoSettings,
                        onOpenOverlaySettings = viewModel::openOverlaySettings,
                        onRequestNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onRequestVisionCapture = {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                        },
                        onLaunchOverlay = viewModel::launchFloatingOverlay,
                        onOpenCalibrationOverlay = viewModel::openOnScreenCalibration,
                        onToggleMacro = viewModel::toggleMacroFromApp,
                        onStopOverlay = viewModel::stopOverlayService,
                        onSelectMode = viewModel::selectMode,
                        onSelectPreset = viewModel::applyPreset,
                        onUpdateConfig = viewModel::updateConfig
                    )
                    1 -> CalibrationScreen(
                        config = config,
                        onUpdateConfig = viewModel::updateConfig,
                        onResetNatesBlade = { viewModel.applyPreset(RodPreset.NATES_BLADE) },
                        onOpenCalibrationOverlay = viewModel::openOnScreenCalibration
                    )
                }
            }
        }
    }
}
