package com.mishjar.familytree

import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.LayoutTransformApplier
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasTransformTest {

    private fun sampleFamily(): FamilyTree = FamilyTree(
        id = "tf-1",
        title = "عائلة الاختبار",
        rootPersonId = "root",
        trunkPersonIds = listOf("root"),
        persons = listOf(
            Person(id = "root", name = "حميد", gender = Gender.MALE),
            Person(id = "a", name = "طالب", gender = Gender.MALE, fatherId = "root", spouseId = "as"),
            Person(id = "as", name = "نورة", gender = Gender.FEMALE, spouseId = "a"),
            Person(id = "a1", name = "أحمد", gender = Gender.MALE, fatherId = "a", motherId = "as"),
            Person(id = "a2", name = "علي", gender = Gender.MALE, fatherId = "a", motherId = "as"),
            Person(id = "b", name = "قاسم", gender = Gender.MALE, fatherId = "root"),
            Person(id = "b1", name = "سالم", gender = Gender.MALE, fatherId = "b"),
            Person(id = "c", name = "خزعل", gender = Gender.MALE, fatherId = "root"),
        ),
        style = TreeStyle.MEADOW_SKY,
    )

    private fun relationsSnapshot(tree: FamilyTree): List<String> =
        tree.persons.sortedBy { it.id }.map { p ->
            "${p.id}|f=${p.fatherId}|m=${p.motherId}|s=${p.allSpouseIds.sorted().joinToString(",")}"
        }

    @Test
    fun movingSingleNodeDoesNotMoveOthersOrBreakGenealogy() {
        val tree = sampleFamily()
        val base = TreeLayoutEngine.build(tree)
        val snapBefore = relationsSnapshot(tree)

        val movedTree = CanvasOps.translateNodes(tree, setOf("a1"), 120f, -65f)
        val after = LayoutTransformApplier.apply(base, movedTree.nodeTransforms)

        assertEquals(snapBefore, relationsSnapshot(movedTree))
        val cBefore = base.cardFor("a1")!!
        val cAfter = after.cardFor("a1")!!
        assertEquals(cBefore.centerX + 120f, cAfter.centerX, 0.01f)
        assertEquals(cBefore.centerY - 65f, cAfter.centerY, 0.01f)

        // Unrelated sibling a2 MUST NOT move at all!
        assertEquals(base.cardFor("a2")!!.centerX, after.cardFor("a2")!!.centerX, 0.001f)
        assertEquals(base.cardFor("a2")!!.centerY, after.cardFor("a2")!!.centerY, 0.001f)
        assertEquals(base.cardFor("b")!!.centerX, after.cardFor("b")!!.centerX, 0.001f)
    }

    @Test
    fun branchSubtreeMoveIncludesDescendantsAndSpousesOnly() {
        val tree = sampleFamily()
        val branch = CanvasOps.branchNodeIds(tree, "a")
        assertTrue(branch.containsAll(listOf("a", "as", "a1", "a2")))
        assertTrue("root" !in branch)
        assertTrue("b" !in branch)
        assertTrue("b1" !in branch)
    }

    @Test
    fun groupAlignDistributeAndResetPreserveRelations() {
        val tree = sampleFamily()
        val base = TreeLayoutEngine.build(tree)
        val snapBefore = relationsSnapshot(tree)

        val grouped = CanvasOps.createGroup(tree, setOf("a", "b", "c"), "الأعمام")
        assertEquals(1, grouped.groups.size)
        assertEquals(setOf("a", "b", "c"), grouped.groups.first().memberIds.toSet())

        val aligned = CanvasOps.alignNodesHorizontal(grouped, base, setOf("a", "b", "c"))
        val alignedLayout = LayoutTransformApplier.apply(base, aligned.nodeTransforms)
        val ya = alignedLayout.cardFor("a")!!.centerY
        val yb = alignedLayout.cardFor("b")!!.centerY
        val yc = alignedLayout.cardFor("c")!!.centerY
        assertEquals(ya, yb, 0.5f)
        assertEquals(yb, yc, 0.5f)

        val distributed = CanvasOps.distributeNodesHorizontal(aligned, alignedLayout, setOf("a", "b", "c"))
        val distLayout = LayoutTransformApplier.apply(base, distributed.nodeTransforms)
        val xs = listOf("a", "b", "c").map { distLayout.cardFor(it)!!.centerX }.sorted()
        assertEquals(xs[1] - xs[0], xs[2] - xs[1], 1.0f)

        val scaled = CanvasOps.scaleNodes(distributed, setOf("a"), 1.35f)
        val rotated = CanvasOps.rotateNodes(scaled, setOf("a"), 18f)
        assertNotEquals(1f, rotated.nodeTransforms["a"]?.scale)
        assertEquals(18f, rotated.nodeTransforms["a"]?.rotationDeg ?: 0f, 0.01f)

        val ungrouped = CanvasOps.ungroup(rotated, grouped.groups.first().id)
        assertTrue(ungrouped.groups.isEmpty())

        val reset = CanvasOps.resetNodeTransforms(ungrouped, setOf("a", "b", "c"))
        assertTrue(reset.nodeTransforms.isEmpty())
        assertEquals(snapBefore, relationsSnapshot(reset))
    }

    @Test
    fun switchingTemplatesNeverAltersGenealogy() {
        val tree = sampleFamily()
        val snapBefore = relationsSnapshot(tree)
        TreeStyle.entries.forEach { style ->
            val updated = CanvasOps.applyTemplate(tree, style)
            assertEquals("Genealogy changed on $style", snapBefore, relationsSnapshot(updated))
        }
    }
}
