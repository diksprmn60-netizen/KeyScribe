package com.example.ime

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "ScreenCaptureService"
private const val CHANNEL_ID = "keyscribe_screen_capture"
private const val NOTIFICATION_ID = 4101
private const val MAX_CAPTURE_DIM = 1440

/**
 * Single-frame MediaProjection foreground service. Captures one frame of the
 * current screen, detects likely FLAG_SECURE black frames, saves to app-private
 * cache/captures/, and immediately tears down projection and stops itself.
 */
class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val captured = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter foreground for MediaProjection", e)
            ImeEventBus.emit(ImeBridgeEvent.BridgeError("Screen capture permission denied by system."))
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            ImeEventBus.emit(ImeBridgeEvent.BridgeError("Screen capture cancelled."))
            teardownAndStop()
            return START_NOT_STICKY
        }

        captured.set(false)
        // Small delay so the OS permission dialog finishes dismissing before frame grab
        mainHandler.postDelayed({ beginCapture(resultCode, resultData) }, 280L)
        return START_NOT_STICKY
    }

    private fun beginCapture(resultCode: Int, resultData: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                ImeEventBus.emit(ImeBridgeEvent.BridgeError("Could not initialize screen capture."))
                teardownAndStop()
                return
            }
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!captured.get()) {
                        teardownAndStop()
                    }
                }
            }, mainHandler)

            val dm = getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            val rawW = metrics.widthPixels.coerceAtLeast(720)
            val rawH = metrics.heightPixels.coerceAtLeast(1280)
            val densityDpi = metrics.densityDpi.coerceAtLeast(160)

            val scale = if (maxOf(rawW, rawH) > MAX_CAPTURE_DIM) {
                MAX_CAPTURE_DIM.toFloat() / maxOf(rawW, rawH).toFloat()
            } else {
                1f
            }
            val width = (rawW * scale).toInt().coerceAtLeast(320)
            val height = (rawH * scale).toInt().coerceAtLeast(320)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            reader.setOnImageAvailableListener({ ir ->
                if (!captured.compareAndSet(false, true)) return@setOnImageAvailableListener
                val image = runCatching { ir.acquireLatestImage() }.getOrNull()
                if (image == null) {
                    captured.set(false)
                    return@setOnImageAvailableListener
                }
                var rawBitmap: Bitmap? = null
                var croppedBitmap: Bitmap? = null
                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * image.width
                    rawBitmap = Bitmap.createBitmap(
                        image.width + rowPadding / pixelStride,
                        image.height,
                        Bitmap.Config.ARGB_8888,
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    croppedBitmap = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)

                    val likelyBlank = isUniformlyBlack(croppedBitmap)
                    val capturesDir = File(cacheDir, "captures").apply { if (!exists()) mkdirs() }
                    val outFile = File(capturesDir, "capture_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(outFile).use { out ->
                        croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }

                    ImeEventBus.emit(
                        ImeBridgeEvent.ScreenCaptureReady(
                            filePath = outFile.absolutePath,
                            width = image.width,
                            height = image.height,
                            isLikelySecureBlank = likelyBlank,
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed saving screenshot frame", e)
                    ImeEventBus.emit(
                        ImeBridgeEvent.BridgeError(e.localizedMessage ?: "Failed to capture screenshot.")
                    )
                } finally {
                    image.close()
                    if (croppedBitmap != null && croppedBitmap !== rawBitmap && !croppedBitmap.isRecycled) {
                        croppedBitmap.recycle()
                    }
                    if (rawBitmap != null && !rawBitmap.isRecycled) {
                        rawBitmap.recycle()
                    }
                    teardownAndStop()
                }
            }, mainHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "KeyScribeOneShotCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler,
            )

            // Safety timeout so service never lingers if no frame arrives
            mainHandler.postDelayed({
                if (captured.compareAndSet(false, true)) {
                    ImeEventBus.emit(ImeBridgeEvent.BridgeError("Screen capture timed out."))
                    teardownAndStop()
                }
            }, 3500L)
        } catch (e: Exception) {
            Log.e(TAG, "MediaProjection setup failed", e)
            ImeEventBus.emit(ImeBridgeEvent.BridgeError(e.localizedMessage ?: "Screen capture failed."))
            teardownAndStop()
        }
    }

    private fun isUniformlyBlack(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)
        var x = stepX / 2
        while (x < bitmap.width) {
            var y = stepY / 2
            while (y < bitmap.height) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (r > 6 || g > 6 || b > 6) return false
                y += stepY
            }
            x += stepX
        }
        return true
    }

    private fun teardownAndStop() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        teardownAndStop()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_capture),
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.notif_capture_title))
        .setContentText(getString(R.string.notif_capture_text))
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOngoing(true)
        .build()

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
