package com.mishjar.familytree

import android.graphics.Bitmap
import android.graphics.Canvas
import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.BranchStyle
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.ColorDistinctionMode
import com.mishjar.familytree.data.DesignConfig
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.NodeTransform
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.LayoutTransformApplier
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.TreePainter
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.system.measureNanoTime

/**
 * Generates high-resolution v5.0 "After" previews (including the 50-person دلة علي family
 * matching the user's screenshots) and measures real layout, transform, and partial-draw
 * performance across small (15p), medium (50p), large (500p), and huge (1000p) trees.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class V5ShowcasePreviewTest {

    private fun dalaAliTree(): FamilyTree {
        val people = mutableListOf(
            Person(id = "r", name = "حميد", gender = Gender.MALE),
            Person(id = "s0", name = "سالم", gender = Gender.MALE, fatherId = "r"),
            Person(id = "t", name = "طالب", gender = Gender.MALE, fatherId = "r"),
            Person(id = "k", name = "خزعل", gender = Gender.MALE, fatherId = "r"),
            Person(id = "q", name = "قاسم", gender = Gender.MALE, fatherId = "r"),
            Person(id = "ra", name = "راغب", gender = Gender.MALE, fatherId = "r"),
            // طالب branch
            Person(id = "t_ah", name = "أحمد", gender = Gender.MALE, fatherId = "t"),
            Person(id = "t_ah_ib", name = "إبراهيم", gender = Gender.MALE, fatherId = "t_ah"),
            Person(id = "t_ah_ib_is", name = "إسحاق", gender = Gender.MALE, fatherId = "t_ah_ib"),
            Person(id = "t_ah_sd", name = "سيف الدين", gender = Gender.MALE, fatherId = "t_ah"),
            Person(id = "t_ah_sd_mu", name = "محمد", gender = Gender.MALE, fatherId = "t_ah_sd"),
            Person(id = "t_ah_sd_mh", name = "مهند", gender = Gender.MALE, fatherId = "t_ah_sd"),
            Person(id = "t_sd", name = "صلاح الدين", gender = Gender.MALE, fatherId = "t"),
            Person(id = "t_sd_mu", name = "محمد", gender = Gender.MALE, fatherId = "t_sd"),
            Person(id = "t_sd_ms", name = "مصطفى", gender = Gender.MALE, fatherId = "t_sd"),
            Person(id = "t_am", name = "عبد المجيد", gender = Gender.MALE, fatherId = "t"),
            Person(id = "t_am_h1", name = "حسن", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_ab", name = "أبو بكر", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_hs", name = "حسين", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_hz", name = "حمزة", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_cb", name = "عباس", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_ot", name = "عثمان", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_al", name = "علي", gender = Gender.MALE, fatherId = "t_am"),
            Person(id = "t_am_al_hz", name = "حمزة", gender = Gender.MALE, fatherId = "t_am_al"),
            // خزعل branch
            Person(id = "k_hd", name = "حيدر", gender = Gender.MALE, fatherId = "k"),
            Person(id = "k_hd_om", name = "عمر", gender = Gender.MALE, fatherId = "k_hd"),
            Person(id = "k_hs", name = "حسام", gender = Gender.MALE, fatherId = "k"),
            Person(id = "k_jf", name = "جعفر", gender = Gender.MALE, fatherId = "k"),
            Person(id = "k_as", name = "عبد السلام", gender = Gender.MALE, fatherId = "k"),
            Person(id = "k_aq", name = "عقيل", gender = Gender.MALE, fatherId = "k"),
            // قاسم branch
            Person(id = "q_hz", name = "حازم", gender = Gender.MALE, fatherId = "q"),
            Person(id = "q_hz_mu", name = "محمد", gender = Gender.MALE, fatherId = "q_hz"),
            Person(id = "q_hz_ys", name = "ياسين", gender = Gender.MALE, fatherId = "q_hz_mu"),
            Person(id = "q_hz_ys_hz", name = "حازم", gender = Gender.MALE, fatherId = "q_hz_ys"),
            Person(id = "q_hz_qa", name = "قاسم", gender = Gender.MALE, fatherId = "q_hz_mu"),
            Person(id = "q_ahm", name = "عبد الحميد", gender = Gender.MALE, fatherId = "q"),
            Person(id = "q_ahm_ms", name = "مصطفى", gender = Gender.MALE, fatherId = "q_ahm"),
            Person(id = "q_ahm_mu", name = "محمد", gender = Gender.MALE, fatherId = "q_ahm"),
            Person(id = "q_ahm_ar", name = "عبد الرحمن", gender = Gender.MALE, fatherId = "q_ahm"),
            Person(id = "q_gh", name = "غانم", gender = Gender.MALE, fatherId = "q"),
            Person(id = "q_gh_al", name = "عبد الله", gender = Gender.MALE, fatherId = "q_gh"),
            Person(id = "q_gh_rg", name = "راغب", gender = Gender.MALE, fatherId = "q_gh"),
            // راغب branch
            Person(id = "ra_mh", name = "محمود", gender = Gender.MALE, fatherId = "ra"),
            Person(id = "ra_mh_sh", name = "شاكر", gender = Gender.MALE, fatherId = "ra_mh"),
            Person(id = "ra_mh_mu", name = "محمد", gender = Gender.MALE, fatherId = "ra_mh"),
            Person(id = "ra_mh_ah", name = "أحمد", gender = Gender.MALE, fatherId = "ra_mh"),
        )
        return FamilyTree(
            id = "dala-ali-v5",
            title = "دلة علي",
            description = "مشجر عائلي فني بأغصان طبيعية منحنية",
            rootPersonId = "r",
            trunkPersonIds = listOf("r"),
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            persons = people,
            style = TreeStyle.MEADOW_SKY,
        )
    }

    private fun syntheticTree(count: Int, id: String): FamilyTree {
        val people = ArrayList<Person>(count)
        people += Person(id = "p0", name = "محمد", gender = Gender.MALE)
        val queue = ArrayDeque<Int>()
        queue.add(0)
        var next = 1
        while (next < count && queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            val fan = if (parent == 0) 5 else 3
            repeat(fan) {
                if (next >= count) return@repeat
                val idx = next++
                people += Person(
                    id = "p$idx",
                    name = if (idx % 3 == 0) "سارة" else "أحمد $idx",
                    gender = if (idx % 3 == 0) Gender.FEMALE else Gender.MALE,
                    fatherId = "p$parent",
                )
                queue.add(idx)
            }
        }
        return FamilyTree(
            id = id,
            title = "عائلة اختبار ($count)",
            rootPersonId = "p0",
            trunkPersonIds = listOf("p0"),
            persons = people,
            style = TreeStyle.MEADOW_SKY,
        )
    }

    @Test
    fun renderAfterPreviewsAndBenchmarks() {
        val context = RuntimeEnvironment.getApplication()
        val fonts = TreeFonts.get(context)
        val artwork = TreeArtwork.get(context)
        val painter = TreePainter(fonts, artwork)
        val outDir = File("build/preview/v5-after").apply { mkdirs() }

        val dala = dalaAliTree()
        val renders = listOf(
            "after-dala-meadow" to CanvasOps.applyTemplate(dala, TreeStyle.MEADOW_SKY),
            "after-dala-heritage" to CanvasOps.applyTemplate(dala, TreeStyle.HERITAGE_GOLD),
            "after-dala-modern" to CanvasOps.applyTemplate(dala, TreeStyle.CLASSIC_PARCHMENT),
            "after-dala-islamic" to CanvasOps.applyTemplate(dala, TreeStyle.ISLAMIC_CALLIGRAPHIC),
            "after-dala-horizontal" to CanvasOps.applyTemplate(dala, TreeStyle.HORIZONTAL_FAMILY),
            "after-dala-flower-gender" to dala.copy(
                style = TreeStyle.MEADOW_SKY,
                design = DesignConfig(
                    nodeShape = NodeShape.FLOWER,
                    distinctionMode = ColorDistinctionMode.BY_GENDER,
                    branchStyle = BranchStyle.ORNATE_CURVED,
                    backgroundStyle = BackgroundStyle.IVORY_GOLD,
                ),
            ),
        )

        for ((name, tree) in renders) {
            val layout = TreeLayoutEngine.build(tree)
            val pb = layout.posterBounds
            val maxSide = 1600f
            val scale = (maxSide / maxOf(pb.width, pb.height)).coerceAtMost(1f)
            val w = (pb.width * scale).toInt().coerceAtLeast(100)
            val h = (pb.height * scale).toInt().coerceAtLeast(100)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-pb.left, -pb.top)
            painter.draw(canvas = canvas, layout = layout, tree = tree)
            val out = File(outDir, "$name.png")
            FileOutputStream(out).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 96, fos) }
            bmp.recycle()
            println("V5 PREVIEW: ${out.name} (${w}x$h) cards=${layout.cards.size}")
        }

        // Benchmarks
        val small = syntheticTree(15, "bench-15")
        val t50 = dala
        val t500 = syntheticTree(500, "bench-500")
        val t1000 = syntheticTree(1000, "bench-1000")

        fun ms(block: () -> Unit): Double = measureNanoTime(block) / 1_000_000.0

        val b15 = ms { TreeLayoutEngine.build(small) }
        val b50 = ms { TreeLayoutEngine.build(t50) }
        var layout500 = TreeLayoutEngine.build(t500)
        val b500 = ms { layout500 = TreeLayoutEngine.build(t500) }
        var layout1000 = TreeLayoutEngine.build(t1000)
        val b1000 = ms { layout1000 = TreeLayoutEngine.build(t1000) }
        val b1000Horiz = ms { TreeLayoutEngine.build(t1000.copy(style = TreeStyle.HORIZONTAL_FAMILY)) }

        val dragMap = mapOf("p25" to NodeTransform(dx = 80f, dy = -40f, scale = 1.15f, rotationDeg = 8f))
        val d500 = ms { LayoutTransformApplier.apply(layout500, dragMap, avoidCollisions = false) }
        val d1000 = ms { LayoutTransformApplier.apply(layout1000, dragMap, avoidCollisions = false) }

        val bmp = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val activeSet = setOf("p25")
        val p500 = ms { painter.drawActiveNodesLayer(c, layout500, t500, activeSet, activeSet) }
        val p1000 = ms { painter.drawActiveNodesLayer(c, layout1000, t1000, activeSet, activeSet) }
        bmp.recycle()

        println("V5 BENCH layout 15p (MEADOW) = %.2f ms".format(b15))
        println("V5 BENCH layout 50p (dala ali / MEADOW) = %.2f ms".format(b50))
        println("V5 BENCH layout 500p (MEADOW) = %.2f ms".format(b500))
        println("V5 BENCH layout 1000p (MEADOW) = %.2f ms".format(b1000))
        println("V5 BENCH layout 1000p (HORIZONTAL) = %.2f ms".format(b1000Horiz))
        println("V5 BENCH incremental drag 1 node / 500p = %.3f ms".format(d500))
        println("V5 BENCH incremental drag 1 node / 1000p = %.3f ms".format(d1000))
        println("V5 BENCH partial overlay draw 1 node / 500p = %.3f ms".format(p500))
        println("V5 BENCH partial overlay draw 1 node / 1000p = %.3f ms".format(p1000))

        assertTrue("500p incremental drag too slow: $d500 ms", d500 < 50.0)
        assertTrue("1000p incremental drag too slow: $d1000 ms", d1000 < 80.0)
    }
}
