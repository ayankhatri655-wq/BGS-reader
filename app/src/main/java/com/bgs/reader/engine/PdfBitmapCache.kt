package com.bgs.reader.engine

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache

/**
 * Memory-safe LRU cache tuned for 4 GB RAM Android devices.
 * Caps bitmap cache to 48 MB on low-RAM devices (or 64 MB standard) to prevent LMK kills.
 */
class PdfBitmapCache(context: Context, lowRamOverride: Boolean = false) {
    private val cache: LruCache<String, Bitmap>

    init {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = lowRamOverride || (am?.isLowRamDevice == true) || ((am?.memoryClass ?: 256) <= 256)
        val maxKb = if (isLowRam) 48 * 1024 else 72 * 1024

        cache = object : LruCache<String, Bitmap>(maxKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.byteCount / 1024
            }
        }
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
