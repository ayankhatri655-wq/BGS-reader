package com.bgs.reader

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File

class BgsReaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        cleanupTempFiles()
    }

    private fun cleanupTempFiles() {
        val tempDir = File(cacheDir, "bgs_temp")
        if (tempDir.exists()) {
            tempDir.listFiles()?.forEach { file ->
                if (System.currentTimeMillis() - file.lastModified() > 24 * 60 * 60 * 1000L) {
                    file.deleteRecursively()
                }
            }
        }
    }
}
