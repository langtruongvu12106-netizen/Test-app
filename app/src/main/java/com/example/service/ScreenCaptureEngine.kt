package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs

class ScreenCaptureEngine(
    private val context: Context,
    private val onProjectionStopped: () -> Unit
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val projectionManager =
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

    private var handlerThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var currentWidth: Int = 0
    private var currentHeight: Int = 0
    private var densityDpi: Int = DisplayMetrics.DENSITY_DEFAULT

    private var previousFingerprint: IntArray? = null

    val isProjectionActive: Boolean
        get() = mediaProjection != null && virtualDisplay != null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseProjectionResources()
            onProjectionStopped()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            if (width == currentWidth && height == currentHeight) return
            recreateCaptureSurface(width, height)
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            // Track visibility if needed; no-op keeps capture resilient
        }
    }

    fun startProjection(resultCode: Int, data: Intent): Boolean {
        releaseProjectionResources()
        ensureHandlerThread()

        val (width, height, dpi) = queryScreenMetrics()
        currentWidth = width
        currentHeight = height
        densityDpi = dpi

        val projection = projectionManager.getMediaProjection(resultCode, data) ?: return false
        mediaProjection = projection
        projection.registerCallback(projectionCallback, captureHandler)

        val reader = ImageReader.newInstance(currentWidth, currentHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        virtualDisplay = projection.createVirtualDisplay(
            "ScreenTransCapture",
            currentWidth,
            currentHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler
        )
        previousFingerprint = null
        return true
    }

    private fun recreateCaptureSurface(newWidth: Int, newHeight: Int) {
        val display = virtualDisplay ?: return
        currentWidth = newWidth
        currentHeight = newHeight

        val oldReader = imageReader
        val newReader = ImageReader.newInstance(newWidth, newHeight, PixelFormat.RGBA_8888, 2)
        imageReader = newReader
        display.resize(newWidth, newHeight, densityDpi)
        display.surface = newReader.surface
        oldReader?.close()
    }

    suspend fun captureSingleBitmap(timeoutMs: Long = 1600L): Bitmap? {
        val reader = imageReader ?: return null
        val handler = captureHandler ?: return null

        // Allow VirtualDisplay surface one short frame interval to flush
        delay(60L)

        // Drain stale queued image if any
        runCatching { reader.acquireLatestImage()?.close() }

        val image: Image? = withTimeoutOrNull(timeoutMs) {
            // Try immediately first, then wait on OnImageAvailableListener
            reader.acquireLatestImage() ?: suspendCancellableCoroutine { cont ->
                val listener = ImageReader.OnImageAvailableListener { imgReader ->
                    val acquired = runCatching { imgReader.acquireLatestImage() }.getOrNull()
                    if (acquired != null && cont.isActive) {
                        imgReader.setOnImageAvailableListener(null, null)
                        cont.resume(acquired)
                    }
                }
                reader.setOnImageAvailableListener(listener, handler)
                cont.invokeOnCancellation {
                    runCatching { reader.setOnImageAvailableListener(null, null) }
                }
            }
        }

        if (image == null) return null

        return try {
            imageToBitmap(image)
        } finally {
            image.close()
        }
    }

    fun isFrameSimilarToPrevious(bitmap: Bitmap, thresholdMad: Float = 4.2f): Boolean {
        val fingerprint = computeFingerprint(bitmap)
        val prev = previousFingerprint
        previousFingerprint = fingerprint
        if (prev == null || prev.size != fingerprint.size) return false

        var diffSum = 0L
        for (i in fingerprint.indices) {
            diffSum += abs(fingerprint[i] - prev[i])
        }
        val mad = diffSum.toFloat() / fingerprint.size.toFloat()
        return mad < thresholdMad
    }

    fun isLikelySecureBlackFrame(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 10).coerceAtLeast(1)
        val stepY = (bitmap.height / 10).coerceAtLeast(1)
        var nonBlack = 0
        var total = 0
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val p = bitmap.getPixel(x, y)
                if (Color.red(p) > 4 || Color.green(p) > 4 || Color.blue(p) > 4) {
                    nonBlack++
                }
                total++
                x += stepX
            }
            y += stepY
        }
        return total > 0 && nonBlack == 0
    }

    fun resetFrameDiffCache() {
        previousFingerprint = null
    }

    fun stopProjection() {
        val projection = mediaProjection
        releaseProjectionResources()
        runCatching { projection?.stop() }
    }

    private fun releaseProjectionResources() {
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        mediaProjection = null
        previousFingerprint = null
    }

    fun destroy() {
        stopProjection()
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        captureHandler = null
    }

    private fun ensureHandlerThread() {
        if (handlerThread == null) {
            val thread = HandlerThread("ScreenTransCaptureThread").apply { start() }
            handlerThread = thread
            captureHandler = Handler(thread.looper)
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width

        val rawWidth = image.width + rowPadding / pixelStride
        val paddedBitmap = Bitmap.createBitmap(rawWidth, image.height, Bitmap.Config.ARGB_8888)
        paddedBitmap.copyPixelsFromBuffer(buffer)

        return if (rowPadding == 0) {
            paddedBitmap
        } else {
            val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height)
            paddedBitmap.recycle()
            cropped
        }
    }

    private fun computeFingerprint(bitmap: Bitmap): IntArray {
        val grid = 16
        val result = IntArray(grid * grid)
        val stepX = (bitmap.width / grid).coerceAtLeast(1)
        val stepY = (bitmap.height / grid).coerceAtLeast(1)
        var idx = 0
        for (gy in 0 until grid) {
            val py = (gy * stepY + stepY / 2).coerceIn(0, bitmap.height - 1)
            for (gx in 0 until grid) {
                val px = (gx * stepX + stepX / 2).coerceIn(0, bitmap.width - 1)
                val c = bitmap.getPixel(px, py)
                val lum = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
                result[idx++] = lum
            }
        }
        return result
    }

    fun queryScreenMetrics(): Triple<Int, Int, Int> {
        val density = context.resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(1), bounds.height().coerceAtLeast(1), density)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Triple(metrics.widthPixels.coerceAtLeast(1), metrics.heightPixels.coerceAtLeast(1), metrics.densityDpi)
        }
    }
}
