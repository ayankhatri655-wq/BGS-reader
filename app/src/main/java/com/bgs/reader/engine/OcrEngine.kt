package com.bgs.reader.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.bgs.reader.data.model.ScanFilter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object OcrEngine {

    suspend fun recognizeTextFromFile(imageFile: File): String = withContext(Dispatchers.IO) {
        val bmp = BitmapFactory.decodeFile(imageFile.absolutePath) ?: return@withContext ""
        try {
            recognizeTextFromBitmap(bmp)
        } finally {
            bmp.recycle()
        }
    }

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                recognizer.close()
                if (cont.isActive) cont.resume(result.text)
            }
            .addOnFailureListener { e ->
                recognizer.close()
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    suspend fun applyScanFilter(
        inputFile: File,
        outputFile: File,
        filter: ScanFilter,
        rotationDeg: Int,
        autoCrop: Boolean = true
    ): File = withContext(Dispatchers.IO) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        var bmp = BitmapFactory.decodeFile(inputFile.absolutePath, opts) ?: return@withContext inputFile

        if (rotationDeg % 360 != 0) {
            val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            if (rotated != bmp) bmp.recycle()
            bmp = rotated
        }

        if (autoCrop) {
            val cropped = autoCropBitmap(bmp)
            if (cropped != bmp) {
                bmp.recycle()
                bmp = cropped
            }
        }

        val outBmp = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.colorFilter = when (filter) {
            ScanFilter.ORIGINAL -> null
            ScanFilter.GRAYSCALE -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            ScanFilter.BLACK_AND_WHITE -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.5f, 1.5f, 1.5f, 0f, -200f,
                        1.5f, 1.5f, 1.5f, 0f, -200f,
                        1.5f, 1.5f, 1.5f, 0f, -200f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ScanFilter.COLOR_ENHANCE -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, -15f,
                        0f, 1.25f, 0f, 0f, -15f,
                        0f, 0f, 1.25f, 0f, -15f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ScanFilter.SHADOW_CLEANUP -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.18f, 0f, 0f, 0f, 18f,
                        0f, 1.18f, 0f, 0f, 18f,
                        0f, 0f, 1.18f, 0f, 18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        canvas.drawBitmap(bmp, 0f, 0f, paint)
        bmp.recycle()

        FileOutputStream(outputFile).use { fos ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        outBmp.recycle()
        outputFile
    }

    /**
     * Fast low-RAM document auto-cropper: downscales a working copy, estimates the bright paper
     * region relative to the outer background, and crops the full-resolution bitmap cleanly.
     */
    fun autoCropBitmap(src: Bitmap): Bitmap {
        val sampleW = 160
        val sampleH = (src.height.toFloat() / src.width.coerceAtLeast(1) * sampleW).toInt().coerceIn(80, 240)
        val small = Bitmap.createScaledBitmap(src, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        small.recycle()

        // Compute mean border luminance to distinguish background table/desk from paper sheet
        var borderSum = 0L
        var borderCount = 0
        for (x in 0 until sampleW) {
            borderSum += luminance(pixels[x]) + luminance(pixels[(sampleH - 1) * sampleW + x])
            borderCount += 2
        }
        for (y in 0 until sampleH) {
            borderSum += luminance(pixels[y * sampleW]) + luminance(pixels[y * sampleW + (sampleW - 1)])
            borderCount += 2
        }
        val borderAvg = (borderSum / borderCount.coerceAtLeast(1)).toInt()
        val threshold = (borderAvg + 28).coerceIn(90, 200)

        var minX = sampleW
        var maxX = 0
        var minY = sampleH
        var maxY = 0
        var hitCount = 0

        for (y in 2 until sampleH - 2) {
            for (x in 2 until sampleW - 2) {
                if (luminance(pixels[y * sampleW + x]) >= threshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                    hitCount++
                }
            }
        }

        val coverage = hitCount.toFloat() / (sampleW * sampleH)
        if (coverage < 0.12f || coverage > 0.94f || maxX <= minX + 12 || maxY <= minY + 12) {
            return src
        }

        val padX = (sampleW * 0.02f).toInt()
        val padY = (sampleH * 0.02f).toInt()
        val cropLeft = ((minX - padX).coerceAtLeast(0).toFloat() / sampleW * src.width).toInt()
        val cropTop = ((minY - padY).coerceAtLeast(0).toFloat() / sampleH * src.height).toInt()
        val cropRight = ((maxX + padX).coerceAtMost(sampleW).toFloat() / sampleW * src.width).toInt()
        val cropBottom = ((maxY + padY).coerceAtMost(sampleH).toFloat() / sampleH * src.height).toInt()

        val w = (cropRight - cropLeft).coerceAtLeast(1)
        val h = (cropBottom - cropTop).coerceAtLeast(1)
        if (w < src.width * 0.25f || h < src.height * 0.25f) return src
        return Bitmap.createBitmap(src, cropLeft, cropTop, w, h)
    }

    private fun luminance(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }
}
