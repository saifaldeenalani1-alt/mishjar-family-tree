package com.mishjar.familytree.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreePalette
import com.mishjar.familytree.tree.TreePainter
import kotlin.math.max
import kotlin.math.min

/**
 * Composes a printable high-resolution sheet around the museum-grade painterly poster,
 * preserving the 3:4 portrait aspect ratio and adding discreet attribution in the footer.
 */
object PageComposer {

    private const val MAX_PRINT_SCALE = 2.5f
    private const val MAX_IMAGE_SCALE = 1.6f

    fun autoPageSize(layout: TreeLayout): PageSize {
        val pb = layout.posterBounds
        val aspect = (pb.height / pb.width).coerceIn(1.2f, 2.2f)
        val width = max(900f, pb.width * 0.80f)
        val height = max(650f, width * aspect + 28f)
        return PageSize(width, height)
    }

    fun renderPaper(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        layout: TreeLayout,
        meta: PrintMeta,
        fonts: TreeFonts,
        maxTreeScale: Float = MAX_PRINT_SCALE,
        tree: FamilyTree? = null,
        artwork: TreeArtwork? = null,
    ) {
        val painter = TreePainter(fonts, artwork)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }

        val minDim = min(pageWidth, pageHeight)
        val margin = (minDim * 0.022f).coerceIn(10f, 36f)
        val footerHeight = (minDim * 0.028f).coerceIn(18f, 36f)

        val style = tree?.style ?: layout.style
        val isTransparent = tree != null &&
            com.mishjar.familytree.tree.NodeVisualResolver.effectiveBackground(style, tree.design) ==
            com.mishjar.familytree.data.BackgroundStyle.TRANSPARENT
        if (!isTransparent) {
            fill.color = if (style == TreeStyle.MEADOW_SKY) 0xFFEDE8DC.toInt() else 0xFFF2EBDC.toInt()
            canvas.drawRect(0f, 0f, pageWidth, pageHeight, fill)
        }

        val availLeft = margin
        val availTop = margin
        val availRight = pageWidth - margin
        val availBottom = pageHeight - margin - footerHeight
        val availW = max(1f, availRight - availLeft)
        val availH = max(1f, availBottom - availTop)

        if (!layout.isEmpty) {
            val pb = com.mishjar.familytree.tree.LayoutTransformApplier.contentBounds(layout, pad = 20f)
            val fit = min(availW / pb.width, availH / pb.height)
            val scale = min(fit, maxTreeScale)
            val drawW = pb.width * scale
            val drawH = pb.height * scale
            val tx = availLeft + (availW - drawW) / 2f - pb.left * scale
            val ty = availTop + (availH - drawH) / 2f - pb.top * scale

            // Soft mat drop shadow behind poster (skipped on transparent PNG exports)
            if (!isTransparent) {
                fill.color = 0x2223150A
                val rect = RectF(
                    tx + pb.left * scale + 4f,
                    ty + pb.top * scale + 6f,
                    tx + pb.right * scale + 4f,
                    ty + pb.bottom * scale + 6f,
                )
                canvas.drawRect(rect, fill)
            }

            canvas.save()
            canvas.translate(tx, ty)
            canvas.scale(scale, scale)
            painter.draw(
                canvas = canvas,
                layout = layout,
                tree = tree,
                showShadows = true,
                includePosterFrame = true,
            )
            canvas.restore()
        }

        // Discreet footer attribution
        val footerSize = (minDim * 0.012f).coerceIn(7f, 13f)
        val footerBaseline = pageHeight - margin * 0.65f - footerHeight * 0.25f
        text.typeface = fonts.bodyMedium
        text.textSize = footerSize
        text.color = TreePalette.GREEN
        text.textAlign = Paint.Align.CENTER
        canvas.drawText("أُنشئ بواسطة مشجر العائلة", pageWidth / 2f, footerBaseline, text)

        text.typeface = fonts.body
        text.color = TreePalette.FAINT
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(meta.dateLabel, pageWidth - margin, footerBaseline, text)
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("${meta.personCount} أفراد • ${meta.sizeLabel}", margin, footerBaseline, text)
    }

    fun renderImage(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        layout: TreeLayout,
        meta: PrintMeta,
        fonts: TreeFonts,
        tree: FamilyTree? = null,
        artwork: TreeArtwork? = null,
    ) {
        renderPaper(
            canvas = canvas,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            layout = layout,
            meta = meta,
            fonts = fonts,
            maxTreeScale = MAX_IMAGE_SCALE,
            tree = tree,
            artwork = artwork,
        )
    }
}
