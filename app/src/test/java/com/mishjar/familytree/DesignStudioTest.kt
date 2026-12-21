package com.mishjar.familytree

import android.graphics.Bitmap
import android.graphics.Canvas
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.BranchStyle
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.ColorDistinctionMode
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.FrameStyle
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.TreePainter
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DesignStudioTest {

    @Test
    fun legacyJsonWithoutNewFieldsDecodesCleanly() {
        val legacyJson = """
            {
              "id": "legacy-1",
              "title": "شجرة قديمة",
              "rootPersonId": "r1",
              "persons": [
                {"id": "r1", "name": "محمد", "gender": "MALE"}
              ],
              "style": "HERITAGE_GOLD"
            }
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString(FamilyTree.serializer(), legacyJson)
        assertEquals("legacy-1", decoded.id)
        assertEquals(TreeStyle.HERITAGE_GOLD, decoded.style)
        assertTrue(decoded.nodeTransforms.isEmpty())
        assertTrue(decoded.groups.isEmpty())
        assertTrue(decoded.nodeStyles.isEmpty())
        assertEquals(NodeShape.AUTO, decoded.design.nodeShape)
    }

    @Test
    fun allEightTemplatesBuildValidLayoutsWithoutNaN() {
        val base = SampleData.heritageTree()
        TreeStyle.entries.forEach { style ->
            val t = CanvasOps.applyTemplate(base, style)
            val layout = TreeLayoutEngine.build(t)
            assertFalse("Empty layout for $style", layout.isEmpty)
            assertEquals("Card count mismatch for $style", t.persons.size, layout.cards.size)
            layout.cards.forEach { c ->
                assertFalse("NaN x in $style", c.x.isNaN())
                assertFalse("NaN y in $style", c.y.isNaN())
                assertTrue("Invalid width in $style", c.width > 0f)
                assertTrue("Invalid height in $style", c.height > 0f)
            }
        }
    }

    @Test
    fun allNodeShapesDistinctionModesAndLayeredDrawRenderCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val fonts = TreeFonts.get(context)
        val artwork = TreeArtwork.get(context)
        val painter = TreePainter(fonts, artwork)
        val base = SampleData.heritageTree()

        val bmp = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        NodeShape.entries.forEach { shape ->
            val t = base.copy(
                design = DesignConfig(
                    nodeShape = shape,
                    distinctionMode = ColorDistinctionMode.entries[shape.ordinal % ColorDistinctionMode.entries.size],
                    branchStyle = BranchStyle.entries[shape.ordinal % BranchStyle.entries.size],
                    backgroundStyle = BackgroundStyle.entries[shape.ordinal % BackgroundStyle.entries.size],
                    frameStyle = FrameStyle.entries[shape.ordinal % FrameStyle.entries.size],
                ),
            )
            val layout = TreeLayoutEngine.build(t)
            canvas.save()
            canvas.scale(600f / layout.posterBounds.width, 800f / layout.posterBounds.height)
            painter.drawBackdropLayer(canvas, layout, t)
            painter.drawTreeContentLayer(canvas, layout, t, excludedPersonIds = setOf(layout.cards.last().person.id))
            painter.drawActiveNodesLayer(canvas, layout, t, activePersonIds = setOf(layout.cards.last().person.id))
            canvas.restore()
        }
        bmp.recycle()
    }
}
