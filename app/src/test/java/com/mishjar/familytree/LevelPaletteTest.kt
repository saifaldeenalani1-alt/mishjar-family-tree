package com.mishjar.familytree

import com.mishjar.familytree.tree.LevelPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelPaletteTest {

    @Test
    fun sameLevelAlwaysGetsTheSameColor() {
        for (level in 0..40) {
            assertEquals(LevelPalette.colorFor(level), LevelPalette.colorFor(level))
        }
        assertEquals(LevelPalette.colorFor(3), LevelPalette.colorFor(3))
        assertNotEquals(LevelPalette.colorFor(0), LevelPalette.colorFor(1))
    }

    @Test
    fun paletteCyclesAndWrapsNegativeLevels() {
        assertEquals(LevelPalette.colorFor(0), LevelPalette.colorFor(LevelPalette.size))
        assertEquals(LevelPalette.colorFor(2), LevelPalette.colorFor(2 + LevelPalette.size * 5))
        assertEquals(LevelPalette.colorFor(1), LevelPalette.colorFor(-(LevelPalette.size - 1)))
    }

    @Test
    fun derivedColorsStayInTheSameHueFamily() {
        val base = LevelPalette.colorFor(4)
        val soft = LevelPalette.softColorFor(4)
        // Soft is a lighter version: its luminance is higher, hue stays recognisable.
        assertTrue(LevelPalette.luminance(soft) >= LevelPalette.luminance(base))
        val stroke = LevelPalette.strokeFor(4)
        assertTrue(LevelPalette.luminance(stroke) <= LevelPalette.luminance(base))
    }

    @Test
    fun blendEndpointsAndBounds() {
        val a = 0xFF102030.toInt()
        val b = 0xFFEEEEDD.toInt()
        assertEquals(a, LevelPalette.blend(a, b, 0f))
        assertEquals(b, LevelPalette.blend(a, b, 1f))
        val mid = LevelPalette.blend(a, b, 0.5f)
        assertTrue(LevelPalette.luminance(mid) > LevelPalette.luminance(a))
        assertTrue(LevelPalette.luminance(mid) < LevelPalette.luminance(b))
    }

    @Test
    fun textColorContrastsWithTheLevelColor() {
        for (level in 0 until LevelPalette.size) {
            val bg = LevelPalette.colorFor(level)
            val fg = LevelPalette.textColorFor(level)
            assertNotEquals("text must not equal background at level $level", bg, fg)
            val contrast = kotlin.math.abs(LevelPalette.luminance(bg) - LevelPalette.luminance(fg))
            assertTrue("poor contrast at level $level", contrast > 0.25f)
        }
    }
}
