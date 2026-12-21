package com.mishjar.familytree.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.mishjar.familytree.R
import com.mishjar.familytree.data.DateUtils
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.TreeTransfer
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayout
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PngEstimate(
    val page: PageSize,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val effectiveDpi: Int,
    val capped: Boolean,
)

object TreeExporter {

    private const val MAX_PNG_PIXELS = 36_000_000.0
    private const val MAX_PNG_DIMENSION = 14_000f
    private const val PRINT_EXPORT_DIR = "exports"

    fun pdfFileName(tree: FamilyTree, options: PrintOptions): String =
        "${safeFileBase(tree)}-${options.paper.label}.pdf"

    fun pngFileName(tree: FamilyTree, dpi: Int): String =
        "${safeFileBase(tree)}-${dpi}dpi.png"

    fun svgFileName(tree: FamilyTree): String =
        "${safeFileBase(tree)}.svg"

    fun writeSvgToUri(
        context: Context,
        uri: Uri,
        tree: FamilyTree,
        layout: TreeLayout,
        paper: PaperSize? = null,
        landscape: Boolean = false,
    ) {
        val svg = SvgExporter.buildSvg(tree, layout, paper, landscape)
        context.contentResolver.openOutputStream(uri)?.use { output ->
            output.write(svg.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream")
    }

    fun shareSvg(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        paper: PaperSize? = null,
        landscape: Boolean = false,
    ): Uri {
        val file = exportFile(context, svgFileName(tree))
        file.writeText(SvgExporter.buildSvg(tree, layout, paper, landscape), Charsets.UTF_8)
        return fileUri(context, file)
    }

    fun renderPreviewBitmap(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        options: PrintOptions,
        maxSidePx: Int = 560,
    ): Bitmap {
        val pageSize = options.paper.pageSize(options.landscape)
        val ratio = pageSize.width / pageSize.height.coerceAtLeast(1f)
        val w = if (ratio >= 1f) maxSidePx else (maxSidePx * ratio).roundToInt().coerceAtLeast(80)
        val h = if (ratio >= 1f) (maxSidePx / ratio).roundToInt().coerceAtLeast(80) else maxSidePx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scale = w / pageSize.width
        canvas.scale(scale, scale)
        val fonts = TreeFonts.get(context.applicationContext)
        val artwork = TreeArtwork.get(context.applicationContext)
        val meta = metaFor(tree, layout, pdfSizeLabel(options))
        PageComposer.renderPaper(canvas, pageSize.width, pageSize.height, layout, meta, fonts, tree = tree, artwork = artwork)
        return bmp
    }

    fun safeFileBase(tree: FamilyTree): String {
        val cleaned = tree.title.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), "-")
            .trim('-', '.', ' ')
        return cleaned.ifBlank { "family-tree" }.take(64)
    }

    fun metaFor(tree: FamilyTree, layout: TreeLayout, sizeLabel: String): PrintMeta = PrintMeta(
        title = tree.title,
        description = tree.description,
        personCount = tree.persons.size,
        generationCount = layout.generationCount.coerceAtLeast(1),
        dateLabel = DateUtils.fullDate(),
        sizeLabel = sizeLabel,
    )

    fun pdfSizeLabel(options: PrintOptions): String =
        "${options.paper.label} • ${options.paper.centimeterLabel(options.landscape)}"

    fun createPdfDocument(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        options: PrintOptions,
    ): PdfDocument {
        val pageSize = options.paper.pageSize(options.landscape)
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(
            pageSize.width.roundToInt(),
            pageSize.height.roundToInt(),
            1,
        ).create()
        val page = document.startPage(pageInfo)
        val fonts = TreeFonts.get(context.applicationContext)
        val artwork = TreeArtwork.get(context.applicationContext)
        val meta = metaFor(tree, layout, pdfSizeLabel(options))
        PageComposer.renderPaper(page.canvas, pageSize.width, pageSize.height, layout, meta, fonts, tree = tree, artwork = artwork)
        document.finishPage(page)
        return document
    }

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        tree: FamilyTree,
        layout: TreeLayout,
        options: PrintOptions,
    ) {
        val document = createPdfDocument(context, tree, layout, options)
        try {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                document.writeTo(output)
            } ?: error("Unable to open output stream")
        } finally {
            document.close()
        }
    }

    fun sharePdf(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        options: PrintOptions,
    ): Uri {
        val file = exportFile(context, pdfFileName(tree, options))
        val document = createPdfDocument(context, tree, layout, options)
        try {
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return fileUri(context, file)
    }

    fun estimatePng(layout: TreeLayout, dpi: Int): PngEstimate {
        val page = PageComposer.autoPageSize(layout)
        var scale = dpi / 72f
        val requested = scale
        if (page.width * page.height * scale * scale > MAX_PNG_PIXELS) {
            scale = sqrt(MAX_PNG_PIXELS / (page.width * page.height.toDouble())).toFloat()
        }
        if (page.width * scale > MAX_PNG_DIMENSION) {
            scale = min(scale, MAX_PNG_DIMENSION / page.width)
        }
        if (page.height * scale > MAX_PNG_DIMENSION) {
            scale = min(scale, MAX_PNG_DIMENSION / page.height)
        }
        var pxW = (page.width * scale).roundToInt().coerceIn(1, MAX_PNG_DIMENSION.toInt())
        var pxH = (page.height * scale).roundToInt().coerceIn(1, MAX_PNG_DIMENSION.toInt())
        if (pxW.toLong() * pxH.toLong() > MAX_PNG_PIXELS.toLong()) {
            pxW = kotlin.math.floor(page.width * scale.toDouble()).toInt().coerceAtLeast(1)
            pxH = kotlin.math.floor(page.height * scale.toDouble()).toInt().coerceAtLeast(1)
        }
        val effectiveDpi = (scale * 72f).roundToInt()
        return PngEstimate(
            page = page,
            pixelWidth = pxW,
            pixelHeight = pxH,
            effectiveDpi = effectiveDpi,
            capped = scale < requested - 0.001f,
        )
    }

    fun renderPngBitmap(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        dpi: Int,
    ): Bitmap {
        val estimate = estimatePng(layout, dpi)
        val bitmap = Bitmap.createBitmap(
            estimate.pixelWidth,
            estimate.pixelHeight,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        val scale = estimate.pixelWidth / estimate.page.width
        canvas.scale(scale, scale)
        val fonts = TreeFonts.get(context.applicationContext)
        val artwork = TreeArtwork.get(context.applicationContext)
        val meta = metaFor(
            tree,
            layout,
            "PNG • ${estimate.effectiveDpi} DPI",
        )
        PageComposer.renderImage(canvas, estimate.page.width, estimate.page.height, layout, meta, fonts, tree = tree, artwork = artwork)
        return bitmap
    }

    fun writePngToUri(
        context: Context,
        uri: Uri,
        tree: FamilyTree,
        layout: TreeLayout,
        dpi: Int,
    ) {
        val bitmap = renderPngBitmap(context, tree, layout, dpi)
        try {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    error("Unable to encode PNG")
                }
            } ?: error("Unable to open output stream")
        } finally {
            bitmap.recycle()
        }
    }

    fun sharePng(
        context: Context,
        tree: FamilyTree,
        layout: TreeLayout,
        dpi: Int,
    ): Uri {
        val file = exportFile(context, pngFileName(tree, dpi))
        val bitmap = renderPngBitmap(context, tree, layout, dpi)
        try {
            file.outputStream().use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    error("Unable to encode PNG")
                }
            }
        } finally {
            bitmap.recycle()
        }
        return fileUri(context, file)
    }

    fun jsonFileName(tree: FamilyTree): String =
        "${safeFileBase(tree)}.mishjar.json"

    fun writeTreeJsonToUri(context: Context, uri: Uri, tree: FamilyTree) {
        val payload = TreeTransfer.encode(tree)
        context.contentResolver.openOutputStream(uri)?.use { output ->
            output.write(payload.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream")
    }

    fun shareTreeJsonFile(context: Context, tree: FamilyTree): Uri {
        val file = exportFile(context, jsonFileName(tree))
        file.writeText(TreeTransfer.encode(tree), Charsets.UTF_8)
        return fileUri(context, file)
    }

    fun readTextFromUri(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Unable to open input stream")

    fun shareIntent(context: Context, uri: Uri, mimeType: String, subject: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = android.content.ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun print(context: Context, tree: FamilyTree, layout: TreeLayout, options: PrintOptions) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attributes = PrintAttributes.Builder()
            .setMediaSize(options.paper.mediaSize(options.landscape))
            .setResolution(PrintAttributes.Resolution("mishjar-pdf", "PDF", 300, 300))
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(
            context.getString(R.string.print_job_name, tree.title),
            TreePrintAdapter(context, tree, layout, options),
            attributes,
        )
    }

    private fun exportFile(context: Context, fileName: String): File {
        val directory = File(context.cacheDir, PRINT_EXPORT_DIR)
        if (!directory.exists()) directory.mkdirs()
        return File(directory, fileName)
    }

    private fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private class TreePrintAdapter(
    private val context: Context,
    private val tree: FamilyTree,
    private val layout: TreeLayout,
    private val options: PrintOptions,
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: android.os.CancellationSignal?,
        callback: LayoutResultCallback,
        extras: android.os.Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("mishjar-${options.paper.label}.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: android.os.CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        try {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            val document = TreeExporter.createPdfDocument(context, tree, layout, options)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(destination).use { output ->
                    document.writeTo(output)
                }
            } finally {
                document.close()
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message)
        }
    }
}

private fun PaperSize.mediaSize(landscape: Boolean): PrintAttributes.MediaSize {
    val base = when (this) {
        PaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
        PaperSize.A3 -> PrintAttributes.MediaSize.ISO_A3
        PaperSize.A2 -> PrintAttributes.MediaSize.ISO_A2
        PaperSize.A1 -> PrintAttributes.MediaSize.ISO_A1
        PaperSize.A0 -> PrintAttributes.MediaSize.ISO_A0
        PaperSize.CM_70x100 -> PrintAttributes.MediaSize("MISHJAR_70X100", "70×100 cm", 27559, 39370)
        PaperSize.CM_100x70 -> PrintAttributes.MediaSize("MISHJAR_100X70", "100×70 cm", 39370, 27559)
    }
    return if (landscape) base.asLandscape() else base.asPortrait()
}
