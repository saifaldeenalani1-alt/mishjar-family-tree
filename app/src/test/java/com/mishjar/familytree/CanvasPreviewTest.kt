package com.mishjar.familytree

import android.graphics.Bitmap
import android.graphics.Canvas
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.TreePainter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the real [TreePainter] canvas (android.graphics via Robolectric native
 * graphics) and writes PNG files to `app/build/preview/canvas/` so the ornate frame,
 * verse cartouches, trunk medallion, foliage leaves and info panel can be inspected
 * with the actual app drawing code and fonts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CanvasPreviewTest {

    @Test
    fun renderTreePainterPngs() {
        val context = RuntimeEnvironment.getApplication()
        val fonts = TreeFonts.get(context)
        val artwork = TreeArtwork.get(context)
        val painter = TreePainter(fonts, artwork)
        val outDir = File("build/preview/canvas").apply { mkdirs() }

        val cases = listOf(
            TreeStyle.MEADOW_SKY to "canvas-meadow",
            TreeStyle.HERITAGE_GOLD to "canvas-heritage",
            TreeStyle.GEOMETRIC_TREE to "canvas-geometric",
        )

        for ((style, name) in cases) {
            val tree = SampleData.heritageTree().copy(style = style)
            val layout = TreeLayoutEngine.build(tree)
            val w = layout.posterBounds.width.toInt()
            val h = layout.posterBounds.height.toInt()
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            painter.draw(canvas = canvas, layout = layout, tree = tree)

            val out = File(outDir, "$name.png")
            FileOutputStream(out).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmap.recycle()
            println("canvas preview: ${out.absolutePath} (${w}x$h)")
        }
    }
}
