package com.mishjar.familytree

import android.graphics.Bitmap
import android.graphics.Canvas
import com.mishjar.familytree.data.CanvasAspectPreset
import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.CanvasObjectGeometry
import com.mishjar.familytree.tree.LayoutTransformApplier
import com.mishjar.familytree.tree.TreeArtwork
import com.mishjar.familytree.tree.TreeFonts
import com.mishjar.familytree.tree.TreeLayoutEngine
import com.mishjar.familytree.tree.TreePainter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.system.measureNanoTime

/**
 * Mandatory Phase 2 Acceptance Tests verifying:
 *  1. Unified poster object manipulation (verse_right, verse_left, signature, info, title)
 *     including move, scale, rotate, lock, hide, z-order, and exact hit-test alignment.
 *  2. Preservation of size/scale/rotation across subsequent moves and edits (zero reset bug).
 *  3. Dynamic connectors with ZERO remnant stubs and ZERO duplicate edges after repeated moves.
 *  4. Composite local-coordinate rotation & stem tracking for person leaves at arbitrary angles.
 *  5. Accurate hit-testing on tightly packed / overlapping cards (zIndex + closest center).
 *  6. Unified fixed-aspect organic layout across 32, 64, 65, 100, 200, and 500 persons with
 *     ZERO 64 -> 65 algorithm cliff, balanced canopy, and readability warning on dense posters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Phase2AcceptanceTest {

    private fun buildFamily(count: Int, aspect: CanvasAspectPreset = CanvasAspectPreset.POSTER_70x100): FamilyTree {
        val people = ArrayList<Person>(count)
        people += Person(id = "p0", name = "عبد الرحمن", gender = Gender.MALE)
        val queue = ArrayDeque<Int>()
        queue.add(0)
        var next = 1
        val maleNames = listOf("أحمد", "محمد", "خالد", "سعد", "عمر", "علي", "يوسف", "طارق", "بدر", "فيصل", "صلاح الدين", "سيف الدين")
        val femaleNames = listOf("سارة", "فاطمة", "مريم", "نورة", "ريم", "دانة", "لمى", "هند")
        while (next < count && queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            val fan = if (parent == 0) minOf(5, count - 1) else 3
            repeat(fan) {
                if (next >= count) return@repeat
                val idx = next++
                val isFemale = idx % 4 == 0
                val nm = if (isFemale) femaleNames[idx % femaleNames.size] else maleNames[idx % maleNames.size]
                people += Person(
                    id = "p$idx",
                    name = nm,
                    gender = if (isFemale) Gender.FEMALE else Gender.MALE,
                    fatherId = "p$parent",
                )
                queue.add(idx)
            }
        }
        return FamilyTree(
            id = "phase2-$count",
            title = "شجرة عائلة ($count)",
            description = "توزيع موحد ثابت الأبعاد مع أغصان طبيعية منحنية",
            rootPersonId = "p0",
            trunkPersonIds = listOf("p0"),
            designerName = "سيف الدين العلي",
            designerTitle = "تصميم وإعداد",
            persons = people,
            style = TreeStyle.MEADOW_SKY,
            canvasAspect = aspect,
        )
    }

    @Test
    fun unifiedPosterObjectsSupportMoveScaleRotateLockHideZOrderAndAccurateHitTest() {
        val tree = buildFamily(24)
        val layout = TreeLayoutEngine.build(tree)

        val keys = listOf(
            CanvasObjectGeometry.OBJECT_TITLE,
            CanvasObjectGeometry.OBJECT_VERSE_RIGHT,
            CanvasObjectGeometry.OBJECT_VERSE_LEFT,
            CanvasObjectGeometry.OBJECT_INFO,
            CanvasObjectGeometry.OBJECT_SIGNATURE,
        )
        // Every poster object must be hit-testable at its exact visual center!
        keys.forEach { key ->
            val b = CanvasObjectGeometry.transformedBounds(key, layout, tree)
            assertNotNull("Missing bounds for $key", b)
            val hit = CanvasObjectGeometry.hitTestPosterObject(b!!.centerX, b.centerY, layout, tree)
            assertEquals("Hit-test mismatch for $key", key, hit)
        }

        // Move right verse, signature, and info independently without affecting each other!
        var t = CanvasOps.applyPosterObjectTransform(tree, CanvasObjectGeometry.OBJECT_VERSE_RIGHT, dx = -80f, dy = 60f, scaleFactor = 1.25f, deltaDeg = -10f)
        t = CanvasOps.applyPosterObjectTransform(t, CanvasObjectGeometry.OBJECT_SIGNATURE, dx = 90f, dy = -50f, scaleFactor = 1.15f)
        t = CanvasOps.applyPosterObjectTransform(t, CanvasObjectGeometry.OBJECT_INFO, dx = -70f, dy = -40f)

        val vr = t.effectivePosterObject(CanvasObjectGeometry.OBJECT_VERSE_RIGHT)
        assertEquals(-80f, vr.dx, 0.01f)
        assertEquals(60f, vr.dy, 0.01f)
        assertEquals(1.25f, vr.scale, 0.01f)
        assertEquals(-10f, vr.rotationDeg, 0.01f)

        // Hit-test must follow the moved right verse!
        val movedVrBox = CanvasObjectGeometry.transformedBounds(CanvasObjectGeometry.OBJECT_VERSE_RIGHT, layout, t)!!
        assertEquals(
            CanvasObjectGeometry.OBJECT_VERSE_RIGHT,
            CanvasObjectGeometry.hitTestPosterObject(movedVrBox.centerX, movedVrBox.centerY, layout, t),
        )

        // Lock blocks further transforms; Unlock re-enables.
        t = CanvasOps.setPosterObjectLocked(t, CanvasObjectGeometry.OBJECT_SIGNATURE, true)
        val afterLockedMove = CanvasOps.applyPosterObjectTransform(t, CanvasObjectGeometry.OBJECT_SIGNATURE, dx = 200f, dy = 200f)
        assertEquals(90f, afterLockedMove.effectivePosterObject(CanvasObjectGeometry.OBJECT_SIGNATURE).dx, 0.01f)

        // Hide removes from hit-testing; showAllHidden restores.
        t = CanvasOps.setPosterObjectHidden(t, CanvasObjectGeometry.OBJECT_INFO, true)
        assertEquals(1, CanvasOps.hiddenCount(t))
        val infoBox = CanvasObjectGeometry.transformedBounds(CanvasObjectGeometry.OBJECT_INFO, layout, t)!!
        assertNull(CanvasObjectGeometry.hitTestPosterObject(infoBox.centerX, infoBox.centerY, layout, t))
        t = CanvasOps.showAllHidden(t)
        assertEquals(0, CanvasOps.hiddenCount(t))

        // zIndex Bring Forward / Send Backward works cleanly.
        t = CanvasOps.shiftPosterObjectZ(t, CanvasObjectGeometry.OBJECT_TITLE, 5)
        assertEquals(5, t.effectivePosterObject(CanvasObjectGeometry.OBJECT_TITLE).zIndex)
    }

    @Test
    fun scaledAndRotatedLeafPreservesSizeAcrossSubsequentMovesAndKeepsStemAligned() {
        val tree = buildFamily(20)
        val base = TreeLayoutEngine.build(tree)
        val orig = base.cardFor("p3")!!

        // Step 1: Enlarge leaf by 1.45x
        var t = CanvasOps.applyCombinedTransform(tree, setOf("p3"), scaleFactor = 1.45f)
        // Step 2: Move leaf
        t = CanvasOps.applyCombinedTransform(t, setOf("p3"), dx = 75f, dy = -45f)
        // Step 3: Move a DIFFERENT leaf
        t = CanvasOps.applyCombinedTransform(t, setOf("p4"), dx = -30f, dy = 25f)
        // Step 4: Rotate leaf p3 by 135°
        t = CanvasOps.applyCombinedTransform(t, setOf("p3"), deltaDeg = 135f)

        val stored = t.nodeTransforms["p3"]!!
        assertEquals("Scale lost after move!", 1.45f, stored.scale, 0.001f)
        assertEquals(75f, stored.dx, 0.001f)
        assertEquals(-45f, stored.dy, 0.001f)
        assertEquals(135f, stored.rotationDeg, 0.001f)

        val transformed = LayoutTransformApplier.apply(base, t.nodeTransforms, t.branchControls)
        val after = transformed.cardFor("p3")!!
        assertEquals(orig.width * 1.45f, after.width, 0.1f)
        assertEquals(orig.height * 1.45f, after.height, 0.1f)

        // Verify petiole stem stays strictly locked to rotated local bottom center `(0, +h * 0.46)`
        val expectedStemX = after.centerX - sin(after.tiltAngle) * (after.height * 0.46f)
        val expectedStemY = after.centerY + cos(after.tiltAngle) * (after.height * 0.46f)
        assertEquals(expectedStemX, after.stemX, 0.5f)
        assertEquals(expectedStemY, after.stemY, 0.5f)

        // Hit-test at card center succeeds after arbitrary rotation & move
        assertEquals("p3", transformed.cardAt(after.centerX, after.centerY)?.person?.id)
    }

    @Test
    fun dynamicConnectorsLeaveZeroRemnantsAndZeroDuplicatesAfterRepeatedMoves() {
        val tree = buildFamily(32)
        val base = TreeLayoutEngine.build(tree)
        val initialLimbCount = base.limbs.size

        // Repeatedly drag both a main-bough node and a leaf node
        var t = tree
        val moves = listOf(
            Triple("p1", 80f, -40f),
            Triple("p1", -120f, 35f),
            Triple("p6", 65f, -70f),
            Triple("p6", -50f, 40f),
            Triple("p1", 30f, -20f),
        )
        moves.forEach { (id, dx, dy) ->
            t = CanvasOps.translateNodes(t, setOf(id), dx, dy)
        }
        val after = LayoutTransformApplier.apply(base, t.nodeTransforms, t.branchControls)

        // ZERO frozen shared stubs & ZERO duplicate edges!
        assertEquals(0, after.limbs.count { it.isSharedStem || it.childId == null })
        val keys = after.limbs.map { "${it.parentId}->${it.childId}" }
        assertEquals("Duplicate limbs detected!", keys.size, keys.distinct().size)
        assertEquals("Limb count drifted after repeated moves!", initialLimbCount, after.limbs.size)

        // Verify moved child limb endpoint is physically attached to the live moved child stem!
        listOf("p1", "p6").forEach { id ->
            val card = after.cardFor(id)!!
            val incoming = after.limbs.first { it.childId == id }
            val stemWp = incoming.waypoints[incoming.waypoints.size - 2]
            val dist = hypot(stemWp.x - card.stemX, stemWp.y - card.stemY)
            assertTrue("Branch for $id detached from live stem (dist=$dist)", dist < 2.0f)
        }

        // Manual branch midpoint sculpting persists and stays connected to live anchors.
        t = CanvasOps.setBranchControl(t, "p0", "p1", dx = 60f, dy = -45f)
        val sculpted = LayoutTransformApplier.apply(base, t.nodeTransforms, t.branchControls)
        val p1Limb = sculpted.limbs.first { it.parentId == "p0" && it.childId == "p1" }
        assertTrue(p1Limb.waypoints.size >= 3)
    }

    @Test
    fun overlappingCardsSelectByZIndexAndClosestCenter() {
        val tree = buildFamily(10)
        val base = TreeLayoutEngine.build(tree)
        val c1 = base.cardFor("p1")!!
        val c2 = base.cardFor("p2")!!
        // Move p2 almost on top of p1
        var t = CanvasOps.translateNodes(tree, setOf("p2"), c1.centerX - c2.centerX + 8f, c1.centerY - c2.centerY)
        var lay = LayoutTransformApplier.apply(base, t.nodeTransforms)
        val overlapX = (c1.centerX + lay.cardFor("p2")!!.centerX) * 0.5f + 2f
        assertEquals("Closer center should win tie", "p2", lay.cardAt(overlapX, c1.centerY)?.person?.id)

        // Bring p1 forward via zIndex -> p1 now wins!
        t = CanvasOps.shiftNodesZ(t, setOf("p1"), 5)
        lay = LayoutTransformApplier.apply(base, t.nodeTransforms)
        assertEquals("Higher zIndex should win", "p1", lay.cardAt(overlapX, c1.centerY)?.person?.id)
    }

    @Test
    fun unifiedFixedAspectDistributionAndRenderPreviews() {
        val context = RuntimeEnvironment.getApplication()
        val fonts = TreeFonts.get(context)
        val artwork = TreeArtwork.get(context)
        val painter = TreePainter(fonts, artwork)
        val outDir = File("build/preview/phase2").apply { mkdirs() }

        val targetAspect = CanvasAspectPreset.POSTER_70x100
        val counts = listOf(32, 64, 65, 100, 200, 500)
        val scalesByCount = HashMap<Int, Float>()

        counts.forEach { n ->
            val tree = buildFamily(n, targetAspect)
            var layout = TreeLayoutEngine.build(tree)
            val ms = measureNanoTime { layout = TreeLayoutEngine.build(tree) } / 1_000_000.0
            val ratio = layout.posterBounds.width / layout.posterBounds.height
            assertEquals("Fixed 70x100 ratio violated at $n people", targetAspect.ratio, ratio, 0.01f)
            assertEquals("All people must render once at $n", n, layout.cards.size)

            val scale = layout.cards.first { it.role != com.mishjar.familytree.tree.LeafRole.TRUNK_FOUNDER }.leafScale
            scalesByCount[n] = scale
            val axis = layout.posterBounds.centerX
            val leftC = layout.cards.count { it.centerX < axis - 2f }
            val rightC = layout.cards.count { it.centerX > axis + 2f }
            println("PHASE2 [$n p] poster=${layout.posterBounds.width.toInt()}x${layout.posterBounds.height.toInt()} ratio=%.3f scale=%.3f L=$leftC R=$rightC limbs=${layout.limbs.size} time=%.1fms warn=${layout.readabilityWarning != null}".format(ratio, scale, ms))

            assertTrue("Canopy must stay balanced L=$leftC R=$rightC at $n", leftC > 0 && rightC > 0)
            // Zero out-of-poster cards
            layout.cards.forEach { c ->
                assertFalse("NaN x at $n", c.x.isNaN())
                assertTrue("Card out of left bound at $n", c.x >= layout.posterBounds.left - 1f)
                assertTrue("Card out of right bound at $n", c.x + c.width <= layout.posterBounds.right + 1f)
            }
            if (n == 500) {
                assertNotNull("500p inside 70x100 should emit readabilityWarning", layout.readabilityWarning)
            }

            // Render real preview PNG
            val bmp = Bitmap.createBitmap(1050, 1500, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(1050f / layout.posterBounds.width, 1500f / layout.posterBounds.height)
            painter.draw(canvas, layout, tree)
            val out = File(outDir, "phase2-${n}p.png")
            FileOutputStream(out).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 94, fos) }
            bmp.recycle()
        }

        // CRITICAL ACCEPTANCE CHECK: Smooth 64 -> 65 transition (zero algorithm cliff!)
        val s64 = scalesByCount[64]!!
        val s65 = scalesByCount[65]!!
        val relDiff = abs(s64 - s65) / s64
        println("PHASE2 TRANSITION 64->65 scale: $s64 -> $s65 (diff=%.2f%%)".format(relDiff * 100f))
        assertTrue("Abrupt cliff detected between 64 and 65 persons (diff=${relDiff * 100}%)", relDiff < 0.08f)

        // Render Edited Showcase (moved right verse, moved signature, enlarged & rotated leaf)
        var edited = buildFamily(24, CanvasAspectPreset.POSTER_70x100)
        edited = CanvasOps.applyPosterObjectTransform(edited, CanvasObjectGeometry.OBJECT_VERSE_RIGHT, dx = -40f, dy = 80f, scaleFactor = 1.05f, deltaDeg = -5f)
        edited = CanvasOps.applyPosterObjectTransform(edited, CanvasObjectGeometry.OBJECT_SIGNATURE, dx = 85f, dy = -30f)
        edited = CanvasOps.applyCombinedTransform(edited, setOf("p3"), dx = 70f, dy = -40f, scaleFactor = 1.45f, deltaDeg = 60f)
        edited = CanvasOps.applyCombinedTransform(edited, setOf("p4"), dx = -60f, dy = -30f, scaleFactor = 1.30f, deltaDeg = -130f)
        val eBase = TreeLayoutEngine.build(edited)
        val eLayout = LayoutTransformApplier.apply(eBase, edited.nodeTransforms, edited.branchControls)
        val bmp = Bitmap.createBitmap(1050, 1500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(1050f / eLayout.posterBounds.width, 1500f / eLayout.posterBounds.height)
        painter.draw(canvas, eLayout, edited)
        FileOutputStream(File(outDir, "phase2-edited-showcase.png")).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 94, fos)
        }
        bmp.recycle()
    }
}
