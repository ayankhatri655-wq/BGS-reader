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
        rotationDeg: Int
    ): File = withContext(Dispatchers.IO) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        var bmp = BitmapFactory.decodeFile(inputFile.absolutePath, opts) ?: return@withContext inputFile

        if (rotationDeg % 360 != 0) {
            val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            if (rotated != bmp) bmp.recycle()
            bmp = rotated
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
}
