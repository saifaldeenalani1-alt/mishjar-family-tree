package com.mishjar.familytree

import android.graphics.Bitmap
import android.graphics.Canvas
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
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
 * verse cartouches, trunk medallion, limbs and info panel can be inspected with the
 * actual app drawing code and fonts.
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

        val sample = SampleData.heritageTree()
        val cases = listOf(
            sample.copy(style = TreeStyle.MEADOW_SKY) to "canvas-meadow",
            sample.copy(style = TreeStyle.HERITAGE_GOLD) to "canvas-heritage",
            sample.copy(style = TreeStyle.GEOMETRIC_TREE) to "canvas-geometric",
            tenAncestorMultiBranchTree(TreeStyle.HERITAGE_GOLD) to "canvas-organic-10anc",
            sample.copy(style = TreeStyle.RADIAL_RINGS) to "canvas-radial",
        )

        for ((tree, name) in cases) {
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

    private fun tenAncestorMultiBranchTree(style: TreeStyle): FamilyTree {
        val people = mutableListOf(
            Person(id = "t0", name = "محمد", gender = Gender.MALE),
            Person(id = "t1", name = "أحمد", gender = Gender.MALE, fatherId = "t0"),
            Person(id = "t2", name = "محمد", gender = Gender.MALE, fatherId = "t1"),
            Person(id = "t3", name = "أحمد", gender = Gender.MALE, fatherId = "t2"),
            Person(id = "t4", name = "محمد", gender = Gender.MALE, fatherId = "t3"),
            Person(id = "t5", name = "غامد", gender = Gender.MALE, fatherId = "t4"),
            Person(id = "t6", name = "راشد", gender = Gender.MALE, fatherId = "t5"),
            Person(id = "t7", name = "محمد", gender = Gender.MALE, fatherId = "t6"),
            Person(id = "t8", name = "سعيد", gender = Gender.MALE, fatherId = "t7"),
            Person(id = "t9", name = "عبد الله", gender = Gender.MALE, fatherId = "t8", spouseId = "t9s"),
            Person(id = "t9s", name = "فاطمة", gender = Gender.FEMALE, spouseId = "t9"),
            Person(id = "h1", name = "حسين", gender = Gender.MALE, fatherId = "t3"),
            Person(id = "h1_1", name = "حسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_2", name = "علي", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_3", name = "محسن", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4", name = "عمر", gender = Gender.MALE, fatherId = "h1"),
            Person(id = "h1_4_1", name = "محمد", gender = Gender.MALE, fatherId = "h1_4"),
            Person(id = "f1", name = "فهد", gender = Gender.MALE, fatherId = "t7", spouseId = "f1s"),
            Person(id = "f1s", name = "منيرة", gender = Gender.FEMALE, spouseId = "f1"),
            Person(id = "f1_1", name = "ماجد", gender = Gender.MALE, fatherId = "f1", motherId = "f1s"),
            Person(id = "f1_2", name = "شهد", gender = Gender.FEMALE, fatherId = "f1", motherId = "f1s"),
            Person(id = "a1", name = "علي", gender = Gender.MALE, fatherId = "t8"),
            Person(id = "c1", name = "سلطان", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c1s"),
            Person(id = "c1s", name = "هند", gender = Gender.FEMALE, spouseId = "c1"),
            Person(id = "c1_1", name = "بدر", gender = Gender.MALE, fatherId = "c1", motherId = "c1s"),
            Person(id = "c2", name = "محمد", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c2s"),
            Person(id = "c2s", name = "عائشة", gender = Gender.FEMALE, spouseId = "c2"),
            Person(id = "c2_1", name = "يوسف", gender = Gender.MALE, fatherId = "c2", motherId = "c2s", spouseId = "c2_1s"),
            Person(id = "c2_1s", name = "مريم", gender = Gender.FEMALE, spouseId = "c2_1"),
            Person(id = "c2_1_1", name = "آدم", gender = Gender.MALE, fatherId = "c2_1", motherId = "c2_1s"),
            Person(id = "c2_1_2", name = "لينا", gender = Gender.FEMALE, fatherId = "c2_1", motherId = "c2_1s"),
            Person(id = "c2_2", name = "هدى", gender = Gender.FEMALE, fatherId = "c2", motherId = "c2s"),
            Person(id = "c2_3", name = "عمر", gender = Gender.MALE, fatherId = "c2", motherId = "c2s", spouseId = "c2_3s"),
            Person(id = "c2_3s", name = "سلمى", gender = Gender.FEMALE, spouseId = "c2_3"),
            Person(id = "c2_3_1", name = "زيد", gender = Gender.MALE, fatherId = "c2_3", motherId = "c2_3s"),
            Person(id = "c3", name = "خالد", gender = Gender.MALE, fatherId = "t9", motherId = "t9s", spouseId = "c3s"),
            Person(id = "c3s", name = "نورة", gender = Gender.FEMALE, spouseId = "c3"),
            Person(id = "c3_1", name = "فيصل", gender = Gender.MALE, fatherId = "c3", motherId = "c3s", spouseId = "c3_1s"),
            Person(id = "c3_1s", name = "ريم", gender = Gender.FEMALE, spouseId = "c3_1"),
            Person(id = "c3_1_1", name = "تركي", gender = Gender.MALE, fatherId = "c3_1", motherId = "c3_1s"),
            Person(id = "c3_2", name = "دانة", gender = Gender.FEMALE, fatherId = "c3", motherId = "c3s"),
            Person(id = "c4", name = "سارة", gender = Gender.FEMALE, fatherId = "t9", motherId = "t9s", spouseId = "c4s"),
            Person(id = "c4s", name = "سعد", gender = Gender.MALE, spouseId = "c4"),
            Person(id = "c4_1", name = "عبد العزيز", gender = Gender.MALE, fatherId = "c4", motherId = "c4s", spouseId = "c4_1s"),
            Person(id = "c4_1s", name = "لطيفة", gender = Gender.FEMALE, spouseId = "c4_1"),
            Person(id = "c4_1_1", name = "جود", gender = Gender.FEMALE, fatherId = "c4_1", motherId = "c4_1s"),
            Person(id = "c4_2", name = "لمى", gender = Gender.FEMALE, fatherId = "c4", motherId = "c4s"),
        )
        return FamilyTree(
            id = "ten-anc-${style.name.lowercase()}",
            title = "شجرة عائلة الغامدي",
            description = "تفرع أفقي متناوب للأغصان مع تسلسل الأجداد على الجذع",
            rootPersonId = "t0",
            trunkPersonIds = (0..9).map { "t$it" },
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            persons = people,
            style = style,
        )
    }
}
