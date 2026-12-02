package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ScanImageProcessor {

    /**
     * Decodes an image from a Uri with memory-safe downsampling and EXIF orientation correction.
     */
    fun decodeCorrectedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048
    ): Bitmap? {
        val resolver = context.contentResolver

        var orientation = ExifInterface.ORIENTATION_NORMAL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                resolver.openInputStream(uri)?.use { exifStream ->
                    val exif = ExifInterface(exifStream)
                    orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            } catch (_: Exception) {
            }
        }

        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while ((srcW / sampleSize) > maxDimension || (srcH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
        }

        return if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(
                rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
            )
            if (rotated !== rawBitmap) {
                rawBitmap.recycle()
            }
            rotated
        } else {
            rawBitmap
        }
    }

    /**
     * Computes a centered NormalizedCropRect matching the camera viewfinder guide aspect ratio.
     */
    fun computeGuideCropRect(
        imageWidth: Int,
        imageHeight: Int,
        targetAspectRatio: Float,
        fillFraction: Float = 0.86f
    ): NormalizedCropRect {
        if (imageWidth <= 0 || imageHeight <= 0 || targetAspectRatio <= 0f) {
            return NormalizedCropRect()
        }
        val imgAspect = imageWidth.toFloat() / imageHeight.toFloat()
        val normW: Float
        val normH: Float
        if (imgAspect > targetAspectRatio) {
            // Image is wider than target frame
            normH = fillFraction.coerceIn(0.3f, 1f)
            normW = (normH * targetAspectRatio / imgAspect).coerceIn(0.2f, 1f)
        } else {
            // Image is taller than target frame
            normW = fillFraction.coerceIn(0.3f, 1f)
            normH = (normW * imgAspect / targetAspectRatio).coerceIn(0.2f, 1f)
        }
        val left = ((1f - normW) / 2f).coerceIn(0f, 1f)
        val top = ((1f - normH) / 2f).coerceIn(0f, 1f)
        return NormalizedCropRect(
            left = left,
            top = top,
            right = (left + normW).coerceIn(0f, 1f),
            bottom = (top + normH).coerceIn(0f, 1f)
        ).clamped()
    }

    /**
     * Applies rotation, normalized crop, and document scan enhancement filter to produce a crisp output bitmap.
     */
    fun processPageBitmap(
        source: Bitmap,
        cropRect: NormalizedCropRect,
        rotationDegrees: Int,
        filterMode: ScanFilterMode
    ): Bitmap {
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val rotatedBitmap: Bitmap = if (normRot != 0) {
            val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val safeCrop = cropRect.clamped()
        val cropX = (safeCrop.left * rotatedBitmap.width).roundToInt().coerceIn(0, rotatedBitmap.width - 1)
        val cropY = (safeCrop.top * rotatedBitmap.height).roundToInt().coerceIn(0, rotatedBitmap.height - 1)
        val cropW = max(1, min(rotatedBitmap.width - cropX, ((safeCrop.right - safeCrop.left) * rotatedBitmap.width).roundToInt()))
        val cropH = max(1, min(rotatedBitmap.height - cropY, ((safeCrop.bottom - safeCrop.top) * rotatedBitmap.height).roundToInt()))

        val croppedBitmap = if (!safeCrop.isFullFrame) {
            Bitmap.createBitmap(rotatedBitmap, cropX, cropY, cropW, cropH)
        } else {
            rotatedBitmap
        }

        if (rotatedBitmap !== source && rotatedBitmap !== croppedBitmap) {
            rotatedBitmap.recycle()
        }

        if (filterMode == ScanFilterMode.ORIGINAL) {
            if (croppedBitmap === source) {
                return source.copy(Bitmap.Config.ARGB_8888, false)
            }
            return croppedBitmap
        }

        val filtered = applyColorFilter(croppedBitmap, filterMode)
        if (croppedBitmap !== source) {
            croppedBitmap.recycle()
        }
        return filtered
    }

    fun applyColorFilter(source: Bitmap, mode: ScanFilterMode): Bitmap {
        if (mode == ScanFilterMode.ORIGINAL) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cm = when (mode) {
            ScanFilterMode.ORIGINAL -> ColorMatrix()
            ScanFilterMode.AUTO_ENHANCE -> {
                // Crisp contrast boost + slight brightness lift + mild saturation pop for IDs & paper
                val contrast = 1.22f
                val brightness = -12f
                val matrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(1.12f) }
                matrix.postConcat(sat)
                matrix
            }
            ScanFilterMode.DOC_SCAN -> {
                // Magic Color: push light paper tones toward bright white while keeping ink & stamps vivid
                val contrast = 1.48f
                val brightness = -26f
                val matrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(1.18f) }
                matrix.postConcat(sat)
                matrix
            }
            ScanFilterMode.BW_HIGH_CONTRAST -> {
                // High-contrast monochrome paper scan
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 2.35f
                val shift = -155f
                val thresh = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(thresh)
                gray
            }
            ScanFilterMode.GRAYSCALE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.18f
                val shift = -10f
                val boost = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(boost)
                gray
            }
        }

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
