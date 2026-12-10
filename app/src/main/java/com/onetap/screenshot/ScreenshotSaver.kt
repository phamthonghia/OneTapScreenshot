package com.onetap.screenshot

import android.accessibilityservice.AccessibilityService
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ScreenshotSaver {
    private const val TAG = "ScreenshotSaver"

    @RequiresApi(Build.VERSION_CODES.R)
    fun saveScreenshot(
        context: Context,
        result: AccessibilityService.ScreenshotResult,
        onResult: (Boolean, String?) -> Unit
    ) {
        var hardwareBuffer: HardwareBuffer? = null
        var bitmap: Bitmap? = null
        try {
            hardwareBuffer = result.hardwareBuffer
            val colorSpace: ColorSpace = result.colorSpace
            bitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                ?.copy(Bitmap.Config.ARGB_8888, false)

            if (bitmap == null) {
                onResult(false, "Cannot create bitmap from hardware buffer")
                return
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName = "OneTap_$timestamp.png"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/Screenshots"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                onResult(false, "Failed to create MediaStore entry")
                return
            }

            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IOException("Bitmap compress returned false")
                }
                out.flush()
            } ?: throw IOException("Failed to open output stream")

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            onResult(true, uri.toString())
        } catch (e: Exception) {
            Log.e(TAG, "Error saving screenshot", e)
            onResult(false, e.message)
        } finally {
            bitmap?.recycle()
            try {
                result.hardwareBuffer.close()
            } catch (e: Exception) {
                Log.w(TAG, "HardwareBuffer already closed", e)
            }
            try {
                hardwareBuffer?.close()
            } catch (_: Exception) {
            }
        }
    }
}
