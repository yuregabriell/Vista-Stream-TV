package com.ivor.openstream.presentation.player.components

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import com.ivor.openstream.data.recognition.imageHash
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** One tiny bitmap and one in-flight copy at a time; release even on cancellation. */
internal suspend fun captureRecognitionHash(view: SurfaceView): Long? = suspendCancellableCoroutine { continuation ->
    val bitmap = Bitmap.createBitmap(9, 8, Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(view, bitmap, { result ->
            val hash = try {
                if (result == PixelCopy.SUCCESS && continuation.isActive) {
                    val pixels = IntArray(72)
                    bitmap.getPixels(pixels, 0, 9, 0, 0, 9, 8)
                    imageHash(pixels)
                } else null
            } catch (_: Exception) { null }
            finally { bitmap.recycle() }
            if (continuation.isActive) continuation.resume(hash)
        }, Handler(Looper.getMainLooper()))
    } catch (_: Exception) {
        bitmap.recycle()
        if (continuation.isActive) continuation.resume(null)
    }
}
