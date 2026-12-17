package com.mishjar.familytree.tree

import kotlin.math.roundToInt

/**
 * One unified colour per generation level, shared by every person rendered at
 * that level (organic leaves, trunk companions and geometric cards alike).
 * The palette cycles when a tree has more generations than colours.
 */
object LevelPalette {

    private val COLORS = intArrayOf(
        0xFF7FA65A.toInt(), // sage
        0xFFC9A227.toInt(), // antique gold
        0xFFB56576.toInt(), // dusty rose
        0xFF5B8E8B.toInt(), // teal
        0xFFB07D4F.toInt(), // terracotta
        0xFF8A7BB8.toInt(), // lavender
        0xFF6D94B5.toInt(), // sky blue
        0xFFA98B3A.toInt(), // bronze
        0xFF6F9E6B.toInt(), // forest
        0xFFC08552.toInt(), // amber
    )

    val size: Int get() = COLORS.size

    fun colorFor(level: Int): Int {
        val idx = ((level % COLORS.size) + COLORS.size) % COLORS.size
        return COLORS[idx]
    }

    /** Lighter version used for companion spouses so they stay recognisable. */
    fun softColorFor(level: Int): Int = blend(colorFor(level), 0xFFFFFBF2.toInt(), 0.58f)

    /** Slightly brightened tint for leaf sprites, keeping their watercolour light. */
    fun leafTintFor(level: Int): Int = blend(colorFor(level), 0xFFFFFFFF.toInt(), 0.22f)

    fun companionTintFor(level: Int): Int = blend(colorFor(level), 0xFFFFF6E6.toInt(), 0.55f)

    /** Darker tone for card outlines. */
    fun strokeFor(level: Int): Int = blend(colorFor(level), 0xFF2A1B08.toInt(), 0.55f)

    fun innerStrokeFor(level: Int): Int = blend(colorFor(level), 0xFFFFFFFF.toInt(), 0.42f)

    fun topColorFor(level: Int): Int = blend(colorFor(level), 0xFFFFFFFF.toInt(), 0.68f)

    fun textColorFor(level: Int): Int =
        if (luminance(colorFor(level)) < 0.58f) 0xFFFFFDF6.toInt() else 0xFF231607.toInt()

    fun haloColorFor(level: Int): Int =
        if (luminance(colorFor(level)) < 0.58f) 0xE0122A16.toInt() else 0xE4FFFCEE.toInt()

    fun blend(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * f).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * f).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    fun luminance(color: Int): Float {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }
}
