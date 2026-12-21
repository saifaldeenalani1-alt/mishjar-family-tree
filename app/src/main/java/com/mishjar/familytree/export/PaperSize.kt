package com.mishjar.familytree.export

import java.util.Locale

data class PageSize(val width: Float, val height: Float)

enum class PaperSize(
    val label: String,
    val widthMm: Float,
    val heightMm: Float,
) {
    A4("A4", 210f, 297f),
    A3("A3", 297f, 420f),
    A2("A2", 420f, 594f),
    A1("A1", 594f, 841f),
    A0("A0", 841f, 1189f),
    CM_70x100("70×100", 700f, 1000f),
    CM_100x70("100×70", 1000f, 700f);

    fun pageSize(landscape: Boolean): PageSize {
        val w = mmToPoints(widthMm)
        val h = mmToPoints(heightMm)
        return if (landscape) PageSize(h, w) else PageSize(w, h)
    }

    fun centimeterLabel(landscape: Boolean): String {
        val w = if (landscape) heightMm else widthMm
        val h = if (landscape) widthMm else heightMm
        return "${formatCm(w)} × ${formatCm(h)} سم"
    }

    private fun formatCm(value: Float): String {
        val rounded = Math.round(value / 10f * 10f) / 10f
        return if (rounded % 1f == 0f) rounded.toInt().toString()
        else String.format(Locale.US, "%.1f", rounded)
    }

    companion object {
        fun mmToPoints(mm: Float): Float = mm * 72f / 25.4f
    }
}

data class PrintOptions(
    val paper: PaperSize = PaperSize.A2,
    // The poster design is portrait; printed pages stay portrait.
    val landscape: Boolean = false,
)

data class PngOptions(
    val dpi: Int = 300,
)

data class PrintMeta(
    val title: String,
    val description: String,
    val personCount: Int,
    val generationCount: Int,
    val dateLabel: String,
    val sizeLabel: String,
)
