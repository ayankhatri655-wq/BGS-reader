package com.bgs.reader

import com.bgs.reader.engine.PdfEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfRangeTest {
    @Test
    fun parsePageRange_handlesRangesAndSingles() {
        val result = PdfEngine.parsePageRange("1-3, 5, 8-9", 10)
        assertEquals(listOf(0, 1, 2, 4, 7, 8), result)
    }

    @Test
    fun parsePageRange_blankReturnsAllPages() {
        val result = PdfEngine.parsePageRange("", 4)
        assertEquals(listOf(0, 1, 2, 3), result)
    }
}
