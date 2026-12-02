package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object MediaProjectionTokenStore {
    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    @Volatile
    var resultCode: Int? = null
        private set

    @Volatile
    var resultData: Intent? = null
        private set

    fun setToken(code: Int, data: Intent?) {
        if (data != null) {
            resultCode = code
            resultData = Intent(data)
            _hasPermission.value = true
        }
    }

    fun clear() {
        resultCode = null
        resultData = null
        _hasPermission.value = false
    }
}

class ScreenVisionManager(private val context: Context) {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null

    private val frameLock = Any()
    private var latestBitmap: Bitmap? = null
    private var stagingBitmap: Bitmap? = null

    private var captureWidth = 0
    private var captureHeight = 0

    val isRunning: Boolean
        get() = mediaProjection != null && virtualDisplay != null

    fun start(screenWidth: Int, screenHeight: Int, densityDpi: Int): Boolean {
        val code = MediaProjectionTokenStore.resultCode ?: return false
        val data = MediaProjectionTokenStore.resultData ?: return false

        stop()

        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            manager.getMediaProjection(code, data)
        } catch (_: Throwable) {
            MediaProjectionTokenStore.clear()
            return false
        } ?: return false

        // Downscale by 2x for fast <10ms frame analysis
        captureWidth = (screenWidth / 2).coerceAtLeast(320)
        captureHeight = (screenHeight / 2).coerceAtLeast(240)

        val thread = HandlerThread("AutoPulsoVisionThread").apply { start() }
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (_: Throwable) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * captureWidth
                val paddedWidth = captureWidth + rowPadding / pixelStride

                val padded = stagingBitmap?.takeIf { !it.isRecycled && it.width == paddedWidth && it.height == captureHeight }
                    ?: Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888).also {
                        stagingBitmap?.recycle()
                        stagingBitmap = it
                    }
                padded.copyPixelsFromBuffer(buffer)

                val frame = if (paddedWidth != captureWidth) {
                    Bitmap.createBitmap(padded, 0, 0, captureWidth, captureHeight)
                } else {
                    padded.copy(Bitmap.Config.ARGB_8888, false)
                }

                synchronized(frameLock) {
                    val prev = latestBitmap
                    latestBitmap = frame
                    if (prev != null && prev !== padded && !prev.isRecycled) {
                        prev.recycle()
                    }
                }
            } catch (_: Throwable) {
                // Ignore transient frame read errors during orientation changes
            } finally {
                image.close()
            }
        }, handler)

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
                MediaProjectionTokenStore.clear()
            }
        }, handler)

        val display = projection.createVirtualDisplay(
            "AutoPulsoVisionDisplay",
            captureWidth,
            captureHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )

        mediaProjection = projection
        imageReader = reader
        handlerThread = thread
        virtualDisplay = display
        return true
    }

    /**
     * Zero-copy synchronized frame read so tracking runs smoothly with minimal GC churn.
     */
    inline fun <T> withLatestFrame(block: (Bitmap) -> T): T? {
        synchronized(frameLockRef()) {
            val bmp = latestBitmapRef() ?: return null
            if (bmp.isRecycled) return null
            return block(bmp)
        }
    }

    @PublishedApi
    internal fun frameLockRef(): Any = frameLock

    @PublishedApi
    internal fun latestBitmapRef(): Bitmap? = latestBitmap

    fun stop() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        synchronized(frameLock) {
            latestBitmap?.recycle()
            latestBitmap = null
            stagingBitmap?.recycle()
            stagingBitmap = null
        }
    }
}
