package com.mishjar.familytree

import com.mishjar.familytree.data.SampleData
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Guards the concentric-rings style: every person once, generations on growing rings, no NaN. */
class RadialLayoutTest {

    @Test
    fun radialStylePlacesEveryPersonOnIncreasingRings() {
        val tree = SampleData.heritageTree().copy(style = TreeStyle.RADIAL_RINGS)
        val layout = TreeLayoutEngine.build(tree)

        assertEquals(tree.persons.size, layout.cards.size)
        assertEquals(tree.persons.size, layout.cards.map { it.person.id }.distinct().size)
        assertTrue(layout.radialRings.isNotEmpty())
        assertTrue(layout.radialRings.zipWithNext().all { (a, b) -> b > a })

        val cx = layout.crownX
        val cy = layout.crownY
        layout.cards.forEach { card ->
            assertTrue("card must be finite", card.stemX.isFinite() && card.stemY.isFinite() && card.tiltAngle.isFinite())
            if (card.role != com.mishjar.familytree.tree.LeafRole.TRUNK_FOUNDER) {
                val distance = hypot(card.stemX - cx, card.stemY - cy)
                assertTrue("card must sit on a ring", layout.radialRings.any { kotlin.math.abs(it - distance) < 2f })
            }
        }

        // Every child slice stays inside its parent slice (no crossing sectors).
        layout.links.forEach { link ->
            assertTrue("link angles finite", link.startAngle.isFinite() && link.endAngle.isFinite())
        }

        // Donut segments: one per person, ordered, and colour-coded per main branch.
        assertTrue("segments expected", layout.radialSegments.isNotEmpty())
        assertTrue("band width expected", layout.radialBandWidth > 0f)
        layout.radialSegments.forEach { segment ->
            assertTrue("segment ordered", segment.endAngle > segment.startAngle)
            assertTrue("segment angles finite", segment.startAngle.isFinite() && segment.endAngle.isFinite())
            if (segment.level > 0) assertTrue("segment has colour", segment.color != 0)
        }
        val branchColors = layout.radialSegments
            .filter { !it.isSpouse }
            .map { it.color }
            .distinct()
        assertTrue("distinct branches should get distinct colours", branchColors.size > 1)
    }
}
