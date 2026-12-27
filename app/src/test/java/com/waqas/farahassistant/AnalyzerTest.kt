package com.waqas.farahassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyzerTest {

    private fun solid(argb: Int, w: Int = 60, h: Int = 60) = IntArray(w * h) { argb }

    @Test fun calmSceneHasNoDanger() {
        val a = Analyzer.analyze(solid(0xFF7A9A5B.toInt()), 60, 60, 6)
        assertEquals(0, a.dangerLevel)
        assertEquals(DangerSide.NONE, a.dangerSide)
        assertFalse(a.lootHint)
    }

    @Test fun redRightSideRaisesDanger() {
        val w = 60; val h = 60
        val pixels = solid(0xFF7A9A5B.toInt(), w, h)
        for (y in 0 until h) for (x in 45 until w) pixels[y * w + x] = 0xFFE02020.toInt()
        val a = Analyzer.analyze(pixels, w, h, 6)
        assertEquals(3, a.dangerLevel)
        assertEquals(DangerSide.RIGHT, a.dangerSide)
        assertTrue(Analyzer.dangerText(a).contains("يمين"))
    }

    @Test fun goldPixelsHintLoot() {
        val w = 60; val h = 60
        val pixels = solid(0xFF404040.toInt(), w, h)
        for (i in 0 until 200) pixels[i] = 0xFFFFC81E.toInt()
        val a = Analyzer.analyze(pixels, w, h, 6)
        assertTrue(a.lootHint)
    }

    @Test fun bluePixelsHintZone() {
        val a = Analyzer.analyze(solid(0xFF3040E0.toInt()), 60, 60, 6)
        assertTrue(a.zoneHint)
        assertTrue(Analyzer.zoneText(a).contains("الزون"))
    }

    @Test fun sensitivityLowersThreshold() {
        val w = 100; val h = 100
        val pixels = solid(0xFF7A9A5B.toInt(), w, h)
        // ١٪ أحمر بعيدًا عن ربع الخريطة المصغرة
        for (y in 50 until 60) for (x in 50 until 60) pixels[y * w + x] = 0xFFE02020.toInt()
        val low = Analyzer.analyze(pixels, w, h, 1)
        val high = Analyzer.analyze(pixels, w, h, 10)
        assertTrue(high.dangerLevel >= low.dangerLevel)
        assertTrue(high.dangerLevel >= 1)
    }

    @Test fun adviceCoversEveryMode() {
        val calm = Analyzer.analyze(solid(0xFF7A9A5B.toInt()), 60, 60, 6)
        PlayMode.values().forEach { mode ->
            assertTrue(Analyzer.positioningText(calm, mode).isNotBlank())
            assertTrue(Analyzer.spokenSummary(calm, mode).contains(mode.label))
        }
    }

    @Test fun darkSceneWarnsAboutBrightness() {
        val a = Analyzer.analyze(solid(0xFF101010.toInt()), 60, 60, 6)
        assertTrue(Analyzer.positioningText(a, PlayMode.DEFENSE).contains("سطوع"))
    }
}
