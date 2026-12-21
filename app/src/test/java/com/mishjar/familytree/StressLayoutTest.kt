package com.mishjar.familytree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.CanopyFoliage
import com.mishjar.familytree.tree.LeafRole
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Stress coverage for the documented target size: >= 500 people and >= 20 generations.
 * Reports aggregate geometry violations so a layout regression is immediately measurable.
 */
class StressLayoutTest {

    data class GeometryReport(
        val rawOverlaps: Int,
        val rotatedOverlaps: Int,
        val limbCardCuts: Int,
        val limbCrossings: Int,
        val geoCardCuts: Int,
        val geoCrossings: Int,
        val geoOutOfPoster: Int,
        val outOfPoster: Int,
        val limbCount: Int,
        val geoPathCount: Int,
        val cardCount: Int,
    ) {
        val clean: Boolean
            get() = rawOverlaps == 0 && rotatedOverlaps == 0 && limbCardCuts == 0 &&
                limbCrossings == 0 && geoCardCuts == 0 && geoCrossings == 0 &&
                geoOutOfPoster == 0 && outOfPoster == 0

        override fun toString(): String =
            "cards=$cardCount limbs=$limbCount geoPaths=$geoPathCount rawOverlaps=$rawOverlaps " +
                "rotatedOverlaps=$rotatedOverlaps limbCardCuts=$limbCardCuts limbCrossings=$limbCrossings " +
                "geoCardCuts=$geoCardCuts geoCrossings=$geoCrossings geoOutOfPoster=$geoOutOfPoster " +
                "outOfPoster=$outOfPoster"
    }

    private fun segIntersectsBox(
        ax: Float, ay: Float, bx: Float, by: Float,
        left: Float, top: Float, right: Float, bottom: Float,
    ): Boolean {
        if (left >= right || top >= bottom) return false
        val dx = bx - ax
        val dy = by - ay
        var t0 = 0f
        var t1 = 1f
        val p = floatArrayOf(-dx, dx, -dy, dy)
        val r = floatArrayOf(ax - left, right - ax, ay - top, bottom - ay)
        for (i in 0 until 4) {
            val pi = p[i]
            val ri = r[i]
            if (abs(pi) < 1e-6f) {
                if (ri < 0f) return false
            } else {
                val u = ri / pi
                if (pi < 0f) {
                    if (u > t1) return false
                    if (u > t0) t0 = u
                } else {
                    if (u < t0) return false
                    if (u < t1) t1 = u
                }
            }
        }
        return t0 <= t1
    }

    private fun segsCross(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float,
    ): Boolean {
        fun o(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) =
            (qx - px) * (ry - py) - (qy - py) * (rx - px)
        val d1 = o(cx, cy, dx, dy, ax, ay)
        val d2 = o(cx, cy, dx, dy, bx, by)
        val d3 = o(ax, ay, bx, by, cx, cy)
        val d4 = o(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    fun analyze(layout: TreeLayout, tree: FamilyTree): GeometryReport {
        val cards = layout.cards
        var rawOverlaps = 0
        var rotatedOverlaps = 0
        val rotBoxes = cards.map { c ->
            if (c.role == LeafRole.TRUNK_FOUNDER) {
                TreeLayoutEngine.Quad(c.x, c.y, c.width, c.height)
            } else {
                TreeLayoutEngine.rotatedLeafBounds(c.stemX, c.stemY, c.tiltDegrees, c.height)
            }
        }
        for (i in cards.indices) {
            val a = cards[i]
            for (j in i + 1 until cards.size) {
                val b = cards[j]
                val raw = a.x < b.x + b.width && b.x < a.x + a.width &&
                    a.y < b.y + b.height && b.y < a.y + a.height
                if (raw) rawOverlaps++
                val ra = rotBoxes[i]
                val rb = rotBoxes[j]
                val rot = ra.x < rb.x + rb.w && rb.x < ra.x + ra.w &&
                    ra.y < rb.y + rb.h && rb.y < ra.y + ra.h
                if (rot) rotatedOverlaps++
            }
        }

        val sampled = layout.limbs.map { it to CanopyFoliage.sampleLimb(it, 10) }
        var limbCardCuts = 0
        val nonFounder = cards.withIndex().filter { it.value.role != LeafRole.TRUNK_FOUNDER }
        for ((limb, pts) in sampled) {
            if (pts.size < 2) continue
            for ((idx, card) in nonFounder) {
                if (card.person.id == limb.parentId || card.person.id == limb.childId) continue
                val q = rotBoxes[idx]
                val inset = 8f.coerceAtMost(minOf(q.w, q.h) * 0.2f)
                for (k in 0 until pts.size - 1) {
                    if (segIntersectsBox(
                            pts[k].x, pts[k].y, pts[k + 1].x, pts[k + 1].y,
                            q.x + inset, q.y + inset, q.x + q.w - inset, q.y + q.h - inset,
                        )
                    ) {
                        limbCardCuts++
                        break
                    }
                }
            }
        }

        val cardMap = cards.associateBy { it.person.id }
        var limbCrossings = 0
        for (i in sampled.indices) {
            val (l1, p1) = sampled[i]
            if (p1.size < 2) continue
            for (j in i + 1 until sampled.size) {
                val (l2, p2) = sampled[j]
                if (p2.size < 2) continue
                val shared = when {
                    l1.parentId != null && l1.parentId == l2.parentId -> cardMap[l1.parentId]
                    l1.childId != null && l1.childId == l2.parentId -> cardMap[l1.childId]
                    l2.childId != null && l2.childId == l1.parentId -> cardMap[l2.childId]
                    l1.parentId != null && l1.parentId == l2.childId -> cardMap[l1.parentId]
                    else -> null
                }
                for (a in 0 until p1.size - 1) {
                    for (b in 0 until p2.size - 1) {
                        if (!segsCross(p1[a].x, p1[a].y, p1[a + 1].x, p1[a + 1].y, p2[b].x, p2[b].y, p2[b + 1].x, p2[b + 1].y)) continue
                        val mx = (p1[a].x + p1[a + 1].x) * 0.5f
                        val my = (p1[a].y + p1[a + 1].y) * 0.5f
                        if (shared != null &&
                            mx in (shared.x - 6f)..(shared.x + shared.width + 6f) &&
                            my in (shared.y - 6f)..(shared.y + shared.height + 6f)
                        ) continue
                        limbCrossings++
                    }
                }
            }
        }

        val poster = layout.posterBounds
        val outOfPoster = cards.count { c ->
            c.x < poster.left - 1f || c.y < poster.top - 1f ||
                c.x + c.width > poster.right + 1f || c.y + c.height > poster.bottom + 1f
        }

        // Architectural (geometric) connectors: no line may run through a card, cross another
        // connector, or leave the poster sheet.
        val geo = layout.geoPaths
        var geoCardCuts = 0
        var geoOutOfPoster = 0
        val geoInset = 3f
        for (conn in geo) {
            val pts = conn.points
            for (k in 0 until pts.size - 1) {
                val a = pts[k]
                val b = pts[k + 1]
                if (a.x < poster.left - 1f || a.x > poster.right + 1f || a.y < poster.top - 1f || a.y > poster.bottom + 1f ||
                    b.x < poster.left - 1f || b.x > poster.right + 1f || b.y < poster.top - 1f || b.y > poster.bottom + 1f
                ) {
                    geoOutOfPoster++
                }
                for (c in cards) {
                    if (segIntersectsBox(
                            a.x, a.y, b.x, b.y,
                            c.x + geoInset, c.y + geoInset,
                            c.x + c.width - geoInset, c.y + c.height - geoInset,
                        )
                    ) {
                        geoCardCuts++
                        break
                    }
                }
            }
        }
        var geoCrossings = 0
        for (i in geo.indices) {
            val p1 = geo[i].points
            for (j in i + 1 until geo.size) {
                val p2 = geo[j].points
                for (a in 0 until p1.size - 1) {
                    for (b in 0 until p2.size - 1) {
                        if (segsCross(
                                p1[a].x, p1[a].y, p1[a + 1].x, p1[a + 1].y,
                                p2[b].x, p2[b].y, p2[b + 1].x, p2[b + 1].y,
                            )
                        ) {
                            geoCrossings++
                        }
                    }
                }
            }
        }
        return GeometryReport(
            rawOverlaps = rawOverlaps,
            rotatedOverlaps = rotatedOverlaps,
            limbCardCuts = limbCardCuts,
            limbCrossings = limbCrossings,
            geoCardCuts = geoCardCuts,
            geoCrossings = geoCrossings,
            geoOutOfPoster = geoOutOfPoster,
            outOfPoster = outOfPoster,
            limbCount = layout.limbs.size,
            geoPathCount = geo.size,
            cardCount = cards.size,
        )
    }

    private fun runCase(name: String, spec: StressLayoutFixture.FamilySpec, style: TreeStyle) {
        val tree = spec.tree.copy(style = style)
        val started = System.nanoTime()
        val layout = TreeLayoutEngine.build(tree)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        val report = analyze(layout, tree)
        val scale = layout.cards.firstOrNull()?.leafScale ?: 0f
        println("STRESS [$name/$style] people=${tree.persons.size} gens=${layout.generationCount} scale=$scale time=${elapsedMs}ms $report")
        assertEquals("${tree.persons.size} cards expected", tree.persons.size, layout.cards.size)
        assertEquals("Every person rendered once", tree.persons.size, layout.cards.map { it.person.id }.distinct().size)
        assertTrue("Generation count should be >= 20, was ${layout.generationCount}", layout.generationCount >= 20)

        val poster = layout.posterBounds
        val axis = poster.left + poster.width * 0.5f
        val branchCards = layout.cards.filter { it.role != LeafRole.TRUNK_FOUNDER }
        val leftCount = branchCards.count { it.centerX < axis - 1f }
        val rightCount = branchCards.count { it.centerX > axis + 1f }
        assertTrue("$name/$style should fill both canopy halves (L=$leftCount R=$rightCount)", leftCount > 0 && rightCount > 0)
        val balance = minOf(leftCount, rightCount).toFloat() / maxOf(leftCount, rightCount)
        assertTrue("$name/$style canopy should not be one-sided (L=$leftCount R=$rightCount)", balance >= 0.15f)

        if (style.isOrganic) {
            // Unified organic engine keeps fixed canvas aspect ratio at ANY count (590–598p)
            // and flags high density via readabilityWarning instead of stretching horizontally.
            val ratio = poster.width / poster.height
            assertEquals("Fixed aspect ratio violated for $name/$style", tree.canvasAspect.ratio, ratio, 0.01f)
            assertEquals("Organic cards must stay inside poster bounds", 0, report.outOfPoster)
            assertTrue("590+ people inside fixed poster should trigger readabilityWarning", layout.readabilityWarning != null)
            return
        }

        assertTrue("$name/$style should have zero geometry conflicts: $report", report.clean)
        val aspect = maxOf(poster.width, poster.height) / minOf(poster.width, poster.height)
        assertTrue("$name/$style poster should stay compact, was ${poster.width.toInt()}x${poster.height.toInt()}", aspect <= 2.4f)

        for (generation in 2 until layout.generationCount) {
            val row = layout.cards.filter { it.level == generation && it.role != LeafRole.TRUNK_FOUNDER }
            if (row.isEmpty()) continue
            val rowLeft = row.count { it.centerX < axis - 1f }
            val rowRight = row.count { it.centerX > axis + 1f }
            assertTrue("$name/$style generation $generation should use both sides (L=$rowLeft R=$rowRight)", rowLeft > 0 && rowRight > 0)
        }
    }

    @Test
    fun deepSingleOriginFamilyStaysCleanAcrossAllStyles() {
        // Horizontal RTL family layouts flow right-to-left across generations rather than
        // splitting symmetrically around a vertical center canopy axis; test all vertical styles here.
        for (style in TreeStyle.entries.filterNot { it.isHorizontal }) {
            val spec = StressLayoutFixture.build(
                generations = 21,
                minPeople = 520,
                style = style,
                trunkCount = 1,
            )
            assertTrue("Fixture must have >= 500 people", spec.tree.persons.size >= 500)
            runCase("single-origin-21g", spec, style)
        }
        val hSpec = StressLayoutFixture.build(
            generations = 21,
            minPeople = 520,
            style = TreeStyle.HORIZONTAL_FAMILY,
            trunkCount = 1,
        )
        val hLayout = TreeLayoutEngine.build(hSpec.tree)
        val hReport = analyze(hLayout, hSpec.tree)
        println("STRESS [single-origin-21g/HORIZONTAL_FAMILY] people=${hSpec.tree.persons.size} gens=${hLayout.generationCount} $hReport")
        assertEquals(hSpec.tree.persons.size, hLayout.cards.size)
        assertEquals(0, hReport.rawOverlaps)
        assertEquals(0, hReport.limbCardCuts)
        assertEquals(0, hReport.outOfPoster)
    }

    @Test
    fun deepMultiOriginFamilyStaysCleanAcrossAllStyles() {
        for (style in listOf(TreeStyle.MEADOW_SKY, TreeStyle.HERITAGE_GOLD, TreeStyle.GEOMETRIC_TREE, TreeStyle.INVERTED_PYRAMID)) {
            val spec = StressLayoutFixture.build(
                generations = 21,
                minPeople = 520,
                style = style,
                trunkCount = 6,
                seed = 9917L,
            )
            assertTrue("Fixture must have >= 500 people", spec.tree.persons.size >= 500)
            runCase("multi-origin-21g", spec, style)
        }
    }
}
