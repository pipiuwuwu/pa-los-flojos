package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AutomationMode
import com.example.data.ConfigRepository
import com.example.data.MacroConfig
import com.example.data.MacroPhase
import com.example.data.MacroTelemetry
import com.example.engine.HumanTouchGenerator
import com.example.engine.ReelDecision
import com.example.engine.VisionFishAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class OverlayControllerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var repository: ConfigRepository
    private lateinit var visionManager: ScreenVisionManager

    private var currentConfig = MacroConfig()
    private var macroJob: Job? = null

    // Overlay views
    private var hudView: LinearLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var calibrationView: CalibrationCanvasView? = null
    private var touchRippleView: TouchRippleView? = null

    // HUD dynamic text views
    private var phaseTextView: TextView? = null
    private var telemetryTextView: TextView? = null
    private var playPauseBtn: TextView? = null
    private var modeChipBtn: TextView? = null
    private var calibrateBtn: TextView? = null
    private var collapseBtn: TextView? = null
    private var bodyContainer: LinearLayout? = null
    private var biasLeftBtn: TextView? = null
    private var biasCenterBtn: TextView? = null
    private var biasRightBtn: TextView? = null
    private var isCollapsed = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        repository = ConfigRepository(applicationContext)
        visionManager = ScreenVisionManager(applicationContext)

        createNotificationChannel()
        startServiceForeground(withMediaProjection = false)

        serviceScope.launch {
            repository.configFlow.collect { config ->
                currentConfig = config
                calibrationView?.updateConfig(config)
                refreshHudLabels()
            }
        }

        serviceScope.launch {
            AutoTouchAccessibilityService.touchEvents.collect { evt ->
                if (currentConfig.showTouchDots) {
                    touchRippleView?.addRipple(evt.xPx, evt.yPx, evt.durationMs)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopMacro()
                removeAllOverlays()
                visionManager.stop()
                _telemetry.update { it.copy(isOverlayVisible = false, isRunning = false, phase = MacroPhase.IDLE) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MACRO -> {
                if (_telemetry.value.isRunning) stopMacro() else startMacro()
            }
            ACTION_OPEN_CALIBRATION -> {
                showOverlaysIfPermitted()
                setCalibrationVisible(true)
            }
            ACTION_ENABLE_VISION -> {
                ensureVisionStarted()
            }
            else -> {
                showOverlaysIfPermitted()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopMacro()
        removeAllOverlays()
        visionManager.stop()
        serviceScope.cancel()
        _telemetry.update { MacroTelemetry() }
        super.onDestroy()
    }

    private fun startServiceForeground(withMediaProjection: Boolean) {
        val notification = buildNotification(_telemetry.value.phase.label)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (withMediaProjection && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        } else {
            0
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type != 0) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayControllerService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Cerrar", stopIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun showOverlaysIfPermitted() {
        if (!Settings.canDrawOverlays(this)) return
        if (touchRippleView == null) {
            val ripple = TouchRippleView(this)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            runCatching {
                windowManager.addView(ripple, params)
                touchRippleView = ripple
            }
        }
        if (hudView == null) {
            createFloatingHud()
        }
        _telemetry.update { it.copy(isOverlayVisible = true) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createFloatingHud() {
        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.argb(236, 12, 20, 34))
                cornerRadius = 16 * density
                setStroke((1.5f * density).toInt(), Color.argb(180, 0, 229, 255))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val phaseTv = TextView(this).apply {
            text = "● AutoPulso · Espera"
            setTextColor(Color.rgb(0, 229, 255))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, (10 * density).toInt(), 0)
        }
        phaseTextView = phaseTv

        val collapseTv = createMiniIconBtn("—", Color.rgb(30, 47, 74)) {
            isCollapsed = !isCollapsed
            bodyContainer?.visibility = if (isCollapsed) View.GONE else View.VISIBLE
            collapseBtn?.text = if (isCollapsed) "+" else "—"
        }
        collapseBtn = collapseTv

        val closeTv = createMiniIconBtn("✕", Color.rgb(71, 13, 26)) {
            stopMacro()
            removeAllOverlays()
            _telemetry.update { it.copy(isOverlayVisible = false) }
            stopSelf()
        }

        headerRow.addView(phaseTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(collapseTv)
        headerRow.addView(closeTv)

        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        headerRow.setOnTouchListener { _, event ->
            val lp = hudParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = initialX + (event.rawX - touchStartX).toInt()
                    lp.y = initialY + (event.rawY - touchStartY).toInt()
                    runCatching { windowManager.updateViewLayout(root, lp) }
                    true
                }
                else -> false
            }
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (8 * density).toInt(), 0, 0)
        }
        bodyContainer = body

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val playTv = createActionChip("▶ INICIAR", Color.rgb(16, 185, 129), Color.rgb(4, 24, 18)) {
            if (_telemetry.value.isRunning) stopMacro() else startMacro()
        }
        playPauseBtn = playTv

        val calTv = createActionChip("⊕ Pines", Color.rgb(30, 47, 74), Color.WHITE) {
            setCalibrationVisible(calibrationView == null)
        }
        calibrateBtn = calTv

        val modeTv = createActionChip("Detección", Color.rgb(62, 41, 0), Color.rgb(255, 210, 102)) {
            val modes = AutomationMode.entries
            val nextMode = modes[(currentConfig.mode.ordinal + 1) % modes.size]
            serviceScope.launch {
                repository.saveConfig(currentConfig.copy(mode = nextMode))
            }
        }
        modeChipBtn = modeTv

        actionsRow.addView(playTv)
        actionsRow.addView(calTv)
        actionsRow.addView(modeTv)

        val steerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        val leftTv = createActionChip("◀ Izq", Color.rgb(22, 35, 56), Color.rgb(148, 163, 184)) {
            setManualBias(-0.65f)
        }
        biasLeftBtn = leftTv

        val centerTv = createActionChip("● Medio", Color.rgb(0, 59, 71), Color.rgb(0, 229, 255)) {
            setManualBias(0f)
        }
        biasCenterBtn = centerTv

        val rightTv = createActionChip("Der ▶", Color.rgb(22, 35, 56), Color.rgb(148, 163, 184)) {
            setManualBias(0.65f)
        }
        biasRightBtn = rightTv

        steerRow.addView(leftTv)
        steerRow.addView(centerTv)
        steerRow.addView(rightTv)

        val statsTv = TextView(this).apply {
            text = "Toques: 0 · Ciclos: 0 · Visión: OFF"
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 10.5f
            setPadding(0, (6 * density).toInt(), 0, 0)
        }
        telemetryTextView = statsTv

        body.addView(actionsRow)
        body.addView(steerRow)
        body.addView(statsTv)

        root.addView(headerRow)
        root.addView(body)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (88 * density).toInt()
        }

        runCatching {
            windowManager.addView(root, lp)
            hudView = root
            hudParams = lp
            refreshHudLabels()
        }
    }

    private fun setManualBias(bias: Float) {
        currentConfig = currentConfig.copy(manualBias = bias)
        refreshHudLabels()
    }

    private fun createMiniIconBtn(label: String, bgColor: Int, onClick: () -> Unit): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 8 * density
            }
            val lp = LinearLayout.LayoutParams((28 * density).toInt(), (26 * density).toInt())
            lp.marginStart = (6 * density).toInt()
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun createActionChip(label: String, bgColor: Int, textColor: Int, onClick: () -> Unit): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 10 * density
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = (6 * density).toInt()
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun setCalibrationVisible(show: Boolean) {
        if (show) {
            if (!Settings.canDrawOverlays(this)) return
            if (calibrationView == null) {
                val cal = CalibrationCanvasView(
                    context = this,
                    initialConfig = currentConfig,
                    onConfigChanged = { updated ->
                        currentConfig = updated
                        serviceScope.launch { repository.saveConfig(updated) }
                    },
                    onCloseRequested = {
                        setCalibrationVisible(false)
                    }
                )
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                )
                runCatching {
                    windowManager.addView(cal, params)
                    calibrationView = cal
                    hudView?.let { h ->
                        hudParams?.let { p ->
                            windowManager.removeView(h)
                            windowManager.addView(h, p)
                        }
                    }
                }
            }
            _telemetry.update { it.copy(isCalibratingOverlay = true) }
        } else {
            calibrationView?.let { runCatching { windowManager.removeView(it) } }
            calibrationView = null
            _telemetry.update { it.copy(isCalibratingOverlay = false) }
        }
        refreshHudLabels()
    }

    private fun ensureVisionStarted(): Boolean {
        if (!currentConfig.useVisionTracking && currentConfig.mode != AutomationMode.FULL_VISION_AUTO) return false
        if (visionManager.isRunning) return true
        if (!MediaProjectionTokenStore.hasPermission.value) return false

        val (w, h) = getRealScreenSize()
        val dpi = resources.displayMetrics.densityDpi
        startServiceForeground(withMediaProjection = true)
        val ok = visionManager.start(w, h, dpi)
        _telemetry.update { it.copy(visionActive = ok) }
        refreshHudLabels()
        return ok
    }

    private fun startMacro() {
        val acc = AutoTouchAccessibilityService.instance
        if (acc == null) {
            _telemetry.update {
                it.copy(lastActionLabel = "Activa el Servicio de Accesibilidad en Ajustes")
            }
            refreshHudLabels()
            return
        }

        if (calibrationView != null) {
            setCalibrationVisible(false)
        }

        val wantsVision = currentConfig.useVisionTracking || currentConfig.mode == AutomationMode.FULL_VISION_AUTO
        val visionOk = if (wantsVision) ensureVisionStarted() else false

        // In 100% Visual Detection mode, require active screen capture permission
        if (currentConfig.mode == AutomationMode.FULL_VISION_AUTO && !visionOk) {
            _telemetry.update {
                it.copy(lastActionLabel = "Concede permiso de Visión de Pantalla para detectar por imagen")
            }
            refreshHudLabels()
            val promptIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_REQUEST_VISION, true)
            }
            startActivity(promptIntent)
            return
        }

        macroJob?.cancel()
        _telemetry.update {
            it.copy(
                isRunning = true,
                visionActive = visionOk,
                phase = MacroPhase.SCANNING,
                lastActionLabel = if (visionOk) "Detectando pantalla en tiempo real..." else "Iniciando ciclo..."
            )
        }
        refreshHudLabels()
        updateNotification("Ejecutando: ${currentConfig.mode.title}")

        macroJob = serviceScope.launch(Dispatchers.Default) {
            try {
                if (currentConfig.mode == AutomationMode.FULL_VISION_AUTO) {
                    runFullVisionDetectionLoop(acc)
                } else {
                    while (isActive && _telemetry.value.isRunning) {
                        val cfg = currentConfig
                        when (cfg.mode) {
                            AutomationMode.FULL_VISION_AUTO -> break
                            AutomationMode.FULL_AUTO -> {
                                runCastPhase(acc, cfg)
                                if (!isActive || !_telemetry.value.isRunning) break
                                runShakePhase(acc, cfg)
                                if (!isActive || !_telemetry.value.isRunning) break
                                runReelPhase(acc, cfg)
                            }
                            AutomationMode.SHAKE_AND_REEL -> {
                                runShakePhase(acc, cfg)
                                if (!isActive || !_telemetry.value.isRunning) break
                                runReelPhase(acc, cfg)
                            }
                            AutomationMode.REEL_ONLY -> {
                                runReelPhase(acc, cfg)
                            }
                        }

                        val nextCycle = _telemetry.value.cycleCount + 1
                        _telemetry.update {
                            it.copy(
                                cycleCount = nextCycle,
                                phase = MacroPhase.COOLDOWN,
                                lastActionLabel = "Ciclo #$nextCycle completado"
                            )
                        }
                        launch(Dispatchers.Main) { refreshHudLabels() }

                        if (!cfg.autoLoop) break
                        delay(750L)
                    }
                }
            } finally {
                _telemetry.update {
                    it.copy(
                        isRunning = false,
                        phase = MacroPhase.IDLE,
                        castButtonDetected = false,
                        shakeDetected = false,
                        barDetected = false,
                        fishDetected = false,
                        lastActionLabel = "Pausado"
                    )
                }
                launch(Dispatchers.Main) {
                    refreshHudLabels()
                    updateNotification("AutoPulso en espera")
                }
            }
        }
    }

    /**
     * 100% Event-Driven Image Detection Loop ("Todo por detección"):
     * 1) Detects Reeling Bar + Fish -> steers left/middle/right until caught.
     * 2) Detects "Sacudir" button -> taps the exact detected button.
     * 3) Detects Cast Rod button -> holds detected button to stretch & cast Nate's Blade.
     */
    private suspend fun runFullVisionDetectionLoop(acc: AutoTouchAccessibilityService) {
        val (w, h) = getRealScreenSize()
        var lastCastTimestamp = 0L
        var prevFishX = 0.5f
        var inReelingSession = false
        var missingBarFrames = 0

        while (_telemetry.value.isRunning && visionManager.isRunning) {
            val cfg = currentConfig
            val bmp = visionManager.acquireLatestBitmapCopy()
            if (bmp == null) {
                delay(30L)
                continue
            }

            val res = VisionFishAnalyzer.analyzeFrame(
                bitmap = bmp,
                roi = cfg.fishBarRoi,
                castRoi = cfg.castButtonRoi,
                scanForShake = !inReelingSession,
                scanForCast = !inReelingSession
            )
            bmp.recycle()

            // PRIORITY 1: Reeling Bar + Fish detected -> steer left / middle / right
            if (res.barDetected) {
                inReelingSession = true
                missingBarFrames = 0

                val decision = VisionFishAnalyzer.decideReelAction(
                    fishXNorm = res.fishXNorm,
                    barCenterNorm = res.barCenterNorm,
                    barWidthNorm = res.barWidthNorm,
                    prevFishXNorm = prevFishX,
                    baseOnMs = cfg.pulseOnMs,
                    baseOffMs = cfg.pulseOffMs,
                    deadzone = cfg.visionDeadzone
                )
                prevFishX = res.fishXNorm

                val dirLabel = when (decision) {
                    is ReelDecision.HoldRight -> "Barra+Pez detectados → Der ▶"
                    is ReelDecision.HoverMiddle -> "Barra+Pez detectados → ● Centro"
                    is ReelDecision.ReleaseLeft -> "Barra+Pez detectados → ◀ Izq"
                }

                _telemetry.update {
                    it.copy(
                        phase = MacroPhase.REELING,
                        barDetected = true,
                        fishDetected = res.fishDetected,
                        shakeDetected = false,
                        castButtonDetected = false,
                        barCenterNorm = res.barCenterNorm,
                        barWidthNorm = res.barWidthNorm,
                        fishXNorm = res.fishXNorm,
                        lastActionLabel = dirLabel
                    )
                }
                serviceScope.launch(Dispatchers.Main) { refreshHudLabels() }

                val pt = HumanTouchGenerator.toScreenPoint(cfg.reelTapPoint, w, h, cfg.humanSpatialJitterPx)
                when (decision) {
                    is ReelDecision.HoldRight -> {
                        acc.performTouch(pt.xPx, pt.yPx, decision.holdMs)
                        incrementTap()
                        delay(decision.pauseMs)
                    }
                    is ReelDecision.HoverMiddle -> {
                        val timing = HumanTouchGenerator.computePulseTiming(
                            cfg.copy(pulseOnMs = decision.onMs.toInt(), pulseOffMs = decision.offMs.toInt())
                        )
                        acc.performTouch(pt.xPx, pt.yPx, timing.onMs)
                        incrementTap()
                        delay(timing.offMs)
                    }
                    is ReelDecision.ReleaseLeft -> {
                        delay(decision.waitMs)
                    }
                }
                continue
            }

            if (inReelingSession) {
                missingBarFrames++
                if (missingBarFrames < 14) {
                    delay(28L)
                    continue
                }
                // Catch complete!
                inReelingSession = false
                missingBarFrames = 0
                lastCastTimestamp = 0L
                val nextCycle = _telemetry.value.cycleCount + 1
                _telemetry.update {
                    it.copy(
                        cycleCount = nextCycle,
                        barDetected = false,
                        fishDetected = false,
                        phase = MacroPhase.COOLDOWN,
                        lastActionLabel = "Pez capturado (#$nextCycle)"
                    )
                }
                serviceScope.launch(Dispatchers.Main) { refreshHudLabels() }
                if (!cfg.autoLoop) break
                delay(700L)
                continue
            }

            // PRIORITY 2: "Sacudir" button detected anywhere on screen -> tap exact detected position
            if (res.shakeButtonPoint != null) {
                _telemetry.update {
                    it.copy(
                        phase = MacroPhase.SHAKING,
                        shakeDetected = true,
                        castButtonDetected = false,
                        barDetected = false,
                        lastActionLabel = "Botón Sacudir detectado → Pulsando"
                    )
                }
                serviceScope.launch(Dispatchers.Main) { refreshHudLabels() }

                val pt = HumanTouchGenerator.toScreenPoint(res.shakeButtonPoint, w, h, cfg.humanSpatialJitterPx)
                val tapMs = HumanTouchGenerator.jitterDuration(38, cfg.humanTimeJitterMs, 22L)
                acc.performTouch(pt.xPx, pt.yPx, tapMs)
                incrementTap()

                val waitMs = HumanTouchGenerator.jitterDuration(cfg.shakeIntervalMs, cfg.humanTimeJitterMs, 60L)
                delay(waitMs)
                continue
            }

            // PRIORITY 3: Cast Rod button detected in bottom-right -> stretch & cast Nate's Blade
            val now = System.currentTimeMillis()
            if (res.castButtonPoint != null && (now - lastCastTimestamp > 2600L)) {
                _telemetry.update {
                    it.copy(
                        phase = MacroPhase.CASTING,
                        castButtonDetected = true,
                        shakeDetected = false,
                        barDetected = false,
                        lastActionLabel = "Botón caña detectado → Lanzando (${cfg.castHoldMs}ms)"
                    )
                }
                serviceScope.launch(Dispatchers.Main) { refreshHudLabels() }

                val pt = HumanTouchGenerator.toScreenPoint(res.castButtonPoint, w, h, cfg.humanSpatialJitterPx)
                val holdMs = HumanTouchGenerator.jitterDuration(cfg.castHoldMs, cfg.humanTimeJitterMs * 2, 120L)
                acc.performTouch(pt.xPx, pt.yPx, holdMs)
                incrementTap()
                lastCastTimestamp = System.currentTimeMillis()

                updatePhase(MacroPhase.WAITING_BITE, "Esperando Sacudir o barra del pez...")
                delay(cfg.postCastWaitMs.toLong().coerceAtLeast(350L))
                continue
            }

            // Otherwise keep scanning passively without blind clicks
            _telemetry.update {
                it.copy(
                    phase = MacroPhase.SCANNING,
                    castButtonDetected = false,
                    shakeDetected = false,
                    barDetected = false,
                    fishDetected = false,
                    lastActionLabel = "Escaneando pantalla (caña / Sacudir / barra)..."
                )
            }
            delay(45L)
        }
    }

    private fun stopMacro() {
        macroJob?.cancel()
        macroJob = null
        _telemetry.update {
            it.copy(isRunning = false, phase = MacroPhase.IDLE, lastActionLabel = "Detenido")
        }
        refreshHudLabels()
        updateNotification("AutoPulso en espera")
    }

    private suspend fun runCastPhase(acc: AutoTouchAccessibilityService, cfg: MacroConfig) {
        updatePhase(MacroPhase.CASTING, "Manteniendo caña (${cfg.castHoldMs}ms)")
        val (w, h) = getRealScreenSize()
        val pt = HumanTouchGenerator.toScreenPoint(cfg.castPoint, w, h, cfg.humanSpatialJitterPx)
        val holdMs = HumanTouchGenerator.jitterDuration(cfg.castHoldMs, cfg.humanTimeJitterMs * 2, 120L)
        acc.performTouch(pt.xPx, pt.yPx, holdMs)
        incrementTap()

        updatePhase(MacroPhase.WAITING_BITE, "Esperando flotador en agua...")
        delay(cfg.postCastWaitMs.toLong().coerceAtLeast(300L))
    }

    private suspend fun runShakePhase(acc: AutoTouchAccessibilityService, cfg: MacroConfig) {
        updatePhase(MacroPhase.SHAKING, "Buscando y pulsando Sacudir...")
        val (w, h) = getRealScreenSize()
        val shakePoints = listOf(cfg.shakePoint1, cfg.shakePoint2, cfg.shakePoint3)
        val maxAttempts = if (visionManager.isRunning) cfg.shakeTapCount * 2 else cfg.shakeTapCount

        for (i in 0 until maxAttempts) {
            if (!_telemetry.value.isRunning) return

            var targetNorm = shakePoints[i % shakePoints.size]
            if (visionManager.isRunning) {
                val bmp = visionManager.acquireLatestBitmapCopy()
                if (bmp != null) {
                    val res = VisionFishAnalyzer.analyzeFrame(bmp, cfg.fishBarRoi, cfg.castButtonRoi, scanForShake = true, scanForCast = false)
                    bmp.recycle()
                    if (res.barDetected) {
                        _telemetry.update {
                            it.copy(
                                barDetected = true,
                                fishDetected = res.fishDetected,
                                barCenterNorm = res.barCenterNorm,
                                barWidthNorm = res.barWidthNorm,
                                fishXNorm = res.fishXNorm
                            )
                        }
                        return
                    }
                    if (res.shakeButtonPoint != null) {
                        targetNorm = res.shakeButtonPoint
                        _telemetry.update { it.copy(shakeDetected = true) }
                    }
                }
            }

            val pt = HumanTouchGenerator.toScreenPoint(targetNorm, w, h, cfg.humanSpatialJitterPx)
            val tapMs = HumanTouchGenerator.jitterDuration(38, cfg.humanTimeJitterMs, 22L)
            acc.performTouch(pt.xPx, pt.yPx, tapMs)
            incrementTap()

            val waitMs = HumanTouchGenerator.jitterDuration(cfg.shakeIntervalMs, cfg.humanTimeJitterMs * 2, 55L)
            delay(waitMs)
        }
    }

    private suspend fun runReelPhase(acc: AutoTouchAccessibilityService, cfg: MacroConfig) {
        updatePhase(MacroPhase.REELING, "Esperando barra del pez...")
        val (w, h) = getRealScreenSize()
        val startTime = System.currentTimeMillis()
        var prevFishX = 0.5f
        var sawBarOnce = false
        var missingBarFrames = 0

        while (_telemetry.value.isRunning) {
            val elapsed = System.currentTimeMillis() - startTime
            if (cfg.mode != AutomationMode.REEL_ONLY && elapsed > cfg.reelMaxDurationMs) {
                break
            }

            if (visionManager.isRunning) {
                val bmp = visionManager.acquireLatestBitmapCopy()
                if (bmp != null) {
                    val res = VisionFishAnalyzer.analyzeFrame(bmp, cfg.fishBarRoi, cfg.castButtonRoi, scanForShake = false, scanForCast = false)
                    bmp.recycle()

                    if (res.barDetected) {
                        sawBarOnce = true
                        missingBarFrames = 0
                        val decision = VisionFishAnalyzer.decideReelAction(
                            fishXNorm = res.fishXNorm,
                            barCenterNorm = res.barCenterNorm,
                            barWidthNorm = res.barWidthNorm,
                            prevFishXNorm = prevFishX,
                            baseOnMs = cfg.pulseOnMs,
                            baseOffMs = cfg.pulseOffMs,
                            deadzone = cfg.visionDeadzone
                        )
                        prevFishX = res.fishXNorm

                        _telemetry.update {
                            it.copy(
                                barDetected = true,
                                fishDetected = res.fishDetected,
                                barCenterNorm = res.barCenterNorm,
                                barWidthNorm = res.barWidthNorm,
                                fishXNorm = res.fishXNorm,
                                lastActionLabel = when (decision) {
                                    is ReelDecision.HoldRight -> "Pez a la derecha → Der ▶"
                                    is ReelDecision.HoverMiddle -> "Pez en el medio → ● Pulsos"
                                    is ReelDecision.ReleaseLeft -> "Pez a la izquierda → ◀ Soltar"
                                }
                            )
                        }

                        val pt = HumanTouchGenerator.toScreenPoint(cfg.reelTapPoint, w, h, cfg.humanSpatialJitterPx)
                        when (decision) {
                            is ReelDecision.HoldRight -> {
                                acc.performTouch(pt.xPx, pt.yPx, decision.holdMs)
                                incrementTap()
                                delay(decision.pauseMs)
                            }
                            is ReelDecision.HoverMiddle -> {
                                val timing = HumanTouchGenerator.computePulseTiming(cfg.copy(
                                    pulseOnMs = decision.onMs.toInt(),
                                    pulseOffMs = decision.offMs.toInt()
                                ))
                                acc.performTouch(pt.xPx, pt.yPx, timing.onMs)
                                incrementTap()
                                delay(timing.offMs)
                            }
                            is ReelDecision.ReleaseLeft -> {
                                delay(decision.waitMs)
                            }
                        }
                        continue
                    } else {
                        missingBarFrames++
                        _telemetry.update { it.copy(barDetected = false, fishDetected = false) }
                        if (sawBarOnce && missingBarFrames >= 14 && cfg.mode != AutomationMode.REEL_ONLY) {
                            break
                        }
                        // In REEL_ONLY + Vision active, wait quietly until bar & fish appear on screen!
                        if (cfg.mode == AutomationMode.REEL_ONLY) {
                            delay(35L)
                            continue
                        }
                    }
                }
            }

            // Fallback / Pulse Mode (without Vision): humanized continuous finger pulses
            val pt = HumanTouchGenerator.toScreenPoint(cfg.reelTapPoint, w, h, cfg.humanSpatialJitterPx)
            val timing = HumanTouchGenerator.computePulseTiming(cfg)
            acc.performTouch(pt.xPx, pt.yPx, timing.onMs)
            incrementTap()
            delay(timing.offMs)
        }
    }

    private fun updatePhase(phase: MacroPhase, actionLabel: String) {
        _telemetry.update { it.copy(phase = phase, lastActionLabel = actionLabel) }
        serviceScope.launch(Dispatchers.Main) {
            refreshHudLabels()
            updateNotification("${phase.label}: $actionLabel")
        }
    }

    private fun incrementTap() {
        _telemetry.update { it.copy(tapCount = it.tapCount + 1L) }
        if (_telemetry.value.tapCount % 4L == 0L) {
            serviceScope.launch(Dispatchers.Main) { refreshHudLabels() }
        }
    }

    private fun refreshHudLabels() {
        val t = _telemetry.value
        val cfg = currentConfig
        phaseTextView?.apply {
            text = if (t.isRunning) "● ${t.phase.label}" else "○ AutoPulso · ${t.phase.label}"
            setTextColor(
                when {
                    t.isRunning -> Color.rgb(16, 185, 129)
                    t.isCalibratingOverlay -> Color.rgb(255, 179, 0)
                    else -> Color.rgb(0, 229, 255)
                }
            )
        }
        playPauseBtn?.apply {
            text = if (t.isRunning) "⏸ PAUSAR" else "▶ INICIAR"
            setTextColor(if (t.isRunning) Color.WHITE else Color.rgb(4, 24, 18))
            background = GradientDrawable().apply {
                setColor(if (t.isRunning) Color.rgb(255, 77, 109) else Color.rgb(16, 185, 129))
                cornerRadius = 10 * resources.displayMetrics.density
            }
        }
        calibrateBtn?.apply {
            text = if (t.isCalibratingOverlay) "✓ Ocultar" else "⊕ Pines"
        }
        modeChipBtn?.text = when (cfg.mode) {
            AutomationMode.FULL_VISION_AUTO -> "Detección"
            AutomationMode.FULL_AUTO -> "Pines"
            AutomationMode.SHAKE_AND_REEL -> "Sacudir+Pez"
            AutomationMode.REEL_ONLY -> "Solo Pez"
        }
        val activeBiasColor = Color.rgb(0, 59, 71)
        val idleBiasColor = Color.rgb(22, 35, 56)
        biasLeftBtn?.setBackgroundColor(if (cfg.manualBias < -0.2f) activeBiasColor else idleBiasColor)
        biasCenterBtn?.setBackgroundColor(if (abs(cfg.manualBias) <= 0.2f) activeBiasColor else idleBiasColor)
        biasRightBtn?.setBackgroundColor(if (cfg.manualBias > 0.2f) activeBiasColor else idleBiasColor)

        val detIcons = if (t.visionActive) {
            val c = if (t.castButtonDetected) "✓" else "·"
            val s = if (t.shakeDetected) "✓" else "·"
            val b = if (t.barDetected) "✓" else "·"
            "Caña:$c Sac:$s Pez:$b"
        } else {
            "Pulso"
        }
        telemetryTextView?.text = "Toques: ${t.tapCount} · Ciclos: ${t.cycleCount} · $detIcons"
    }

    private fun removeAllOverlays() {
        hudView?.let { runCatching { windowManager.removeView(it) } }
        hudView = null
        calibrationView?.let { runCatching { windowManager.removeView(it) } }
        calibrationView = null
        touchRippleView?.let { runCatching { windowManager.removeView(it) } }
        touchRippleView = null
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun getRealScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(1) to bounds.height().coerceAtLeast(1)
        } else {
            val pt = Point()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(pt)
            pt.x.coerceAtLeast(1) to pt.y.coerceAtLeast(1)
        }
    }

    companion object {
        const val ACTION_SHOW_OVERLAY = "com.example.action.SHOW_OVERLAY"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_TOGGLE_MACRO = "com.example.action.TOGGLE_MACRO"
        const val ACTION_OPEN_CALIBRATION = "com.example.action.OPEN_CALIBRATION"
        const val ACTION_ENABLE_VISION = "com.example.action.ENABLE_VISION"
        const val EXTRA_REQUEST_VISION = "extra_request_vision"

        private const val CHANNEL_ID = "autopulso_overlay_channel"
        private const val NOTIFICATION_ID = 4041

        private val _telemetry = MutableStateFlow(MacroTelemetry())
        val telemetry: StateFlow<MacroTelemetry> = _telemetry.asStateFlow()

        fun startOverlay(context: Context, action: String = ACTION_SHOW_OVERLAY) {
            val intent = Intent(context, OverlayControllerService::class.java).apply {
                this.action = action
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
