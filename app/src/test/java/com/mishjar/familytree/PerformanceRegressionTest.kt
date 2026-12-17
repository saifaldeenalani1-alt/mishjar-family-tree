package com.mishjar.familytree

import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import com.mishjar.familytree.tree.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the responsiveness of the app on big trees. The timeouts are generous
 * for slow CI machines but would fail immediately on the old quadratic behaviour
 * (eligibleParents used to take >5s for 1000 people and >20s for 1600).
 */
class PerformanceRegressionTest {

    private fun timed(label: String, block: () -> Unit) {
        val t0 = System.nanoTime()
        block()
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("PERF $label = ${ms}ms")
    }

    @Test(timeout = 5_000)
    fun eligibilityAndDepthStayLinearOn1000People() {
        val spec = StressLayoutFixture.build(
            generations = 21,
            minPeople = 1_000,
            style = TreeStyle.MEADOW_SKY,
            trunkCount = 1,
        )
        val tree = spec.tree
        val root = TreeOps.displayRoot(tree) ?: error("root")
        var eligible = emptyList<com.mishjar.familytree.data.Person>()
        timed("eligibleParents ${tree.persons.size}p") { eligible = TreeOps.eligibleParents(tree, root) }
        var generations = 0
        timed("generationCount ${tree.persons.size}p") { generations = TreeOps.generationCount(tree) }
        println("PERF eligible=${eligible.size} generations=$generations")
        assertTrue("root should have eligible parents", eligible.isNotEmpty())
        assertTrue("generation count should be >= 20, was $generations", generations >= 20)
    }

    @Test(timeout = 30_000)
    fun layoutSurvivesVeryLargeTreeInEveryStyle() {
        val spec = StressLayoutFixture.build(
            generations = 21,
            minPeople = 1_600,
            style = TreeStyle.MEADOW_SKY,
            trunkCount = 6,
            seed = 4242L,
        )
        assertTrue(spec.tree.persons.size >= 1_500)
        for (style in TreeStyle.entries) {
            val tree = spec.tree.copy(style = style)
            var cards = 0
            timed("layout ${tree.persons.size}p/$style") {
                val layout = TreeLayoutEngine.build(tree)
                cards = layout.cards.size
                assertTrue(layout.generationCount >= 20)
            }
            assertEquals("all people must be rendered ($style)", tree.persons.size, cards)
        }
    }
}
