package com.mishjar.familytree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.tree.CanopyFoliage
import com.mishjar.familytree.tree.PersonCard
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the crown routing contract: every branch reaches its own leaf, no branch
 * cuts a leaf that is not its own, and no two branches cross. When a direct path is
 * blocked the branch must bend around it instead.
 */
class CrownRoutingTest {

    private fun bigCrownTree(): FamilyTree {
        val people = mutableListOf(
            Person(id = "r", name = "عبد الله المؤسس", gender = Gender.MALE, spouseId = "rs"),
            Person(id = "rs", name = "فاطمة", gender = Gender.FEMALE, spouseId = "r"),
        )
        for (i in 1..4) {
            val cid = "c$i"
            val sid = "cs$i"
            people += Person(id = cid, name = "الابن $i", gender = Gender.MALE, fatherId = "r", motherId = "rs", spouseId = sid)
            people += Person(id = sid, name = "الزوجة $i", gender = Gender.FEMALE, spouseId = cid)
            for (k in 1..3) {
                val gid = "g${i}_$k"
                val gs = "gs${i}_$k"
                people += Person(id = gid, name = "الحفيد $i$k", gender = Gender.MALE, fatherId = cid, motherId = sid, spouseId = gs)
                people += Person(id = gs, name = "زوجة الحفيد $i$k", gender = Gender.FEMALE, spouseId = gid)
                for (m in 1..2) {
                    people += Person(
                        id = "h${i}_${k}_$m",
                        name = "الابن $m من الحفيد $i$k",
                        gender = if (m == 2) Gender.FEMALE else Gender.MALE,
                        fatherId = gid,
                        motherId = gs,
                    )
                }
            }
        }
        return FamilyTree(title = "تاج كبير", rootPersonId = "r", persons = people)
    }

    private fun orient(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Float =
        (qx - px) * (ry - py) - (qy - py) * (rx - px)

    private fun segmentsCross(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
        val d1 = orient(cx, cy, dx, dy, ax, ay)
        val d2 = orient(cx, cy, dx, dy, bx, by)
        val d3 = orient(ax, ay, bx, by, cx, cy)
        val d4 = orient(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun assertCrownIsClean(layout: com.mishjar.familytree.tree.TreeLayout, label: String) {
        val samples = layout.limbs.map { CanopyFoliage.sampleLimb(it, stepsPerSeg = 8) }

        var crossings = 0
        for (i in samples.indices) {
            val a = layout.limbs[i]
            for (j in i + 1 until samples.size) {
                val b = layout.limbs[j]
                val shared = a.parentId == b.parentId || a.childId == b.childId ||
                    a.parentId == b.childId || a.childId == b.parentId
                if (shared) continue
                var hit = false
                outer@ for (x in 0 until samples[i].lastIndex) {
                    for (y in 0 until samples[j].lastIndex) {
                        if (segmentsCross(
                                samples[i][x].x, samples[i][x].y, samples[i][x + 1].x, samples[i][x + 1].y,
                                samples[j][y].x, samples[j][y].y, samples[j][y + 1].x, samples[j][y + 1].y,
                            )
                        ) {
                            hit = true
                            break@outer
                        }
                    }
                }
                if (hit) crossings++
            }
        }
        assertEquals("$label: branches must not cross each other", 0, crossings)

        var cuts = 0
        samples.forEachIndexed { index, points ->
            val limb = layout.limbs[index]
            layout.cards.forEach { card: PersonCard ->
                if (card.person.id == limb.parentId || card.person.id == limb.childId) return@forEach
                val inside = points.any {
                    it.x > card.x + 3f && it.x < card.x + card.width - 3f &&
                        it.y > card.y + 3f && it.y < card.y + card.height - 3f
                }
                if (inside) cuts++
            }
        }
        assertEquals("$label: branches must not cut a leaf that is not their own", 0, cuts)
    }

    @Test
    fun crownBranchesNeverCrossAndNeverCutAnotherLeaf() {
        val tree = bigCrownTree()
        assertTrue("test tree must be a large single-origin crown", tree.persons.size > 50)
        val layout = TreeLayoutEngine.build(tree)
        assertEquals(tree.persons.size, layout.cards.size)

        // Every leaf sits inside the crown area, not outside the poster.
        val poster = layout.posterBounds
        layout.cards.filter { !it.isSpouse && it.role != com.mishjar.familytree.tree.LeafRole.TRUNK_FOUNDER }.forEach { card ->
            assertTrue(
                "${card.person.name} sits outside the crown (x=${card.x}, w=${card.width}, y=${card.y})",
                card.x > poster.left + 20f && card.x + card.width < poster.right - 20f,
            )
            assertTrue("${card.person.name} clears the header", card.y > 240f)
            assertTrue("${card.person.name} stays inside the poster", card.y + card.height < poster.bottom)
        }

        assertCrownIsClean(layout, "large crown")
    }

    @Test
    fun compactCrownKeepsEveryBranchInsideItsOwnLeaf() {
        val layout = TreeLayoutEngine.build(bigCrownTree())
        layout.limbs.forEach { limb ->
            val childId = limb.childId ?: return@forEach
            val child = layout.cardFor(childId) ?: return@forEach
            val last = limb.waypoints.last()
            assertTrue(
                "Limb ${limb.parentId}->$childId must end inside its own leaf",
                last.x > child.x - 40f && last.x < child.x + child.width + 40f &&
                    last.y > child.y - 30f && last.y < child.y + child.height + 30f,
            )
        }
    }
}
