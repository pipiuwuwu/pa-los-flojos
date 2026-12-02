package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.engine.HumanTouchGenerator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class TouchVisualEvent(
    val xPx: Float,
    val yPx: Float,
    val durationMs: Long
)

class AutoTouchAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not inspecting app UI trees; gestures are dispatched on demand
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    suspend fun performTouch(xPx: Float, yPx: Float, durationMs: Long): Boolean {
        val clampedDuration = durationMs.coerceIn(18L, 5000L)
        _touchEvents.tryEmit(TouchVisualEvent(xPx, yPx, clampedDuration))
        val gesture = HumanTouchGenerator.buildHumanTouchGesture(xPx, yPx, clampedDuration)

        return withTimeoutOrNull(clampedDuration + 900L) {
            suspendCancellableCoroutine { continuation ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    },
                    null
                )
                if (!dispatched && continuation.isActive) {
                    continuation.resume(false)
                }
            }
        } ?: false
    }

    companion object {
        @Volatile
        var instance: AutoTouchAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _touchEvents = MutableSharedFlow<TouchVisualEvent>(extraBufferCapacity = 24)
        val touchEvents: SharedFlow<TouchVisualEvent> = _touchEvents.asSharedFlow()
    }
}
