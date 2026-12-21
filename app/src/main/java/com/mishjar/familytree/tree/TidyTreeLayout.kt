package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Deterministic, planar "spine-tidy" layered layout used for very large or very deep
 * families where the legacy organic engines run out of collision budget.
 *
 * Core guarantees (independent of family size, shape or styles):
 *  - Every visible person is rendered exactly once.
 *  - Each generation is a horizontal row; trunk ancestors form a centred vertical spine.
 *  - Every subtree owns a strictly disjoint horizontal column interval.
 *  - Parent -> child limbs live inside the empty band between two consecutive rows and
 *    inside the parent's own column interval, so limbs can never cross one another,
 *    can never cut an unrelated leaf, and leaves can never overlap.
 *  - The poster grows dynamically with the family (no fixed 1500x2000 wall, no shrinking
 *    below a readable floor, no dropped people).
 *
 * A single placement core feeds three renderers: organic oak leaves + curved limbs,
 * and two architectural geometric themes with orthogonal connectors.
 */
object TidyTreeLayout {

    /** Above these limits the legacy organic / geometric engines are no longer used. */
    const val MAX_LEGACY_PERSONS = 64
    const val MAX_LEGACY_GENERATIONS = 14
    const val MAX_LEGACY_TRUNK = 12

    private const val TOP_HEADER_CLEARANCE = 318f
    private const val SIDE_MARGIN_MIN = 64f
    private const val BOTTOM_CLEARANCE = 300f

    // ------------------------------------------------------------------
    // Routing
    // ------------------------------------------------------------------

    fun shouldHandle(tree: FamilyTree, trunkChain: List<Person>): Boolean {
        if (tree.persons.isEmpty() || trunkChain.isEmpty()) return false
        if (tree.persons.size > MAX_LEGACY_PERSONS) return true
        if (trunkChain.size > MAX_LEGACY_TRUNK) return true
        val ids = tree.persons.mapTo(HashSet()) { it.id }
        val kids = HashMap<String, MutableList<String>>()
        tree.persons.forEach { p ->
            p.fatherId?.takeIf { it in ids }?.let { kids.getOrPut(it) { mutableListOf() } += p.id }
            p.motherId?.takeIf { it in ids && it != p.fatherId }?.let { kids.getOrPut(it) { mutableListOf() } += p.id }
        }
        val depth = HashMap<String, Int>()
        val start = trunkChain.first().id
        depth[start] = 0
        val queue = ArrayDeque<String>()
        queue.add(start)
        var maxDepth = 0
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            val d = depth[id] ?: 0
            kids[id]?.forEach { k ->
                if (k !in depth) {
                    depth[k] = d + 1
                    if (d + 1 > maxDepth) maxDepth = d + 1
                    queue.add(k)
                }
            }
        }
        return maxDepth >= MAX_LEGACY_GENERATIONS
    }

    // ------------------------------------------------------------------
    // Forest model
    // ------------------------------------------------------------------

    private class TNode(val person: Person, val row: Int) {
        val companions = ArrayList<Person>()
        val children = ArrayList<TNode>()
        var parent: TNode? = null
        var spine = false
        var topSpine = false

        // sizing
        var role: LeafRole = LeafRole.TERMINAL_LEAF
        var w = 0f
        var h = 0f
        var spouseWs = FloatArray(0)
        var spouseHs = FloatArray(0)
        var leftExtent = 0f
        var rightExtent = 0f
        var groupW = 0f
        var tiltPad = 0f

        // placement (relative to the trunk axis at x = 0)
        var subW = 0f
        var halfSpan = 0f
        var anchor = 0f

        // Compact-layout bookkeeping (see computeCompact).
        /** -1 = left of the trunk, +1 = right of it, 0 = on the trunk. */
        var side = 0
        /** Stable depth-first order used to keep every edge planar. */
        var dfsOrder = 0
        /** Widest row inside this subtree, used to balance the two sides. */
        var rowWidths: Map<Int, Float> = emptyMap()
        /** Card count per row inside this subtree, used to fill both canopy halves. */
        var rowCounts: Map<Int, Int> = emptyMap()

        var leftKids: List<TNode> = emptyList()
        var rightKids: List<TNode> = emptyList()

        // absolute (filled after shifting)
        var personCx = 0f
        var companionCx = FloatArray(0)

        // Candelabra crown placement (organic large-tree engine).
        var depthSpan = 0
        var subtreeCount = 0
        var laneUnitW = 0f
        var laneLeft = 0f
        var laneWidth = 0f
        var laneCenter = 0f
        var depthInLane = 0
        var laneStep = 0f
        var baseY = 0f
        var tiltRad = 0f
        var sideSign = 1f
        var dfsIndex = 0
        var relX = 0f
        var droop = 0f
    }

    private class Forest(
        val spine: List<TNode>,
        val top: TNode,
        val all: List<TNode>,
        val maxRow: Int,
    )

    private class CrownLane(val root: TNode, val nodes: List<TNode>) {
        var width = 0f
        var left = 0f
        var side = 1
        var minRow = 0
        var maxRow = 0
        var cardCount = 0
        var rows: List<List<TNode>> = emptyList()
        var rowWidths: FloatArray = FloatArray(0)
    }

    private fun buildForest(tree: FamilyTree, trunkChain: List<Person>): Forest {
        val byId = tree.persons.associateBy { it.id }
        val spouseMap = HashMap<String, LinkedHashSet<String>>()
        tree.persons.forEach { other ->
            other.allSpouseIds.forEach { target ->
                if (target != other.id && target in byId) {
                    spouseMap.getOrPut(other.id) { LinkedHashSet() }.add(target)
                    spouseMap.getOrPut(target) { LinkedHashSet() }.add(other.id)
                }
            }
        }
        val childMap = HashMap<String, MutableList<Person>>()
        tree.persons.forEach { p ->
            p.fatherId?.takeIf { it in byId }?.let { childMap.getOrPut(it) { mutableListOf() } += p }
            p.motherId?.takeIf { it in byId && it != p.fatherId }?.let { childMap.getOrPut(it) { mutableListOf() } += p }
        }
        val kidComparator = compareBy<Person>({ it.birthYear ?: Int.MAX_VALUE }, { it.name }, { it.id })

        val visited = HashSet<String>()
        val trunkIds = trunkChain.mapTo(HashSet()) { it.id }
        val spine = ArrayList<TNode>(trunkChain.mapIndexed { idx, p ->
            TNode(p, idx).also {
                it.spine = true
                visited += p.id
            }
        })
        for (i in 0 until spine.lastIndex) {
            spine[i].children += spine[i + 1]
            spine[i + 1].parent = spine[i]
        }

        // The trunk is exactly the ancestors the user marked as trunk. Never promote
        // ordinary descendants into it: their cards must stay on the branches where the
        // family placed them. The compact placement below fans those branches evenly
        // around the top of the real trunk instead.
        spine.last().topSpine = true
        val all = ArrayList<TNode>()
        all += spine

        fun spousesOf(id: String): List<Person> =
            spouseMap[id].orEmpty().mapNotNull { byId[it] }.filter { it.id in byId }

        fun buildBranch(person: Person, row: Int, parent: TNode?): TNode {
            val node = TNode(person, row)
            node.parent = parent
            visited += person.id
            all += node
            spousesOf(person.id).forEach { sp ->
                if (sp.id !in visited && sp.id !in trunkIds) {
                    visited += sp.id
                    node.companions += sp
                }
            }
            val rawKids = LinkedHashMap<String, Person>()
            childMap[person.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            node.companions.forEach { sp ->
                childMap[sp.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            }
            val kids = rawKids.values
                .filter { it.id !in visited && it.id !in trunkIds }
                .sortedWith(kidComparator)
            kids.forEach { kid ->
                val childNode = buildBranch(kid, row + 1, node)
                node.children += childNode
            }
            return node
        }

        // Trunk slots bottom (oldest) -> top (newest)
        for (idx in spine.indices) {
            val node = spine[idx]
            spousesOf(node.person.id).forEach { sp ->
                if (sp.id !in visited && sp.id !in trunkIds) {
                    visited += sp.id
                    node.companions += sp
                }
            }
            val rawKids = LinkedHashMap<String, Person>()
            childMap[node.person.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            node.companions.forEach { sp ->
                childMap[sp.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            }
            val kids = rawKids.values
                .filter { it.id !in visited && it.id !in trunkIds }
                .sortedWith(kidComparator)
            kids.forEach { kid ->
                node.children += buildBranch(kid, idx + 1, node)
            }
        }

        // Any disconnected people (data orphans / cycles) become extra branches of the top ancestor.
        // A shrinking set avoids rescanning every person on each round (was O(n^2) on
        // heavily fragmented data).
        val remainingIds = tree.persons.mapTo(LinkedHashSet()) { it.id }
        while (true) {
            remainingIds.removeAll(visited)
            if (remainingIds.isEmpty()) break
            val remaining = remainingIds.mapNotNull { byId[it] }
            val roots = remaining.filter { p ->
                val fatherOutside = p.fatherId == null || p.fatherId !in remainingIds
                val motherOutside = p.motherId == null || p.motherId !in remainingIds
                fatherOutside && motherOutside
            }.ifEmpty { listOf(remaining.first()) }
            roots.forEach { root ->
                if (root.id !in visited) {
                    spine.last().children += buildBranch(root, spine.last().row + 1, spine.last())
                }
            }
        }

        val maxRow = all.maxOfOrNull { it.row } ?: trunkChain.lastIndex
        return Forest(spine = spine, top = spine.last(), all = all, maxRow = maxRow)
    }

    // ------------------------------------------------------------------
    // Metrics abstraction
    // ------------------------------------------------------------------

    private interface Metrics {
        fun roleOf(node: TNode): LeafRole
        fun ownW(person: Person, role: LeafRole): Float
        fun ownH(person: Person, role: LeafRole): Float
        fun compW(person: Person): Float
        fun compH(person: Person): Float
        fun hGap(): Float
        fun siblingGap(): Float
        fun tiltPad(node: TNode, halfSpan: Float): Float
        fun spineExtents(node: TNode, w: Float, halfSpan: Float, compWs: FloatArray): Pair<Float, Float>
        fun spineSplitGap(): Float
        fun leafScale(): Float
    }

    private fun sizeNodes(forest: Forest, m: Metrics) {
        forest.all.forEach { node ->
            node.role = m.roleOf(node)
            node.w = m.ownW(node.person, node.role)
            node.h = m.ownH(node.person, node.role)
            node.spouseWs = FloatArray(node.companions.size) { m.compW(node.companions[it]) }
            node.spouseHs = FloatArray(node.companions.size) { m.compH(node.companions[it]) }
            node.tiltPad = if (node.spine) 0f else m.tiltPad(node, node.h)
            if (node.spine) {
                val (l, r) = m.spineExtents(node, node.w, node.h, node.spouseWs)
                node.leftExtent = l
                node.rightExtent = r
            } else {
                var g = node.w + 2f * node.tiltPad
                node.spouseWs.forEach { g += m.hGap() + it + node.tiltPad }
                node.groupW = g
            }
        }
    }

    /**
     * Compact, balanced placement for trees too large for the legacy engines.
     *
     * The old spine-tidy core reserved a full horizontal column for every side branch and
     * kept that column all the way down to the newest generation. With 20+ generations the
     * columns accumulated into an endless horizontal band instead of a tree silhouette.
     *
     * This core lays out each generation row independently. Cards still follow a single
     * depth-first order, so parents and children keep the same left-to-right order in every
     * row and no limb can cross another one. Side branches alternate from one trunk
     * generation to the next, which keeps both halves filled and the poster close to square.
     *
     * Returns the half width of the occupied area around the trunk axis (x = 0).
     */
    private fun computeCompact(
        forest: Forest,
        m: Metrics,
        rowGap: (Int) -> Float = { m.siblingGap() },
        spineHalfAtRow: (Int) -> Float,
    ): Float {
        val gap = m.siblingGap()
        val hGap = m.hGap()

        // 1. Widest row in every subtree (used only to balance the two sides).
        fun measure(node: TNode) {
            node.children.forEach { measure(it) }
            val widths = HashMap<Int, Float>()
            val counts = HashMap<Int, Int>()
            val own = if (node.spine) {
                node.w + node.spouseWs.sum() + hGap * node.spouseWs.size
            } else {
                node.groupW
            }
            widths[node.row] = own
            counts[node.row] = 1 + node.companions.size
            node.children.forEach { child ->
                child.rowWidths.forEach { (row, w) ->
                    widths[row] = (widths[row] ?: 0f) + w + gap
                }
                child.rowCounts.forEach { (row, c) ->
                    counts[row] = (counts[row] ?: 0) + c
                }
            }
            node.rowWidths = widths
            node.rowCounts = counts
            node.subW = widths.values.maxOrNull() ?: own
        }
        forest.all.forEach { measure(it) }

        // 2. Give every lateral branch a whole side. Keeping a subtree on a single side
        //    is what guarantees that no limb ever crosses another one.
        fun markSide(node: TNode, side: Int) {
            node.side = side
            node.children.forEach { if (!it.spine) markSide(it, side) }
        }
        // Balance by the cards each branch contributes to every generation row. A single
        // huge subtree must not claim the whole right half while the left half stays bare;
        // alternating bare index is only a tie-breaker here. Whole subtrees still stay on
        // one side, which is what keeps the limb graph planar.
        val leftRows = FloatArray(forest.maxRow + 1)
        val rightRows = FloatArray(forest.maxRow + 1)
        var flip = 0
        forest.spine.forEach { sp ->
            sp.children.filter { !it.spine }
                .sortedWith(
                    compareByDescending<TNode> { it.rowCounts.values.sum() }
                        .thenByDescending { it.subW },
                )
                .forEachIndexed { index, child ->
                    var bestSide = -1
                    var bestCost = Float.POSITIVE_INFINITY
                    listOf(-1, 1).forEach { candidate ->
                        var cost = 0f
                        child.rowCounts.forEach { (row, count) ->
                            val own = if (candidate == -1) leftRows[row] else rightRows[row]
                            val other = if (candidate == -1) rightRows[row] else leftRows[row]
                            val diff = own + count - other
                            cost += diff * diff + count.toFloat() * 0.1f
                        }
                        // Alternate the starting side between trunk generations and branches.
                        if (((index + flip) % 2 == 0) != (candidate == -1)) cost += 0.5f
                        if (cost < bestCost) {
                            bestCost = cost
                            bestSide = candidate
                        }
                    }
                    markSide(child, bestSide)
                    child.rowCounts.forEach { (row, count) ->
                        if (bestSide == -1) leftRows[row] += count.toFloat()
                        else rightRows[row] += count.toFloat()
                    }
                }
            flip = 1 - flip
        }

        // 3. One stable preorder: left branches, trunk child, right branches.
        //    This is the planarity guarantee: two subtrees keep their relative order
        //    in every generation row, therefore their connectors cannot cross.
        var order = 0
        fun visit(node: TNode) {
            node.dfsOrder = order++
            node.children.filter { !it.spine && it.side == -1 }.forEach { visit(it) }
            node.children.firstOrNull { it.spine }?.let { visit(it) }
            node.children.filter { !it.spine && it.side == 1 }.forEach { visit(it) }
        }
        visit(forest.spine.first())

        // 4. Trunk companions alternate left/right so one half is never crowded while
        //    the other stays empty. Record how far they reach at each generation.
        val spineExtLeft = FloatArray(forest.maxRow + 1)
        val spineExtRight = FloatArray(forest.maxRow + 1)
        forest.spine.forEach { sp ->
            val base = spineHalfAtRow(sp.row)
            var left = base + 6f
            var right = base + 6f
            sp.companionCx = FloatArray(sp.companions.size)
            sp.companions.forEachIndexed { k, _ ->
                val cw = sp.spouseWs[k]
                if (k % 2 == 0) {
                    sp.companionCx[k] = right + cw * 0.5f
                    right += cw + hGap
                } else {
                    sp.companionCx[k] = -(left + cw * 0.5f)
                    left += cw + hGap
                }
            }
            spineExtLeft[sp.row] = left
            spineExtRight[sp.row] = right
        }

        // 5. Compact every row against the trunk. Each row starts at the trunk edge,
        //    so the width equals the busiest generation instead of the sum of all branches.
        for (row in 0..forest.maxRow) {
            val rowGap = rowGap(row)
            var cursorL = -maxOf(spineHalfAtRow(row), spineExtLeft[row]) - rowGap
            forest.all.filter { it.row == row && it.side == -1 }
                .sortedByDescending { it.dfsOrder }
                .forEach { node ->
                    node.companionCx = FloatArray(node.companions.size)
                    val leftEdge = cursorL - node.groupW
                    // On the left half the companion sits further from the trunk than
                    // the person, so spouse cards do not crowd the trunk side.
                    val personLeft = leftEdge + node.groupW - node.tiltPad - node.w
                    node.personCx = personLeft + node.w * 0.5f
                    var c = personLeft - hGap
                    node.companions.forEachIndexed { k, _ ->
                        node.companionCx[k] = c - node.spouseWs[k] * 0.5f
                        c -= node.spouseWs[k] + hGap
                    }
                    cursorL = leftEdge - rowGap
                }

            var cursorR = maxOf(spineHalfAtRow(row), spineExtRight[row]) + rowGap
            forest.all.filter { it.row == row && it.side == 1 }
                .sortedBy { it.dfsOrder }
                .forEach { node ->
                    node.companionCx = FloatArray(node.companions.size)
                    val leftEdge = cursorR
                    val personLeft = leftEdge + node.tiltPad
                    node.personCx = personLeft + node.w * 0.5f
                    var c = personLeft + node.w + hGap
                    node.companions.forEachIndexed { k, _ ->
                        node.companionCx[k] = c + node.spouseWs[k] * 0.5f
                        c += node.spouseWs[k] + hGap
                    }
                    cursorR = leftEdge + node.groupW + rowGap
                }
        }

        // 6. Center every generation's occupied span on the trunk axis. Rows keep their
        //    internal order and shift as a block, so parent/child connectors cannot cross.
        //    Without this, one crowded row pushes the whole poster sideways and the tree
        //    turns into a long horizontal strip instead of a balanced pine silhouette.
        val spineRows = forest.spine.mapTo(HashSet()) { it.row }
        for (row in 0..forest.maxRow) {
            if (row in spineRows) continue // the sculpted trunk must stay centered
            val rowCards = forest.all.filter { it.row == row && !it.spine }
            if (rowCards.isEmpty()) continue
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            rowCards.forEach { node ->
                minX = minOf(minX, node.personCx - node.w * 0.5f)
                maxX = maxOf(maxX, node.personCx + node.w * 0.5f)
                node.companionCx.forEachIndexed { k, cx ->
                    minX = minOf(minX, cx - node.spouseWs[k] * 0.5f)
                    maxX = maxOf(maxX, cx + node.spouseWs[k] * 0.5f)
                }
            }
            if (minX < maxX) {
                val shift = -(minX + maxX) * 0.5f
                rowCards.forEach { node ->
                    node.personCx += shift
                    node.companionCx.forEachIndexed { k, _ -> node.companionCx[k] += shift }
                }
            }
        }

        var halfWidth = 0f
        forest.all.forEach { node ->
            halfWidth = maxOf(halfWidth, abs(node.personCx) + node.w * 0.5f)
            node.companionCx.forEachIndexed { k, cx ->
                halfWidth = maxOf(halfWidth, abs(cx) + node.spouseWs[k] * 0.5f)
            }
        }
        return halfWidth
    }

    // ------------------------------------------------------------------
    // Public entry
    // ------------------------------------------------------------------

    fun build(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val forest = buildForest(tree, trunkChain)
        return if (tree.style.isGeometric) {
            buildGeometric(tree, trunkChain, forest)
        } else {
            buildOrganicV4(tree, trunkChain, forest)
        }
    }

    // ------------------------------------------------------------------
    // Organic dome-tree poster, revision 4
    // ------------------------------------------------------------------

    private fun buildOrganicV4(
        tree: FamilyTree,
        trunkChain: List<Person>,
        forest: Forest,
    ): TreeLayout {
        val n = tree.persons.size
        val maxRow = forest.maxRow
        val trunkCount = forest.spine.size
        val trunkTopIdx = trunkCount - 1

        val s = sqrt(280f / n.coerceAtLeast(1).toFloat()).coerceIn(0.58f, 0.94f)
        val cardW = 74f * s
        val cardH = 98f * s
        val hGap = max(10f, cardW * 0.22f)
        val siblingGap = maxOf(20f, cardW * 0.50f, cardH * 0.20f)
        // Rows are bent into a gentle dome by an exact vertical homeomorphism. The extra
        // inter-row clearance absorbs the arch differential so limbs always rise cleanly
        // above the row beneath them and no two rotated cards can ever touch.
        val tiltPad = cardH * 0.045f
        val capAmp = cardH * 4.0f
        val branchGap = max(58f, cardH * 0.88f)
        val rowStep = cardH + branchGap
        fun sideMarginFor(width: Float): Float =
            maxOf(SIDE_MARGIN_MIN, cardW * 1.4f, width * 0.05f)
        val minLimbW = 1.6f

        fun hashJitter(id: String, spread: Float): Float {
            val h = id.hashCode()
            return (((h % 101) + 101) % 101 / 100f - 0.5f) * spread
        }

        val metrics = object : Metrics {
            override fun roleOf(node: TNode): LeafRole = when {
                node.spine -> LeafRole.TRUNK_FOUNDER
                node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                node.parent?.spine == true -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            override fun ownW(person: Person, role: LeafRole): Float = cardW
            override fun ownH(person: Person, role: LeafRole): Float = cardH
            override fun compW(person: Person): Float = cardW
            override fun compH(person: Person): Float = cardH
            override fun hGap(): Float = hGap
            override fun siblingGap(): Float = siblingGap
            override fun tiltPad(node: TNode, halfSpan: Float): Float = tiltPad
            override fun spineExtents(node: TNode, w: Float, halfSpan: Float, compWs: FloatArray): Pair<Float, Float> {
                val base = max(w * 0.5f, 78f) + 4f
                var left = base
                var right = base
                if (compWs.isNotEmpty()) {
                    var total = 0f
                    compWs.forEachIndexed { i, cw ->
                        if (i > 0) total += hGap
                        total += cw
                    }
                    right = max(right, base + 10f + total + tiltPad)
                }
                return left to right
            }
            override fun spineSplitGap(): Float = 16f
            override fun leafScale(): Float = s
        }
        sizeNodes(forest, metrics)

        // Subtree sizes drive bough thickness (thick main forks, slender leaf twigs).
        fun countSub(node: TNode): Int {
            if (node.spine) return 1
            var c = 1 + node.companions.size
            node.children.forEach { c += countSub(it) }
            node.subtreeCount = c
            return c
        }
        forest.all.forEach { if (it.spine) it.children.forEach { c -> countSub(c) } }

        // Iteratively size poster + trunk until the trunk clearance and row packing settle.
        var posterW = (cardW * 42f).coerceAtLeast(1500f)
        var topPad = TOP_HEADER_CLEARANCE
        var topW = 108f
        var bottomW = 210f
        var medR = 58f
        var boughBand = 84f
        var gapAroundTrunk = medR + boughBand
        var rowY = FloatArray(maxRow + 1)
        var trunkTopY = 0f
        var trunkBottomY = 0f
        var rootBaseY = 0f
        var posterH = 0f
        var halfW = 0f
        var tempTrunk: TrunkGeometry? = null

        fun derive(pw: Float) {
            posterW = pw
            val ui = (pw / 1500f).coerceIn(1f, 1.85f)
            topPad = max(TOP_HEADER_CLEARANCE, 464f * ui + 72f)
            bottomW = max(180f, pw * 0.19f)
            topW = max(100f, min(pw * 0.080f, bottomW * 0.50f))
            medR = max(54f, max(bottomW * 0.33f, pw * 0.025f))
            boughBand = max(cardH * 1.25f, 86f)
            gapAroundTrunk = medR + boughBand
            rowY = FloatArray(maxRow + 1)
            rowY[maxRow] = topPad + cardH
            for (r in maxRow downTo 1) {
                val gap = if (r - 1 == trunkTopIdx || r == trunkTopIdx) gapAroundTrunk else rowStep
                rowY[r - 1] = rowY[r] + gap
            }
            val lowerSpan = rowY[0] - rowY[trunkTopIdx]
            val drop = if (trunkCount == 1) {
                max(420f, bottomW * 0.68f)
            } else {
                max(120f, max(720f, medR * 3.2f) - lowerSpan)
            }
            trunkTopY = rowY[trunkTopIdx] - medR * 0.92f
            trunkBottomY = rowY[0] + drop
            rootBaseY = trunkBottomY + 0.55f * bottomW
            posterH = trunkBottomY + 0.94f * bottomW + 78f
            tempTrunk = TrunkGeometry(
                centerX = 0f,
                topY = trunkTopY,
                bottomY = trunkBottomY,
                rootBaseY = rootBaseY,
                topWidth = topW,
                bottomWidth = bottomW,
                hasLowerSideBranches = trunkCount > 1,
                plaques = emptyList(),
            )
        }

        fun spineHalfAtRow(row: Int): Float {
            // Only rows that actually carry a trunk plaque need to reserve trunk width.
            // Canopy generations above the trunk top form one continuous crown.
            if (row > trunkTopIdx) return 0f
            val y = rowY[row]
            var half = tempTrunk!!.widthAtY(y) * 0.5f
            if (row == trunkTopIdx) half = max(half, medR + 4f)
            return half
        }

        // Dome the canopy horizontally without disturbing planarity: each generation row
        // uses its own inter-group gap. Cards keep their full size, so gaps can shrink at
        // the crown top without ever overlapping a neighbour. The widest band sits a little
        // below mid-crown, the top generations taper, and the two root boughs spread wide.
        fun canopySiblingGap(row: Int): Float {
            if (row <= trunkTopIdx) return siblingGap
            val canopyRows = (maxRow - trunkTopIdx).coerceAtLeast(1)
            val t = (row - trunkTopIdx - 1f) / (canopyRows - 1).coerceAtLeast(1).toFloat()
            if (row == trunkTopIdx + 1 &&
                forest.all.count { it.row == row && !it.spine } <= 10
            ) {
                val scaleDown = (0.69f / s).coerceAtMost(1f)
                return siblingGap * (7f * scaleDown * scaleDown).coerceIn(2.5f, 7f)
            }
            fun ease(x: Float): Float = x * x * (3f - 2f * x)
            val g = when {
                t < 0.25f -> 0.45f + 0.62f * ease(t / 0.25f)
                t < 0.55f -> 1.07f
                else -> 1.07f - 0.72f * ease(((t - 0.55f) / 0.45f).coerceIn(0f, 1f))
            }
            return siblingGap * g
        }

        var pw = posterW
        for (i in 0 until 10) {
            derive(pw)
            val hw = computeCompact(
                forest,
                metrics,
                rowGap = { row -> canopySiblingGap(row) },
            ) { row -> spineHalfAtRow(row) }
            val npw = 2f * (hw + sideMarginFor(pw))
            halfW = hw
            if (abs(npw - pw) < 0.25f) {
                pw = npw
                break
            }
            pw = npw
        }
        derive(pw)
        halfW = computeCompact(
            forest,
            metrics,
            rowGap = { row -> canopySiblingGap(row) },
        ) { row -> spineHalfAtRow(row) }
        posterW = 2f * (halfW + sideMarginFor(pw))
        val centerX = posterW * 0.5f
        val archRef = posterW * 0.5f
        // Cap the arch gradient against leaf width so near-edge cards and limbs stay
        // clear while wide posters get a visibly domed canopy.
        val archAmp = min(capAmp, (archRef / cardW) * 7f)
        val finalTrunk = tempTrunk!!

        fun archAt(x: Float): Float {
            val u = (x - centerX) / archRef
            return archAmp * u * u
        }

        // Absolute placement around the trunk axis.
        forest.all.forEach { node ->
            if (node.spine) {
                node.personCx = centerX
            } else {
                node.personCx += centerX
            }
            node.companionCx.forEachIndexed { k, _ -> node.companionCx[k] += centerX }
        }

        fun tiltFor(id: String, x: Float, baseMag: Float, rangeMag: Float): Float {
            val rel = x - centerX
            val side = when {
                rel < -0.5f -> -1f
                rel > 0.5f -> 1f
                else -> if ((id.hashCode() and 1) == 0) 1f else -1f
            }
            val u = (abs(rel) / archRef).coerceIn(0f, 1f)
            val mag = (baseMag + rangeMag * u + hashJitter(id, 0.06f)).coerceIn(0.06f, 0.30f)
            return side * mag
        }

        forest.all.forEach { node ->
            if (!node.spine) {
                node.baseY = rowY[node.row] + archAt(node.personCx)
                node.droop = archAt(node.personCx)
                node.tiltRad = tiltFor(node.person.id, node.personCx, 0.10f, 0.16f)
                node.sideSign = if (node.personCx < centerX) -1f else 1f
            } else {
                node.baseY = rowY[node.row]
                node.tiltRad = 0f
                node.sideSign = 0f
            }
        }

        // Plaques and dynamic trunk metrics.
        val plaqueScale = (bottomW / 186f).coerceIn(1f, 3.2f)
        val plaqueH = max(36f, min(cardH * 1.35f, bottomW * 0.11f))
        val plaqueFont = min(plaqueH * 0.56f, 24f * plaqueScale)
        val plaques = forest.spine.mapIndexed { idx, node ->
            val isTop = idx == trunkTopIdx
            val cy = rowY[idx]
            val tw = finalTrunk.widthAtY(cy)
            val label = shortArabicLeafName(node.person.name)
            val pw2 = if (isTop) {
                2f * medR
            } else {
                (TreeLayoutEngine.estimateArabicTextWidth(label, plaqueFont) + 30f * (bottomW / 188f).coerceIn(1f, 3f))
                    .coerceIn(58f, (tw * 0.72f).coerceAtLeast(70f))
            }
            val ph = if (isTop) 2f * medR else plaqueH
            TrunkPlaque(
                person = node.person,
                indexFromBottom = idx,
                totalCount = trunkCount,
                cx = centerX,
                cy = cy,
                width = pw2,
                height = ph,
                trunkWidthAtY = tw,
                isTopTrunk = isTop,
            )
        }
        val trunkGeometry = finalTrunk.copy(centerX = centerX, plaques = plaques)

        val cards = ArrayList<PersonCard>(n)
        val limbs = ArrayList<OakLimb>()
        val links = ArrayList<TreeLink>()
        val leafIds = HashSet<String>()

        // Mapped limb emitter: builds the planar flat-row curve, samples it and applies
        // the global vertical arch homeomorphism H(x, y) = (x, y + archAt(x)).
        fun mapY(x: Float, y: Float): Float = y + archAt(x)

        fun emitMappedLimb(
            parentId: String,
            childId: String,
            startFlatX: Float,
            startFlatY: Float,
            endFlatX: Float,
            endFlatY: Float,
            w0: Float,
            w1: Float,
            softRoot: Boolean,
            parentRow: Int,
            childRow: Int,
            leafLink: Boolean,
            flare: Float = 1.35f,
        ) {
            val gap = startFlatY - endFlatY
            if (gap <= 1f) return
            val control = 0.54f * gap
            val p1x = startFlatX
            val p1y = startFlatY - control
            val p2x = endFlatX
            val p2y = endFlatY + control

            fun cubicX(t: Float): Float {
                val u = 1f - t
                return u * u * u * startFlatX + 3f * u * u * t * p1x + 3f * u * t * t * p2x + t * t * t * endFlatX
            }
            fun cubicY(t: Float): Float {
                val u = 1f - t
                return u * u * u * startFlatY + 3f * u * u * t * p1y + 3f * u * t * t * p2y + t * t * t * endFlatY
            }

            // Uniform start/end y and identical cubic easing in x and y keep every row band
            // planar: children keep DFS order, so flat-space limbs never cross. The vertical
            // arch map is a homeomorphism and preserves that guarantee on the poster.
            val samples = 9
            val wps = ArrayList<BranchWaypoint>(samples + 1)
            for (i in 0..samples) {
                val t = i / samples.toFloat()
                val x = cubicX(t)
                val y = cubicY(t)
                val w = w0 + (w1 - w0) * t.toDouble().pow(1.35).toFloat()
                wps += BranchWaypoint(x, mapY(x, y), w)
            }
            val organicT = OrganicBranchRouter.edgeHash(parentId, childId) * 0.06f
            limbs += OakLimb(
                waypoints = wps,
                startDirX = null,
                startDirY = null,
                endDirX = null,
                endDirY = null,
                flare = flare,
                softRoot = softRoot,
                tension0 = (0.38f + organicT).coerceIn(0.30f, 0.48f),
                tension1 = (0.38f - organicT * 0.8f).coerceIn(0.30f, 0.48f),
                parentId = parentId,
                childId = childId,
            )
            val sx = wps.first().x
            val sy = wps.first().y
            val ex = wps.last().x
            val ey = wps.last().y
            links += TreeLink(
                x1 = sx,
                y1 = sy,
                x2 = ex,
                y2 = ey,
                startLevel = parentRow,
                endSpread = 0f,
                endAngle = 0f,
                targetLevel = childRow,
                startAngle = 0f,
                isLeafLink = leafLink,
                parentId = parentId,
                childId = childId,
            )
        }

        val limbW0Base = 13f * max(0.72f, s)
        val limbW1Base = 5.4f * max(0.72f, s)
        val limbW1Leaf = max(minLimbW, 2.0f * s)

        // 1. Trunk ancestor cards.
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            cards += PersonCard(
                person = node.person,
                x = plaque.cx - plaque.width * 0.5f,
                y = plaque.cy - plaque.height * 0.5f,
                width = plaque.width,
                height = plaque.height,
                isSpouse = false,
                level = node.row,
                tiltAngle = 0f,
                role = LeafRole.TRUNK_FOUNDER,
                stemX = plaque.cx,
                stemY = plaque.cy,
                leafScale = s,
            )
        }

        // 2. Trunk companions beside their ancestor plaque.
        val twigLimbs = ArrayList<OakLimb>()
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            val isTop = idx == trunkTopIdx
            node.companions.forEachIndexed { k, spouse ->
                val cx = node.companionCx[k]
                val baseY = rowY[node.row] + archAt(cx)
                val tilt = tiltFor(spouse.id, cx, 0.08f, 0.12f)
                cards += PersonCard(
                    person = spouse,
                    x = cx - cardW * 0.5f,
                    y = baseY - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = true,
                    level = node.row,
                    tiltAngle = tilt,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = cx,
                    stemY = baseY,
                    leafScale = s,
                )
                val side = if (cx < centerX) -1f else 1f
                val trunkHalfHere = if (isTop) medR * 0.86f else finalTrunk.widthAtY(baseY) * 0.42f
                val sx = centerX + side * trunkHalfHere
                val sy = baseY
                twigLimbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(sx, sy, max(2.2f, 5.2f * s)),
                        BranchWaypoint(cx, baseY, max(1.5f, 2.4f * s)),
                    ),
                    startDirX = side,
                    startDirY = 0f,
                    endDirX = side,
                    endDirY = 0f,
                    flare = 1.1f,
                    softRoot = true,
                    tension0 = 0.25f,
                    tension1 = 0.25f,
                    parentId = node.person.id,
                    childId = spouse.id,
                )
                links += TreeLink(
                    x1 = sx,
                    y1 = sy,
                    x2 = cx,
                    y2 = baseY,
                    startLevel = node.row,
                    endSpread = 0f,
                    endAngle = 0f,
                    targetLevel = node.row,
                    startAngle = 0f,
                    isLeafLink = true,
                    parentId = node.person.id,
                    childId = spouse.id,
                )
            }
        }

        // 3. Canopy leaf cards.
        forest.all.forEach { node ->
            if (node.spine) return@forEach
            val cx = node.personCx
            val baseY = node.baseY
            cards += PersonCard(
                person = node.person,
                x = cx - cardW * 0.5f,
                y = baseY - cardH,
                width = cardW,
                height = cardH,
                isSpouse = false,
                level = node.row,
                tiltAngle = node.tiltRad,
                role = node.role,
                stemX = cx,
                stemY = baseY,
                leafScale = s,
            )
            if (node.children.isEmpty()) leafIds += node.person.id
            node.companions.forEachIndexed { k, spouse ->
                val scx = node.companionCx[k]
                val st = tiltFor(spouse.id, scx, 0.08f, 0.12f)
                cards += PersonCard(
                    person = spouse,
                    x = scx - cardW * 0.5f,
                    y = baseY - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = true,
                    level = node.row,
                    tiltAngle = st,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = scx,
                    stemY = baseY,
                    leafScale = s,
                )
            }
        }

        // 4. Parent -> child limbs.
        forest.all.forEach { parent ->
            if (parent.children.isEmpty()) return@forEach
            if (parent.spine) {
                val isTop = parent.row == trunkTopIdx
                parent.children.forEach { child ->
                    if (child.spine) return@forEach
                    val side = if (child.personCx < centerX - 0.5f) -1f else 1f
                    val w0: Float
                    val w1: Float
                    if (isTop) {
                        w0 = ((16f + 3.6f * sqrt(child.subtreeCount.toFloat())) * s)
                            .coerceIn(12f * s, cardW * 1.15f)
                        w1 = if (child.children.isEmpty()) max(limbW1Leaf, 3.0f * s) else max(4.2f * s, w0 * 0.55f)
                        emitMappedLimb(
                            parentId = parent.person.id,
                            childId = child.person.id,
                            startFlatX = centerX,
                            startFlatY = rowY[parent.row] - cardH,
                            endFlatX = child.personCx,
                            endFlatY = rowY[child.row],
                            w0 = w0,
                            w1 = w1,
                            softRoot = true,
                            parentRow = parent.row,
                            childRow = child.row,
                            leafLink = child.children.isEmpty(),
                        )
                    } else {
                        w0 = ((13f + 3.0f * sqrt(child.subtreeCount.toFloat())) * s)
                            .coerceIn(9f * s, cardW * 0.95f)
                        w1 = if (child.children.isEmpty()) max(limbW1Leaf, 2.8f * s) else max(3.8f * s, w0 * 0.55f)
                        emitMappedLimb(
                            parentId = parent.person.id,
                            childId = child.person.id,
                            startFlatX = centerX,
                            startFlatY = rowY[parent.row] - cardH,
                            endFlatX = child.personCx,
                            endFlatY = rowY[child.row],
                            w0 = w0,
                            w1 = w1,
                            softRoot = true,
                            parentRow = parent.row,
                            childRow = child.row,
                            leafLink = child.children.isEmpty(),
                        )
                    }
                }
            } else {
                val parentStartY = rowY[parent.row] - cardH
                parent.children.forEach { child ->
                    if (child.spine) return@forEach
                    val w0 = ((11f + 2.8f * sqrt(child.subtreeCount.toFloat())) * s)
                        .coerceIn(7.5f * s, cardW * 0.85f)
                    val w1 = if (child.children.isEmpty()) max(limbW1Leaf, 3.0f * s)
                    else max(3.8f * s, w0 * 0.58f)
                    emitMappedLimb(
                        parentId = parent.person.id,
                        childId = child.person.id,
                        startFlatX = parent.personCx,
                        startFlatY = parentStartY,
                        endFlatX = child.personCx,
                        endFlatY = rowY[child.row],
                        w0 = w0,
                        w1 = w1,
                        softRoot = false,
                        parentRow = parent.row,
                        childRow = child.row,
                        leafLink = child.children.isEmpty(),
                    )
                }
            }
        }
        limbs += twigLimbs

        // 5. Poster metadata.
        val canopyCards = cards.filter { it.role != LeafRole.TRUNK_FOUNDER }
        val canopyTopY = canopyCards.minOfOrNull { it.y } ?: topPad
        val canopyBottomY = canopyCards.maxOfOrNull { it.y + it.height } ?: trunkTopY
        val crownMidY = (canopyTopY + canopyBottomY) * 0.5f
        val crownRx = (halfW + cardW * 0.4f).coerceAtLeast(120f)
        val crownRy = ((canopyBottomY - canopyTopY) * 0.5f + cardH).coerceAtLeast(120f)
        val baseSpec = PosterSpec.forStyle(tree.style)
        val spec = baseSpec.copy(
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = crownMidY,
            canopyRx = crownRx,
            canopyRy = crownRy,
            crownY = trunkTopY,
            ringOriginY = trunkTopY,
            ringRx = crownRx,
            ringRy = crownRy,
            trunkWaistX = centerX,
            trunkWaistY = (trunkTopY + trunkBottomY) * 0.5f,
            trunkTopY = trunkTopY,
            trunkBottomY = trunkBottomY,
            trunkTopW = topW,
            trunkBottomW = bottomW,
        )
        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = tree.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeometry,
            cards = cards,
            limbs = limbs,
            links = links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxRow + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxRow,
            crownX = centerX,
            crownY = trunkTopY,
            canopyRadius = (crownRx + crownRy) * 0.5f,
            canopyRadiusX = crownRx,
            canopyRadiusY = crownRy,
            canopyCenterY = crownMidY,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
        )
    }

    // ------------------------------------------------------------------
    // Organic candelabra crown, revision 3
    // ------------------------------------------------------------------

    private fun buildOrganicV3(
        tree: FamilyTree,
        trunkChain: List<Person>,
        forest: Forest,
    ): TreeLayout {
        val n = tree.persons.size
        val maxRow = forest.maxRow
        val trunkCount = forest.spine.size

        val s = sqrt(230f / n.coerceAtLeast(1).toFloat()).coerceIn(0.54f, 0.94f)
        val cardW = 74f * s
        val cardH = 98f * s
        val hGap = max(8f, cardW * 0.20f)
        val siblingGap = maxOf(18f, cardW * 0.46f, cardH * 0.17f)
        val tiltPad = cardH * 0.05f
        val rowStep = cardH * 1.58f
        val laneGap = siblingGap * 1.15f

        fun groupWidth(node: TNode): Float {
            val slots = 1 + node.companions.size
            return slots * cardW + (slots - 1) * hGap + 2f * tiltPad
        }

        // 1. Root-subtree lanes: every direct branch off a trunk ancestor.
        val lanes = ArrayList<CrownLane>()
        forest.spine.forEach { sp ->
            sp.children.filter { !it.spine }.forEach { root ->
                val nodes = ArrayList<TNode>()
                fun collect(node: TNode) {
                    node.dfsIndex = nodes.size
                    nodes += node
                    node.children.forEach { collect(it) }
                }
                collect(root)
                val lane = CrownLane(root, nodes)
                lane.minRow = root.row
                lane.maxRow = nodes.maxOf { it.row }
                lane.cardCount = nodes.sumOf { 1 + it.companions.size }
                val buckets = Array(lane.maxRow + 1) { ArrayList<TNode>() }
                nodes.forEach { node ->
                    node.role = when {
                        node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                        node.parent?.spine == true || node.parent == null -> LeafRole.ORIGIN_MAJOR
                        else -> LeafRole.ORIGIN_BRANCH
                    }
                    node.w = cardW
                    node.h = cardH
                    node.tiltPad = tiltPad
                    node.spouseWs = FloatArray(node.companions.size) { cardW }
                    node.spouseHs = FloatArray(node.companions.size) { cardH }
                    node.groupW = groupWidth(node)
                    buckets[node.row].add(node)
                }
                lane.rows = buckets.map { it.toList() }
                val widths = FloatArray(lane.maxRow + 1)
                var widest = 0f
                for (r in lane.minRow..lane.maxRow) {
                    if (r !in lane.rows.indices) continue
                    val list = lane.rows[r]
                    if (list.isEmpty()) continue
                    var w = 0f
                    list.forEachIndexed { i, node ->
                        if (i > 0) w += siblingGap
                        w += node.groupW
                    }
                    widths[r] = w
                    if (w > widest) widest = w
                }
                lane.rowWidths = widths
                lane.width = widest
                lanes += lane
            }
        }

        if (lanes.isEmpty()) {
            // No descendant branches: still render the trunk + medallion cleanly.
            val posterW = 1500f
            val centerX = posterW * 0.5f
            val topPad = TOP_HEADER_CLEARANCE
            val topW = 112f
            val bottomW = 210f
            val medallionR = 60f
            val reserve = 0.94f * bottomW + 70f
            val trunkFrac = 0.27f
            val topPlaqueCy = topPad + cardH * 4f
            val trunkTopY = topPlaqueCy - medallionR * 0.92f
            val posterH = (trunkTopY + reserve) / (1f - trunkFrac)
            val bottomY = posterH - reserve
            val plaque = TrunkPlaque(
                person = forest.spine.last().person,
                indexFromBottom = 0,
                totalCount = 1,
                cx = centerX,
                cy = topPlaqueCy,
                width = 2f * medallionR,
                height = 2f * medallionR,
                trunkWidthAtY = topW,
                isTopTrunk = true,
            )
            val trunk = TrunkGeometry(
                centerX = centerX,
                topY = trunkTopY,
                bottomY = bottomY,
                rootBaseY = bottomY + 0.55f * bottomW,
                topWidth = topW,
                bottomWidth = bottomW,
                hasLowerSideBranches = false,
                plaques = listOf(plaque),
            )
            val cards = ArrayList<PersonCard>()
            forest.spine.forEach { sp ->
                val isTop = sp.row == forest.spine.lastIndex
                val p = if (isTop) plaque else TrunkPlaque(
                    person = sp.person,
                    indexFromBottom = sp.row,
                    totalCount = trunkCount,
                    cx = centerX,
                    cy = topPlaqueCy + medallionR * 2.4f + (trunkCount - 2 - sp.row) * cardH * 1.4f,
                    width = 160f,
                    height = 48f,
                    trunkWidthAtY = topW,
                    isTopTrunk = false,
                )
                cards += PersonCard(
                    person = sp.person,
                    x = p.cx - p.width * 0.5f,
                    y = p.cy - p.height * 0.5f,
                    width = p.width,
                    height = p.height,
                    isSpouse = false,
                    level = sp.row,
                    tiltAngle = 0f,
                    role = LeafRole.TRUNK_FOUNDER,
                    stemX = p.cx,
                    stemY = p.cy,
                    leafScale = s,
                )
            }
            val baseSpec = PosterSpec.forStyle(tree.style)
            val spec = baseSpec.copy(
                width = posterW,
                height = posterH,
                canopyCx = centerX,
                canopyCy = topPlaqueCy - 200f,
                canopyRx = 400f,
                canopyRy = 300f,
                crownY = trunkTopY,
                ringOriginY = trunkTopY,
                ringRx = 400f,
                ringRy = 300f,
                trunkWaistX = centerX,
                trunkWaistY = (trunkTopY + bottomY) * 0.5f,
                trunkTopY = trunkTopY,
                trunkBottomY = bottomY,
                trunkTopW = topW,
                trunkBottomW = bottomW,
            )
            return TreeLayout(
                treeId = tree.id,
                rootId = trunkChain.first().id,
                style = tree.style,
                trunkAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) },
                trunkPersonIds = trunkChain.map { it.id },
                trunkGeometry = trunk.copy(plaques = listOf(plaque) + forest.spine.dropLast(1).mapIndexed { i, sp ->
                    TrunkPlaque(
                        person = sp.person,
                        indexFromBottom = i,
                        totalCount = trunkCount,
                        cx = centerX,
                        cy = topPlaqueCy + medallionR * 2.4f + (trunkCount - 2 - i) * cardH * 1.4f,
                        width = 160f,
                        height = 48f,
                        trunkWidthAtY = topW,
                        isTopTrunk = false,
                    )
                }.sortedBy { it.indexFromBottom }),
                cards = cards,
                limbs = emptyList(),
                links = emptyList(),
                marriages = emptyList(),
                unionDots = emptyList(),
                bounds = Bounds(0f, 0f, posterW, posterH),
                generationCount = maxRow + 1,
                levels = cards.associate { it.person.id to it.level },
                leafIds = emptySet(),
                maxLevel = maxRow,
                crownX = centerX,
                crownY = trunkTopY,
                canopyRadius = 350f,
                canopyRadiusX = 400f,
                canopyRadiusY = 300f,
                canopyCenterY = topPlaqueCy - 200f,
                posterBounds = Bounds(0f, 0f, posterW, posterH),
                spec = spec,
            )
        }

        // 2. Split whole root subtrees between the two canopy halves, balancing both
        //    the card count and the lane width.
        val leftLanes = ArrayList<CrownLane>()
        val rightLanes = ArrayList<CrownLane>()
        var centeredLane: CrownLane? = null
        if (lanes.size == 1) {
            centeredLane = lanes[0]
            centeredLane.side = 0
        } else {
            val sorted = lanes.sortedWith(
                compareByDescending<CrownLane> { it.cardCount }
                    .thenByDescending { it.width }
                    .thenBy { it.root.person.id },
            )
            var lc = 0
            var rc = 0
            var lw = 0f
            var rw = 0f
            val totalCards = lanes.sumOf { it.cardCount }.coerceAtLeast(1)
            val totalWidth = lanes.fold(0f) { acc, l -> acc + l.width }.coerceAtLeast(1f)
            var flip = false
            sorted.forEach { lane ->
                fun cost(goLeft: Boolean): Float {
                    val nlc = lc + if (goLeft) lane.cardCount else 0
                    val nrc = rc + if (goLeft) 0 else lane.cardCount
                    val nlw = lw + if (goLeft) lane.width else 0f
                    val nrw = rw + if (goLeft) 0f else lane.width
                    val cd = abs(nlc - nrc).toFloat() / totalCards
                    val wd = abs(nlw - nrw) / totalWidth
                    return cd + 0.8f * wd
                }
                val cl = cost(true)
                val cr = cost(false)
                val goLeft = when {
                    abs(cl - cr) < 1e-4f -> flip
                    else -> cl < cr
                }
                flip = !flip
                if (goLeft) {
                    lane.side = -1
                    leftLanes += lane
                    lc += lane.cardCount
                    lw += lane.width
                } else {
                    lane.side = 1
                    rightLanes += lane
                    rc += lane.cardCount
                    rw += lane.width
                }
            }
            leftLanes.sortWith(
                compareByDescending<CrownLane> { it.width }
                    .thenByDescending { it.cardCount }
                    .thenBy { it.root.person.id },
            )
            rightLanes.sortWith(
                compareByDescending<CrownLane> { it.width }
                    .thenByDescending { it.cardCount }
                    .thenBy { it.root.person.id },
            )
        }

        // 3. Pack lanes beside the trunk axis. The trunk axis is x = 0 here.
        val trunkAxisGap = siblingGap * 1.35f
        var lCursor = -trunkAxisGap * 0.5f
        leftLanes.forEach { lane ->
            lCursor -= lane.width
            lane.left = lCursor
            lCursor -= laneGap
        }
        var rCursor = trunkAxisGap * 0.5f
        rightLanes.forEach { lane ->
            lane.left = rCursor
            rCursor += lane.width + laneGap
        }
        centeredLane?.let { lane ->
            lane.left = -lane.width * 0.5f
        }

        var minRel = Float.POSITIVE_INFINITY
        var maxRel = Float.NEGATIVE_INFINITY
        lanes.forEach { lane ->
            minRel = min(minRel, lane.left)
            maxRel = max(maxRel, lane.left + lane.width)
        }
        val halfExtent = max(abs(minRel), abs(maxRel)).coerceAtLeast(1f).let { it + cardW * 0.12f }
        val posterW = max(1500f, 2f * halfExtent / 0.88f)
        val centerX = posterW * 0.5f

        // 4. Size the trunk before placing the first canopy row above the medallion.
        val topPad = max(TOP_HEADER_CLEARANCE, posterW * 0.115f)
        val topW = max(108f, posterW * 0.075f)
        val bottomW = max(200f, posterW * 0.14f)
        val medallionR = max(60f, bottomW * 0.28f)
        val bottomReserve = 0.94f * bottomW + 78f
        val trunkFrac = 0.275f

        fun rowStemY(row: Int): Float = topPad + cardH + (maxRow - row) * rowStep

        val row1Stem = rowStemY(1)
        val boughBand = cardH * 1.28f
        val topPlaqueCy = row1Stem + medallionR + boughBand
        val trunkTopY = topPlaqueCy - medallionR * 0.92f
        var posterH = (trunkTopY + bottomReserve) / (1f - trunkFrac)
        posterH = max(posterH, posterW * 1.16f)
        val bottomY = posterH - bottomReserve

        fun trunkWidthAt(y: Float): Float {
            val span = (bottomY - trunkTopY).coerceAtLeast(1f)
            val t = ((bottomY - y) / span).coerceIn(0f, 1f)
            return bottomW + (topW - bottomW) * t
        }

        // 5. Place every node inside its lane row by row. Rows are centered in the lane
        //    and ordered by DFS preorder, which keeps parent/child limb bundles planar.
        lanes.forEach { lane ->
            for (row in lane.minRow..lane.maxRow) {
                if (row !in lane.rows.indices) continue
                val list = lane.rows[row]
                if (list.isEmpty()) continue
                val rowW = lane.rowWidths[row]
                var cursor = lane.left + (lane.width - rowW) * 0.5f
                list.forEach { node ->
                    val slots = 1 + node.companions.size
                    val gw = node.groupW
                    val groupCenter = cursor + gw * 0.5f
                    val sign: Float = when {
                        lane.side != 0 -> lane.side.toFloat()
                        groupCenter < -0.01f -> -1f
                        groupCenter > 0.01f -> 1f
                        else -> if ((node.person.id.hashCode() and 1) == 0) 1f else -1f
                    }
                    node.sideSign = sign
                    val personRel: Float
                    val compRel = FloatArray(node.companions.size)
                    if (sign > 0f) {
                        personRel = cursor + tiltPad + cardW * 0.5f
                        var c = cursor + tiltPad + cardW + hGap + cardW * 0.5f
                        node.companions.forEachIndexed { k, _ ->
                            compRel[k] = c
                            c += cardW + hGap
                        }
                    } else {
                        val baseC = cursor + gw - tiltPad - cardW * 0.5f
                        personRel = baseC
                        var c = cursor + gw - tiltPad - cardW - hGap - cardW * 0.5f
                        node.companions.forEachIndexed { k, _ ->
                            compRel[k] = c
                            c -= cardW + hGap
                        }
                    }
                    node.relX = personRel
                    node.personCx = centerX + personRel
                    node.companionCx = FloatArray(slots - 1) { centerX + compRel[it] }
                    node.baseY = rowStemY(row)
                    cursor += gw + siblingGap
                }
            }
        }

        // 6. Organic dome: outer columns rise less than the centre, weighted by depth so
        //    the lower fork near the trunk stays untouched while the crown top arches.
        val domeAmp = rowStep * 3.0f
        val widestLane = lanes.maxOfOrNull { it.width } ?: 1f
        val edgeNorm = max(halfExtent, widestLane * 0.5f).coerceAtLeast(1f)
        val nodesByRow = Array(maxRow + 1) { ArrayList<TNode>() }
        lanes.forEach { lane -> lane.nodes.forEach { nodesByRow[it.row].add(it) } }
        val maxDroopStep = rowStep - cardH - 5f * s
        for (row in 1..maxRow) {
            nodesByRow[row].forEach { node ->
                val u = (abs(node.relX) / edgeNorm).coerceIn(0f, 1f)
                val gFrac = (row.toFloat() / maxRow.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val ideal = domeAmp * u.pow(1.6f) * gFrac.pow(1.5f)
                val parent = node.parent
                val cap = if (parent != null && !parent.spine) {
                    parent.droop + maxDroopStep.coerceAtLeast(0f)
                } else {
                    cardH * 0.35f
                }
                node.droop = min(ideal, cap)
                node.baseY += node.droop
            }
        }

        // 7. Outward leaf tilts with deterministic jitter.
        fun hashJitter(id: String, spread: Float): Float {
            val h = id.hashCode()
            return (((h % 101) + 101) % 101 / 100f - 0.5f) * spread
        }
        lanes.forEach { lane ->
            lane.nodes.forEach { node ->
                val u = (abs(node.relX) / edgeNorm).coerceIn(0f, 1f)
                val mag = 0.10f + 0.13f * u + hashJitter(node.person.id, 0.08f)
                node.tiltRad = (node.sideSign * mag).coerceIn(-0.30f, 0.30f)
            }
        }

        // 8. Trunk plaque stack (medallion on top, oldest ancestor at the bottom).
        val lowerCount = (trunkCount - 1).coerceAtLeast(0)
        val plaqueH = max(36f, min(cardH * 1.02f, 58f * max(1f, s / 0.62f)))
        val plaqueFont = min(plaqueH * 0.56f, 24f * (bottomW / 188f).coerceIn(1f, 3.2f))
        val stackGap = max(16f, medallionR * 0.20f)
        val plaqueCy = FloatArray(trunkCount)
        if (trunkCount > 0) {
            plaqueCy[trunkCount - 1] = topPlaqueCy
            if (lowerCount == 1) {
                val topLower = topPlaqueCy + medallionR + stackGap + plaqueH * 0.5f
                val bottomLimit = bottomY - bottomW * 0.16f
                plaqueCy[0] = min(topLower + (bottomLimit - topLower) * 0.35f, bottomLimit - plaqueH * 0.5f)
            } else if (lowerCount > 1) {
                val topLower = topPlaqueCy + medallionR + stackGap + plaqueH * 0.5f
                val bottomLimit = bottomY - bottomW * 0.16f - plaqueH * 0.5f
                val spacing = ((bottomLimit - topLower) / (lowerCount - 1)).coerceAtLeast(plaqueH * 1.25f)
                for (idx in lowerCount - 1 downTo 0) {
                    plaqueCy[idx] = topLower + (lowerCount - 1 - idx) * spacing
                }
            }
        }

        val plaques = forest.spine.mapIndexed { idx, node ->
            val cy = plaqueCy[idx]
            val isTop = idx == trunkCount - 1
            val tw = trunkWidthAt(cy)
            val label = shortArabicLeafName(node.person.name)
            val pw = if (isTop) {
                2f * medallionR
            } else {
                (TreeLayoutEngine.estimateArabicTextWidth(label, plaqueFont) + 30f * (bottomW / 188f).coerceIn(1f, 3f))
                    .coerceIn(58f, (tw * 0.72f).coerceAtLeast(70f))
            }
            val ph = if (isTop) 2f * medallionR else plaqueH
            TrunkPlaque(
                person = node.person,
                indexFromBottom = idx,
                totalCount = trunkCount,
                cx = centerX,
                cy = cy,
                width = pw,
                height = ph,
                trunkWidthAtY = tw,
                isTopTrunk = isTop,
            )
        }

        val trunkGeometry = TrunkGeometry(
            centerX = centerX,
            topY = trunkTopY,
            bottomY = bottomY,
            rootBaseY = bottomY + 0.55f * bottomW,
            topWidth = topW,
            bottomWidth = bottomW,
            hasLowerSideBranches = trunkCount > 1,
            plaques = plaques,
        )

        val cards = ArrayList<PersonCard>(n)
        val limbs = ArrayList<OakLimb>()
        val links = ArrayList<TreeLink>()
        val leafIds = HashSet<String>()

        // 9. Trunk ancestor cards.
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            cards += PersonCard(
                person = node.person,
                x = plaque.cx - plaque.width * 0.5f,
                y = plaque.cy - plaque.height * 0.5f,
                width = plaque.width,
                height = plaque.height,
                isSpouse = false,
                level = node.row,
                tiltAngle = 0f,
                role = LeafRole.TRUNK_FOUNDER,
                stemX = plaque.cx,
                stemY = plaque.cy,
                leafScale = s,
            )
            leafIds += node.person.id
        }

        // 10. Trunk companions beside their ancestor's plaque.
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            val isTop = idx == trunkCount - 1
            val tw = trunkWidthAt(plaque.cy)
            val baseExtent = if (isTop) max(medallionR, tw * 0.5f) else tw * 0.5f
            val stemY = if (isTop) plaque.cy + medallionR * 0.72f else plaque.cy
            node.companions.forEachIndexed { k, spouse ->
                val side = if (k % 2 == 0) 1f else -1f
                val tier = k / 2
                val stemX = centerX + side * (
                    baseExtent + 0.22f * cardW + cardW * 0.5f + tier * (cardW + hGap + 8f * s)
                    )
                val jitter = hashJitter(spouse.id, 0.05f)
                val tilt = (side * (0.10f + 0.03f * tier) + jitter).coerceIn(-0.28f, 0.28f)
                cards += PersonCard(
                    person = spouse,
                    x = stemX - cardW * 0.5f,
                    y = stemY - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = true,
                    level = node.row,
                    tiltAngle = tilt,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = stemX,
                    stemY = stemY,
                    leafScale = s,
                )
                val trunkHalfHere = trunkWidthAt(stemY) * 0.5f
                val startX = if (isTop) {
                    centerX + side * medallionR * 0.72f
                } else {
                    centerX + side * trunkHalfHere * 0.92f
                }
                val twigY = stemY + 2.2f * s
                val twigW0 = max(2.2f, 4.8f * s)
                val twigW1 = max(1.4f, 2.2f * s)
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(startX, twigY, twigW0),
                        BranchWaypoint(stemX, stemY + 0.5f, twigW1),
                    ),
                    startDirX = side,
                    startDirY = 0f,
                    endDirX = side,
                    endDirY = 0f,
                    flare = 1.15f,
                    softRoot = true,
                    tension0 = 0.22f,
                    tension1 = 0.22f,
                    parentId = node.person.id,
                    childId = spouse.id,
                )
                links += TreeLink(
                    x1 = startX,
                    y1 = twigY,
                    x2 = stemX,
                    y2 = stemY,
                    startLevel = node.row,
                    targetLevel = node.row,
                    isLeafLink = true,
                    parentId = node.person.id,
                    childId = spouse.id,
                )
            }
        }

        // 11. Canopy cards.
        lanes.forEach { lane ->
            lane.nodes.forEach { node ->
                val cx = node.personCx
                cards += PersonCard(
                    person = node.person,
                    x = cx - cardW * 0.5f,
                    y = node.baseY - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = false,
                    level = node.row,
                    tiltAngle = node.tiltRad,
                    role = node.role,
                    stemX = cx,
                    stemY = node.baseY,
                    leafScale = s,
                )
                if (node.children.isEmpty()) leafIds += node.person.id
                node.companions.forEachIndexed { k, spouse ->
                    val scx = node.companionCx[k]
                    val mag = 0.11f + 0.13f * (abs(scx - centerX) / edgeNorm).coerceIn(0f, 1f) +
                        hashJitter(spouse.id, 0.09f)
                    val tilt = (node.sideSign * mag).coerceIn(-0.32f, 0.32f)
                    cards += PersonCard(
                        person = spouse,
                        x = scx - cardW * 0.5f,
                        y = node.baseY - cardH,
                        width = cardW,
                        height = cardH,
                        isSpouse = true,
                        level = node.row,
                        tiltAngle = tilt,
                        role = LeafRole.COMPANION_SPOUSE,
                        stemX = scx,
                        stemY = node.baseY,
                        leafScale = s,
                    )
                }
            }
        }

        // 12. Parent -> child limbs inside each lane's empty inter-row bands.
        val minLimbW = 1.5f
        lanes.forEach { lane ->
            lane.nodes.forEach { parent ->
                if (parent.children.isEmpty()) return@forEach
                val (exitX, exitY) = TreeLayoutEngine.crownExit(
                    parent.personCx,
                    parent.baseY,
                    Math.toDegrees(parent.tiltRad.toDouble()).toFloat(),
                    cardH,
                )
                val leadY = parent.baseY - cardH - 3f * s
                parent.children.forEach { child ->
                    val childX = child.personCx
                    val childY = child.baseY
                    val gap = leadY - childY
                    if (gap <= 0.5f) return@forEach
                    val chord = hypot(childX - exitX, childY - leadY).coerceAtLeast(1f)
                    val control = min(0.54f * gap, chord * 0.86f)
                    val tension = (control / chord).coerceIn(0.001f, 0.86f)
                    val w0 = ((5.2f + 1.32f * sqrt(child.subtreeCount.toFloat())) * s)
                        .coerceIn(2.7f * s, cardW * 0.52f)
                    val w1 = if (child.children.isEmpty()) max(minLimbW, 2.1f * s) else max(2.4f * s, w0 * 0.58f)
                    limbs += OakLimb(
                        waypoints = listOf(
                            BranchWaypoint(exitX, exitY, w0),
                            BranchWaypoint(childX, childY, w1),
                        ),
                        startDirX = 0f,
                        startDirY = -1f,
                        endDirX = 0f,
                        endDirY = -1f,
                        flare = 1.38f,
                        softRoot = false,
                        tension0 = tension,
                        tension1 = tension,
                        parentId = parent.person.id,
                        childId = child.person.id,
                        leadY = leadY,
                    )
                    links += TreeLink(
                        x1 = exitX,
                        y1 = exitY,
                        x2 = childX,
                        y2 = childY,
                        startLevel = parent.row,
                        targetLevel = child.row,
                        isLeafLink = child.children.isEmpty(),
                        parentId = parent.person.id,
                        childId = child.person.id,
                    )
                }
            }
        }

        // 13. Root boughs from behind the medallion to each lane's root card.
        lanes.forEach { lane ->
            val root = lane.root
            val parentSpine = root.parent ?: forest.top
            val sideSgn = when {
                root.personCx < centerX - 0.5f -> -1f
                root.personCx > centerX + 0.5f -> 1f
                else -> lane.side.toFloat().let { if (it == 0f) (if ((root.person.id.hashCode() and 1) == 0) 1f else -1f) else it }
            }
            val startX = centerX + sideSgn * topW * 0.07f
            val startY = topPlaqueCy + medallionR * 0.10f
            val endX = root.personCx
            val endY = root.baseY
            val dyUp = startY - endY
            val dx = endX - startX
            if (dyUp <= 2f) return@forEach
            if (root.row <= 1) {
                val chord = hypot(dx, dyUp).coerceAtLeast(1f)
                val sdx = sideSgn
                val sdy = -0.16f
                val sl = hypot(sdx, sdy)
                val sdxN = sdx / sl
                val sdyN = sdy / sl
                val edxN = sideSgn * 0.10f
                val edyN = -0.995f
                val el = hypot(edxN, edyN)
                val edx = edxN / el
                val edy = edyN / el
                val t0 = min(0.40f, 0.86f * dyUp / (abs(sdyN) * chord).coerceAtLeast(1e-3f))
                val t1 = min(0.42f, 0.86f * dyUp / (abs(edy) * chord).coerceAtLeast(1e-3f))
                val w0 = ((7.5f + 1.65f * sqrt(root.subtreeCount.toFloat())) * s)
                    .coerceIn(4.5f * s, cardW * 0.60f)
                val w1 = max(2.2f * s, w0 * 0.34f)
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(startX, startY, w0),
                        BranchWaypoint(endX, endY, w1),
                    ),
                    startDirX = sdxN,
                    startDirY = sdyN,
                    endDirX = edx,
                    endDirY = edy,
                    flare = 1.40f,
                    softRoot = true,
                    tension0 = t0,
                    tension1 = t1,
                    parentId = parentSpine.person.id,
                    childId = root.person.id,
                )
                links += TreeLink(
                    x1 = startX,
                    y1 = startY,
                    x2 = endX,
                    y2 = endY,
                    startLevel = parentSpine.row,
                    targetLevel = root.row,
                    isLeafLink = root.children.isEmpty(),
                    parentId = parentSpine.person.id,
                    childId = root.person.id,
                )
            } else {
                // Multi-ancestor trunks: travel in the empty band just below the first
                // canopy row, then rise inside this lane's own (empty) lower column.
                val routeY = row1Stem + cardH * 0.22f
                val bendX = endX.coerceIn(lane.left + cardW * 0.4f, lane.left + lane.width - cardW * 0.4f)
                val w0 = ((7.5f + 1.65f * sqrt(root.subtreeCount.toFloat())) * s)
                    .coerceIn(4.5f * s, cardW * 0.60f)
                val midW = max(2.8f * s, w0 * 0.46f)
                // Horizontal bough segment in the empty band under row 1.
                val chordA = hypot(bendX - startX, startY - routeY).coerceAtLeast(1f)
                val tA = min(0.45f, 0.85f * (startY - routeY).coerceAtLeast(1f) / chordA)
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(startX, startY, w0),
                        BranchWaypoint(bendX, routeY, midW),
                    ),
                    startDirX = sideSgn,
                    startDirY = -0.25f,
                    endDirX = sideSgn,
                    endDirY = 0f,
                    flare = 1.32f,
                    softRoot = true,
                    tension0 = tA,
                    tension1 = tA * 0.6f,
                    parentId = parentSpine.person.id,
                    childId = root.person.id,
                )
                // Vertical rise inside the lane's private column up to the root card.
                val rise = routeY - endY
                if (rise > 2f) {
                    limbs += OakLimb(
                        waypoints = listOf(
                            BranchWaypoint(bendX, routeY, midW),
                            BranchWaypoint(endX, endY, max(1.8f * s, midW * 0.6f)),
                        ),
                        startDirX = 0f,
                        startDirY = -1f,
                        endDirX = 0f,
                        endDirY = -1f,
                        flare = 1.2f,
                        softRoot = false,
                        tension0 = 0.35f,
                        tension1 = 0.35f,
                        parentId = parentSpine.person.id,
                        childId = root.person.id,
                    )
                }
                links += TreeLink(
                    x1 = startX,
                    y1 = startY,
                    x2 = endX,
                    y2 = endY,
                    startLevel = parentSpine.row,
                    targetLevel = root.row,
                    isLeafLink = root.children.isEmpty(),
                    parentId = parentSpine.person.id,
                    childId = root.person.id,
                )
            }
        }

        // 14. Poster metadata.
        val canopyCards = cards.filter { it.role != LeafRole.TRUNK_FOUNDER }
        val canopyTopY = canopyCards.minOfOrNull { it.y } ?: topPad
        val canopyBottomY = canopyCards.maxOfOrNull { it.y + it.height } ?: topPlaqueCy
        val crownMidY = (canopyTopY + canopyBottomY) * 0.5f
        val crownRx = (halfExtent + cardW * 0.4f).coerceAtLeast(120f)
        val crownRy = ((canopyBottomY - canopyTopY) * 0.5f + cardH).coerceAtLeast(120f)
        val baseSpec = PosterSpec.forStyle(tree.style)
        val spec = baseSpec.copy(
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = crownMidY,
            canopyRx = crownRx,
            canopyRy = crownRy,
            crownY = trunkTopY,
            ringOriginY = trunkTopY,
            ringRx = crownRx,
            ringRy = crownRy,
            trunkWaistX = centerX,
            trunkWaistY = (trunkTopY + bottomY) * 0.5f,
            trunkTopY = trunkTopY,
            trunkBottomY = bottomY,
            trunkTopW = topW,
            trunkBottomW = bottomW,
        )
        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = tree.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeometry,
            cards = cards,
            limbs = limbs,
            links = links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxRow + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxRow,
            crownX = centerX,
            crownY = trunkTopY,
            canopyRadius = (crownRx + crownRy) * 0.5f,
            canopyRadiusX = crownRx,
            canopyRadiusY = crownRy,
            canopyCenterY = crownMidY,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
        )
    }

    // ------------------------------------------------------------------
    // Organic candelabra crown (previous revision, kept for reference)
    // ------------------------------------------------------------------

    private fun buildOrganicV2(
        tree: FamilyTree,
        trunkChain: List<Person>,
        forest: Forest,
    ): TreeLayout {
        val n = tree.persons.size
        val maxRow = forest.maxRow
        val trunkCount = forest.spine.size

        val cardWUnit = 74f
        val cardHUnit = 98f
        val hGapUnit = 14f
        val tiltPadUnit = 6f
        val childGapUnit = 12f
        val rootGapUnit = 28f

        val roots = ArrayList<TNode>()
        forest.spine.forEach { sp ->
            sp.children.filter { !it.spine }.forEach { roots += it }
        }

        fun measureNode(node: TNode) {
            var count = 1 + node.companions.size
            var span = 0
            node.children.forEach { child ->
                measureNode(child)
                count += child.subtreeCount
                span = max(span, child.depthSpan + 1)
            }
            node.subtreeCount = count
            node.depthSpan = span
        }
        roots.forEach { measureNode(it) }

        fun unitGroup(node: TNode): Float {
            val slots = 1 + node.companions.size
            return slots * cardWUnit + (slots - 1) * hGapUnit + 2f * tiltPadUnit
        }

        fun measureLane(node: TNode): Float {
            val own = unitGroup(node)
            val kids = if (node.children.isEmpty()) {
                0f
            } else {
                node.children.fold(0f) { acc, ch -> acc + measureLane(ch) } +
                    childGapUnit * (node.children.size - 1)
            }
            node.laneUnitW = max(own, kids)
            return node.laneUnitW
        }
        roots.forEach { measureLane(it) }

        val totalUnit = roots.fold(0f) { acc, r -> acc + r.laneUnitW } +
            rootGapUnit * max(0, roots.size - 1)
        val s0 = (64f / n.coerceAtLeast(1).toFloat()).pow(0.15f).coerceIn(0.34f, 0.94f)
        val s = if (totalUnit > 0f) {
            min(s0, 4200f * 0.91f / totalUnit).coerceAtLeast(0.30f)
        } else {
            s0
        }
        val cardW = cardWUnit * s
        val cardH = cardHUnit * s
        val hGap = hGapUnit * s
        val tiltPad = tiltPadUnit * s
        val childGap = childGapUnit * s
        val rootGap = rootGapUnit * s
        val slotStep = cardW + hGap

        // Split whole subtrees between the two canopy halves, balancing card counts.
        val leftRoots = ArrayList<TNode>()
        val rightRoots = ArrayList<TNode>()
        val singleRoot = roots.size == 1
        if (singleRoot) {
            val r = roots[0]
            r.laneWidth = r.laneUnitW * s
            r.laneLeft = -r.laneWidth * 0.5f
            r.laneCenter = 0f
        } else if (roots.size > 1) {
            val sorted = roots.sortedWith(
                compareByDescending<TNode> { it.subtreeCount }
                    .thenByDescending { it.depthSpan }
                    .thenBy { it.person.id },
            )
            var lc = 0
            var rc = 0
            var lw = 0f
            var rw = 0f
            val totalCount = roots.sumOf { it.subtreeCount }.coerceAtLeast(1)
            var flip = false
            sorted.forEach { node ->
                fun cost(goLeft: Boolean): Float {
                    val nlc = lc + if (goLeft) node.subtreeCount else 0
                    val nrc = rc + if (goLeft) 0 else node.subtreeCount
                    val nlw = lw + if (goLeft) node.laneUnitW else 0f
                    val nrw = rw + if (goLeft) 0f else node.laneUnitW
                    val cd = abs(nlc - nrc).toFloat() / totalCount
                    val wd = abs(nlw - nrw) / totalUnit.coerceAtLeast(1f)
                    return cd + 0.45f * wd
                }
                val cLeft = cost(true)
                val cRight = cost(false)
                val goLeft = when {
                    abs(cLeft - cRight) < 1e-4f -> flip
                    else -> cLeft < cRight
                }
                flip = !flip
                if (goLeft) {
                    leftRoots += node
                    lc += node.subtreeCount
                    lw += node.laneUnitW
                } else {
                    rightRoots += node
                    rc += node.subtreeCount
                    rw += node.laneUnitW
                }
            }
            val order = compareByDescending<TNode> { it.depthSpan }
                .thenByDescending { it.subtreeCount }
                .thenBy { it.person.id }
            leftRoots.sortWith(order)
            rightRoots.sortWith(order)

            val centerGap = rootGap
            var cursor = -centerGap * 0.5f
            leftRoots.forEach { node ->
                val w = node.laneUnitW * s
                cursor -= w
                node.laneLeft = cursor
                node.laneWidth = w
                node.laneCenter = cursor + w * 0.5f
                cursor -= rootGap
            }
            cursor = centerGap * 0.5f
            rightRoots.forEach { node ->
                val w = node.laneUnitW * s
                node.laneLeft = cursor
                node.laneWidth = w
                node.laneCenter = cursor + w * 0.5f
                cursor += w + rootGap
            }
        }

        var minRelX = Float.POSITIVE_INFINITY
        var maxRelX = Float.NEGATIVE_INFINITY
        roots.forEach { r ->
            minRelX = min(minRelX, r.laneLeft)
            maxRelX = max(maxRelX, r.laneLeft + r.laneWidth)
        }
        if (roots.isEmpty()) {
            minRelX = 0f
            maxRelX = 0f
        }
        val halfCanopy = max(abs(minRelX), abs(maxRelX)).coerceAtLeast(1f)
        val posterW = if (roots.isEmpty()) 1500f else max(1500f, 2f * halfCanopy / 0.91f)

        // Recursive x placement inside each disjoint lane / child interval.
        fun placeNodeX(node: TNode, leftX: Float, width: Float) {
            val center = leftX + width * 0.5f
            val slots = 1 + node.companions.size
            val groupW = slots * cardW + (slots - 1) * hGap + 2f * tiltPad
            val gLeft = center - groupW * 0.5f
            val sign = when {
                center > 1e-3f -> 1f
                center < -1e-3f -> -1f
                else -> if ((node.person.id.hashCode() and 1) == 0) 1f else -1f
            }
            node.sideSign = sign
            node.companionCx = FloatArray(node.companions.size)
            if (sign > 0f) {
                val pcx = gLeft + tiltPad + cardW * 0.5f
                node.personCx = pcx
                node.companions.forEachIndexed { k, _ ->
                    node.companionCx[k] = pcx + (k + 1) * slotStep
                }
            } else {
                val pcx = gLeft + groupW - tiltPad - cardW * 0.5f
                node.personCx = pcx
                node.companions.forEachIndexed { k, _ ->
                    node.companionCx[k] = pcx - (k + 1) * slotStep
                }
            }
            if (node.children.isNotEmpty()) {
                val childTotal = node.children.fold(0f) { acc, ch -> acc + ch.laneUnitW * s } +
                    childGap * (node.children.size - 1)
                var cx = center - childTotal * 0.5f
                node.children.forEach { child ->
                    val cw = child.laneUnitW * s
                    placeNodeX(child, cx, cw)
                    cx += cw + childGap
                }
            }
        }
        roots.forEach { root -> placeNodeX(root, root.laneLeft, root.laneWidth) }

        val maxStep = cardH * 1.46f
        val minStep = cardH * 1.13f
        var maxLaneHeight = 0f
        roots.forEach { root ->
            val t = (abs(root.laneCenter) / halfCanopy).coerceIn(0f, 1f)
            val factor = 1f - 0.32f * t.pow(1.2f)
            val step = (maxStep * factor).coerceAtLeast(minStep)
            fun assign(node: TNode, depth: Int) {
                node.depthInLane = depth
                node.laneStep = step
                node.children.forEach { assign(it, depth + 1) }
            }
            assign(root, 0)
            maxLaneHeight = max(maxLaneHeight, root.depthSpan * step + cardH)
        }

        fun assignTilt(node: TNode) {
            val frac = (abs(node.personCx) / halfCanopy).coerceIn(0f, 1f)
            val h = node.person.id.hashCode()
            val jitter = (((h % 41) + 41) % 41 / 40f - 0.5f) * 0.03f
            val mag = 0.045f + 0.07f * frac
            node.tiltRad = (node.sideSign * mag + jitter).coerceIn(-0.17f, 0.17f)
            node.children.forEach { assignTilt(it) }
        }
        roots.forEach { assignTilt(it) }

        // Poster / trunk proportions.
        val topW = max(118f, 0.066f * posterW)
        val bottomW = max(188f, 0.160f * posterW)
        val decorScale = (bottomW / 198f).coerceIn(1f, 3f)
        val medallionR = 50f * decorScale
        val plaqueH = (0.028f * posterW).coerceIn(44f, 84f)
        val trunkFrac = (0.30f + 0.015f * (trunkCount - 1)).coerceIn(0.30f, 0.42f)
        val headerFrac = 0.065f
        val bottomReserve = 0.939f * bottomW + 46f

        val topPlaqueOffset = medallionR * 0.95f
        val compStemOffset = 0.10f * cardH
        val boughStartOffset = topPlaqueOffset - 0.90f * cardH - 18f * s
        val boughRise = (cardH * 1.6f + 20f * s).coerceAtLeast(60f * s)
        val riseAboveTrunk = boughRise - boughStartOffset
        val crownNeeded = maxLaneHeight + riseAboveTrunk

        val stackGap = max(20f * s, medallionR * 0.14f)
        val bottomPad = plaqueH * 1.25f
        val minTrunkH = if (trunkCount <= 1) {
            topPlaqueOffset + medallionR + bottomPad
        } else {
            val secondCy = topPlaqueOffset + medallionR + stackGap + plaqueH * 0.5f
            secondCy + (trunkCount - 2) * plaqueH * 1.4f + plaqueH * 0.5f + bottomPad
        }

        var posterH = posterW * 1.18f
        var trunkH = trunkFrac * posterH
        var headerClear = max(300f, headerFrac * posterH)
        var solved = false
        var iter = 0
        while (iter < 8 && !solved) {
            iter++
            val content = crownNeeded + bottomReserve
            var h = max(content / (1f - trunkFrac - headerFrac), posterW * 1.18f)
            h = max(h, (content + max(300f, headerFrac * h)) / (1f - trunkFrac))
            val th = max(trunkFrac * h, minTrunkH)
            val needTop = max(300f, headerFrac * h) + crownNeeded
            val neededH = max(h, needTop + bottomReserve + th)
            posterH = neededH
            trunkH = max(trunkFrac * posterH, minTrunkH)
            headerClear = max(300f, headerFrac * posterH)
            if (neededH <= h + 0.5f || iter == 8) solved = true
        }
        val bottomY = posterH - bottomReserve
        val trunkTopY = bottomY - trunkH
        val topPlaqueCy = trunkTopY + topPlaqueOffset
        val rootBaseY = trunkTopY - riseAboveTrunk
        val boughStartY = trunkTopY + boughStartOffset
        val centerX = posterW * 0.5f

        fun trunkWidthAtY(y: Float): Float {
            val t = ((bottomY - y) / trunkH.coerceAtLeast(1f)).coerceIn(0f, 1f)
            return bottomW + (topW - bottomW) * t
        }

        // Trunk plaque y positions (bottom -> top; the top plaque is the medallion).
        val plaqueCy = FloatArray(trunkCount)
        if (trunkCount > 0) {
            plaqueCy[trunkCount - 1] = topPlaqueCy
            if (trunkCount >= 2) {
                plaqueCy[trunkCount - 2] = topPlaqueCy + medallionR + stackGap + plaqueH * 0.5f
                if (trunkCount >= 3) {
                    val topLower = plaqueCy[trunkCount - 2]
                    val lowLimit = bottomY - bottomPad
                    val spacing = ((lowLimit - topLower) / (trunkCount - 2))
                        .coerceAtLeast(plaqueH * 1.3f)
                    for (idx in trunkCount - 3 downTo 0) {
                        plaqueCy[idx] = topLower + (trunkCount - 2 - idx) * spacing
                    }
                }
            }
        }

        val plaques = forest.spine.mapIndexed { idx, node ->
            val cy = plaqueCy[idx]
            val isTop = idx == trunkCount - 1
            val tw = trunkWidthAtY(cy)
            val label = shortArabicLeafName(node.person.name)
            val font = min(plaqueH * 0.56f, 24f * decorScale)
            val pw = if (isTop) {
                2f * medallionR
            } else {
                (TreeLayoutEngine.estimateArabicTextWidth(label, font) + 28f * decorScale)
                    .coerceIn(50f, (tw * 0.74f).coerceAtLeast(60f))
            }
            val ph = if (isTop) 2f * medallionR else plaqueH
            TrunkPlaque(
                person = node.person,
                indexFromBottom = idx,
                totalCount = trunkCount,
                cx = centerX,
                cy = cy,
                width = pw,
                height = ph,
                trunkWidthAtY = tw,
                isTopTrunk = isTop,
            )
        }

        val trunkGeometry = TrunkGeometry(
            centerX = centerX,
            topY = trunkTopY,
            bottomY = bottomY,
            rootBaseY = bottomY + 0.55f * 0.939f * bottomW,
            topWidth = topW,
            bottomWidth = bottomW,
            hasLowerSideBranches = trunkCount > 1,
            plaques = plaques,
        )

        val cards = ArrayList<PersonCard>(n)
        val limbs = ArrayList<OakLimb>()
        val links = ArrayList<TreeLink>()
        val leafIds = HashSet<String>()

        // Trunk ancestor cards.
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            cards += PersonCard(
                person = node.person,
                x = plaque.cx - plaque.width * 0.5f,
                y = plaque.cy - plaque.height * 0.5f,
                width = plaque.width,
                height = plaque.height,
                isSpouse = false,
                level = node.row,
                tiltAngle = 0f,
                role = LeafRole.TRUNK_FOUNDER,
                stemX = plaque.cx,
                stemY = plaque.cy,
                leafScale = 1f,
            )
        }

        // Trunk companions hanging beside their ancestor's plaque.
        forest.spine.forEachIndexed { idx, node ->
            val plaque = plaques[idx]
            val yStem = plaque.cy + compStemOffset
            val isTop = idx == trunkCount - 1
            val tw = trunkWidthAtY(plaque.cy)
            val baseExtent = if (isTop) max(medallionR, tw * 0.5f) else tw * 0.5f
            node.companions.forEachIndexed { k, spouse ->
                val side = if (k % 2 == 0) 1f else -1f
                val tier = k / 2
                val stemX = centerX + side * (
                    baseExtent + 0.16f * cardW + cardW * 0.5f + tier * slotStep
                    )
                val sh = spouse.id.hashCode()
                val jitter = (((sh % 31) + 31) % 31 / 30f - 0.5f) * 0.025f
                val tilt = (side * (0.10f + 0.02f * tier) + jitter).coerceIn(-0.18f, 0.18f)
                cards += PersonCard(
                    person = spouse,
                    x = stemX - cardW * 0.5f,
                    y = yStem - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = true,
                    level = node.row,
                    tiltAngle = tilt,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = stemX,
                    stemY = yStem,
                    leafScale = s,
                )
                val startX = if (isTop) {
                    centerX + side * medallionR * 0.55f
                } else {
                    centerX + side * tw * 0.47f
                }
                val twigW0 = max(2.6f, 5.5f * s)
                val twigW1 = max(1.8f, 2.6f * s)
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(startX, yStem, twigW0),
                        BranchWaypoint(stemX, yStem, twigW1),
                    ),
                    startDirX = side,
                    startDirY = 0f,
                    endDirX = side,
                    endDirY = 0f,
                    flare = 1.12f,
                    softRoot = true,
                    tension0 = 0.22f,
                    tension1 = 0.22f,
                    parentId = node.person.id,
                    childId = spouse.id,
                )
            }
        }

        // Crown cards and tilts.
        fun companionTilt(node: TNode, k: Int, spouse: Person): Float {
            val frac = (abs(node.personCx) / halfCanopy).coerceIn(0f, 1f)
            val h = spouse.id.hashCode()
            val jitter = (((h % 41) + 41) % 41 / 40f - 0.5f) * 0.025f
            val mag = (0.075f + 0.075f * frac + 0.015f * k).coerceAtMost(0.18f)
            return (node.sideSign * mag + jitter).coerceIn(-0.19f, 0.19f)
        }

        fun emitNode(node: TNode) {
            val absX = centerX + node.personCx
            val tilt = node.tiltRad
            cards += PersonCard(
                person = node.person,
                x = absX - cardW * 0.5f,
                y = node.baseY - cardH,
                width = cardW,
                height = cardH,
                isSpouse = false,
                level = node.row,
                tiltAngle = tilt,
                role = when {
                    node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                    node.parent?.spine == true || node.parent == null -> LeafRole.ORIGIN_MAJOR
                    else -> LeafRole.ORIGIN_BRANCH
                },
                stemX = absX,
                stemY = node.baseY,
                leafScale = s,
            )
            if (node.children.isEmpty()) leafIds += node.person.id
            node.companions.forEachIndexed { k, spouse ->
                val sx = centerX + node.companionCx[k]
                val st = companionTilt(node, k, spouse)
                cards += PersonCard(
                    person = spouse,
                    x = sx - cardW * 0.5f,
                    y = node.baseY - cardH,
                    width = cardW,
                    height = cardH,
                    isSpouse = true,
                    level = node.row,
                    tiltAngle = st,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = sx,
                    stemY = node.baseY,
                    leafScale = s,
                )
            }
            node.children.forEach { emitNode(it) }
        }

        fun assignBase(root: TNode) {
            fun walk(node: TNode) {
                node.baseY = rootBaseY - node.depthInLane * root.laneStep
                node.children.forEach { walk(it) }
            }
            walk(root)
        }
        roots.forEach { root ->
            assignBase(root)
            emitNode(root)
        }

        // Root boughs: fan out inside the empty band between trunk top and root stems.
        roots.forEach { root ->
            val endX = centerX + root.personCx
            val endY = rootBaseY
            val single = singleRoot
            val sideSgn = when {
                single -> 0f
                root.laneCenter > 0f -> 1f
                root.laneCenter < 0f -> -1f
                else -> if (root.personCx >= 0f) 1f else -1f
            }
            val startX = centerX + (if (sideSgn == 0f) 0f else sideSgn * 0.08f * topW)
            val startY = boughStartY
            val dx = endX - startX
            val dy = endY - startY
            val chord = hypot(dx, dy).coerceAtLeast(1f)
            val sdx: Float
            val sdy: Float
            val edx: Float
            val edy: Float
            if (sideSgn == 0f) {
                sdx = 0f; sdy = -1f; edx = 0f; edy = -1f
            } else {
                val sl = hypot(sideSgn, -0.10f)
                sdx = sideSgn / sl; sdy = -0.10f / sl
                val el = hypot(sideSgn * 0.02f, -1f)
                edx = sideSgn * 0.02f / el; edy = -1f / el
            }
            val band = (startY - endY).coerceAtLeast(1f)
            val t0 = min(0.34f, 0.78f * band / (abs(sdy) * chord).coerceAtLeast(1e-3f))
            val t1 = min(0.34f, 0.85f * band / (abs(edy) * chord).coerceAtLeast(1e-3f))
            val w0 = ((8f + 1.8f * sqrt(root.subtreeCount.toFloat())) * s)
                .coerceAtLeast(4f * s)
                .coerceAtMost(cardW * 0.45f)
            val w1 = max(2f * s, w0 * 0.32f)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(startX, startY, w0),
                    BranchWaypoint(endX, endY, w1),
                ),
                startDirX = sdx,
                startDirY = sdy,
                endDirX = edx,
                endDirY = edy,
                flare = 1.28f,
                softRoot = true,
                tension0 = t0,
                tension1 = t1,
                parentId = root.parent?.person?.id ?: trunkChain.last().id,
                childId = root.person.id,
            )
            links += TreeLink(
                x1 = startX,
                y1 = startY,
                x2 = endX,
                y2 = endY,
                startLevel = root.parent?.row ?: 0,
                targetLevel = root.row,
                parentId = root.parent?.person?.id ?: trunkChain.last().id,
                childId = root.person.id,
            )
        }

        // Parent -> child limbs inside each lane's empty inter-row band.
        fun emitChildLimbs(parent: TNode) {
            val parentX = centerX + parent.personCx
            val parentY = parent.baseY
            val exit = TreeLayoutEngine.crownExit(
                parentX,
                parentY,
                Math.toDegrees(parent.tiltRad.toDouble()).toFloat(),
                cardH,
            )
            val leadY = parentY - cardH - 3f * s
            parent.children.forEach { child ->
                val childX = centerX + child.personCx
                val childY = child.baseY
                val gap = leadY - childY
                if (gap <= 0.5f) return@forEach
                val chord = hypot(childX - exit.first, childY - leadY).coerceAtLeast(1f)
                val control = min(0.54f * gap, chord * 0.86f)
                val tension = (control / chord).coerceIn(0.001f, 0.86f)
                val w0 = ((5.2f + 1.15f * sqrt(child.subtreeCount.toFloat())) * s)
                    .coerceAtLeast(2.6f * s)
                    .coerceAtMost(cardW * 0.42f)
                val w1 = if (child.children.isEmpty()) {
                    max(1.6f, 2.4f * s)
                } else {
                    max(2.6f, w0 * 0.55f)
                }
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(exit.first, exit.second, w0),
                        BranchWaypoint(childX, childY, w1),
                    ),
                    startDirX = 0f,
                    startDirY = -1f,
                    endDirX = 0f,
                    endDirY = -1f,
                    flare = 1.35f,
                    softRoot = false,
                    tension0 = tension,
                    tension1 = tension,
                    parentId = parent.person.id,
                    childId = child.person.id,
                    leadY = leadY,
                )
                links += TreeLink(
                    x1 = exit.first,
                    y1 = exit.second,
                    x2 = childX,
                    y2 = childY,
                    startLevel = parent.row,
                    targetLevel = child.row,
                    parentId = parent.person.id,
                    childId = child.person.id,
                )
                emitChildLimbs(child)
            }
        }
        roots.forEach { root -> emitChildLimbs(root) }

        val canopyTopY = rootBaseY - maxLaneHeight
        val crownMidY = (canopyTopY + rootBaseY) * 0.5f
        val crownRy = ((rootBaseY - canopyTopY) * 0.5f + cardH).coerceAtLeast(120f)
        val crownRx = (halfCanopy + tiltPad * 2f).coerceAtLeast(120f)
        val baseSpec = PosterSpec.forStyle(tree.style)
        val spec = baseSpec.copy(
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = crownMidY,
            canopyRx = crownRx,
            canopyRy = crownRy,
            crownY = trunkTopY,
            ringOriginY = trunkTopY,
            ringRx = crownRx,
            ringRy = crownRy,
            trunkWaistX = centerX,
            trunkWaistY = (trunkTopY + bottomY) * 0.5f,
            trunkTopY = trunkTopY,
            trunkBottomY = bottomY,
            trunkTopW = topW,
            trunkBottomW = bottomW,
        )
        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = tree.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeometry,
            cards = cards,
            limbs = limbs,
            links = links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxRow + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxRow,
            crownX = centerX,
            crownY = trunkTopY,
            canopyRadius = (crownRx + crownRy) * 0.5f,
            canopyRadiusX = crownRx,
            canopyRadiusY = crownRy,
            canopyCenterY = crownMidY,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
        )
    }

    // ------------------------------------------------------------------
    // Organic renderer
    // ------------------------------------------------------------------

    private fun buildOrganic(tree: FamilyTree, trunkChain: List<Person>, forest: Forest): TreeLayout {
        val caseBase = TreeLayoutEngine
        val n = tree.persons.size
        val scale = sqrt(150f / n.toFloat()).coerceIn(0.55f, 0.92f)
        val leafW = caseBase.LEAF_WIDTH * scale
        val leafH = caseBase.LEAF_HEIGHT * scale
        val hGap = max(10f, leafW * 0.28f)
        val sibGap = maxOf(20f, leafW * 0.62f, leafH * 0.17f)
        val tiltPad = leafH * 0.065f
        val trunkHalf = 96f
        val splitGap = 16f
        val rowGap = leafH + max(30f, leafH * 0.42f)
        val topPad = TOP_HEADER_CLEARANCE
        val maxRow = forest.maxRow
        val topRowY = topPad + leafH

        // vertical row baselines (bottom-up): row 0 is the oldest ancestor's plaque row.
        val rowY = FloatArray(maxRow + 1) { g -> topRowY + (maxRow - g) * rowGap }

        // Dynamic trunk geometry (heights / plaques align with the tidy rows).
        val trunkCount = forest.spine.size
        val trunkTopIdx = trunkCount - 1
        val trunkPad = 34f
        val trunkTopY = rowY[trunkTopIdx] - trunkPad
        val trunkBottomY = rowY[0] + trunkPad
        val topW = (118f - (trunkCount - 1) * 1.6f).coerceIn(96f, 118f)
        val bottomW = 188f
        val rootBaseY = trunkBottomY + 102f
        val posterH = trunkBottomY + BOTTOM_CLEARANCE
        val dummyTrunk = TrunkGeometry(
            centerX = 0f,
            topY = trunkTopY,
            bottomY = trunkBottomY,
            rootBaseY = rootBaseY,
            topWidth = topW,
            bottomWidth = bottomW,
            hasLowerSideBranches = trunkCount > 1,
            plaques = emptyList(),
        )
        fun trunkHalfAt(y: Float): Float = dummyTrunk.widthAtY(y) * 0.5f

        val metrics = object : Metrics {
            override fun roleOf(node: TNode): LeafRole = when {
                node.spine -> LeafRole.TRUNK_FOUNDER
                node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                node.parent?.spine == true -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            override fun ownW(person: Person, role: LeafRole): Float = leafW
            override fun ownH(person: Person, role: LeafRole): Float = leafH
            override fun compW(person: Person): Float = leafW
            override fun compH(person: Person): Float = leafH
            override fun hGap(): Float = hGap
            override fun siblingGap(): Float = sibGap
            override fun tiltPad(node: TNode, halfSpan: Float): Float = tiltPad
            override fun spineExtents(node: TNode, w: Float, halfSpan: Float, compWs: FloatArray): Pair<Float, Float> {
                val left = max(w * 0.5f, 78f) + 4f
                var right = max(w * 0.5f, 78f) + 4f
                if (compWs.isNotEmpty()) {
                    var compTotal = 0f
                    compWs.forEachIndexed { idx, cw ->
                        if (idx > 0) compTotal += hGap
                        compTotal += cw
                    }
                    val compStart = trunkHalf + 10f
                    right = max(right, compStart + compTotal + tiltPad)
                }
                return left to right
            }
            override fun spineSplitGap(): Float = splitGap
            override fun leafScale(): Float = scale
        }
        sizeNodes(forest, metrics)
        val halfW = computeCompact(forest, metrics) { row -> dummyTrunk.widthAtY(rowY[row]) * 0.5f }
        val sideMargin = max(SIDE_MARGIN_MIN, leafW * 1.15f)
        val posterW = 2f * halfW + 2f * sideMargin
        val centerX = posterW * 0.5f

        // Plaques (one per trunk ancestor).
        val plaqueH = if (trunkCount == 1) 46f else min(40f, rowGap * 0.44f)
        val plaqueFont = min(plaqueH * 0.56f, 24f)
        val plaqueMetrics = forest.spine.map { node ->
            val label = shortArabicLeafName(node.person.name)
            Triple(label, plaqueH, plaqueFont)
        }
        val plaques = forest.spine.mapIndexed { idx, node ->
            val person = node.person
            val cy = rowY[idx]
            val trunkWAtY = dummyTrunk.widthAtY(cy)
            val label = shortArabicLeafName(person.name)
            val font = min(plaqueH * 0.56f, 24f)
            val maxW = (trunkWAtY * 0.74f).coerceAtLeast(60f)
            val pw = (TreeLayoutEngine.estimateArabicTextWidth(label, font) + 28f).coerceIn(50f, maxW)
            TrunkPlaque(
                person = person,
                indexFromBottom = idx,
                totalCount = trunkCount,
                cx = centerX,
                cy = cy,
                width = pw,
                height = plaqueH,
                trunkWidthAtY = trunkWAtY,
                isTopTrunk = idx == trunkTopIdx,
            )
        }
        val trunkGeometry = dummyTrunk.copy(centerX = centerX, plaques = plaques)

        val cards = ArrayList<PersonCard>(n)
        val limbs = ArrayList<OakLimb>()
        val links = ArrayList<TreeLink>()
        val leafIds = HashSet<String>()
        val cardIds = HashSet<String>()

        // Absolute placement for every node.
        forest.all.forEach { node ->
            node.personCx += centerX
            node.anchor = node.personCx
            node.companionCx.forEachIndexed { k, _ -> node.companionCx[k] += centerX }
        }

        val limbW0Base = 13f * max(0.72f, scale)
        val limbW1Base = 5.4f * max(0.72f, scale)
        val limbW1Leaf = 1.9f

        fun emitOrganicLimb(
            parentId: String,
            childId: String,
            startX: Float,
            startY: Float,
            leadY: Float?,
            curveStartX: Float,
            curveStartY: Float,
            endX: Float,
            endY: Float,
            w0: Float,
            w1: Float,
            softRoot: Boolean,
            parentRow: Int,
            childRow: Int,
            leafLink: Boolean,
        ) {
            val gap = curveStartY - endY
            if (gap <= 1f) return
            val chord = hypot(endX - curveStartX, endY - curveStartY).coerceAtLeast(1f)
            // Control offset is measured in pixels (not chord fractions): the curve stays
            // strictly inside the empty inter-row band even for very wide horizontal spans.
            val control = (0.54f * gap).coerceAtMost(chord * 0.86f)
            val tension = (control / chord).coerceIn(0.001f, 0.86f)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(startX, startY, w0),
                    BranchWaypoint(endX, endY, w1),
                ),
                startDirX = 0f,
                startDirY = -1f,
                endDirX = 0f,
                endDirY = -1f,
                flare = 1.40f,
                softRoot = softRoot,
                tension0 = tension,
                tension1 = tension,
                parentId = parentId,
                childId = childId,
                leadY = leadY,
            )
            links += TreeLink(
                x1 = startX,
                y1 = startY,
                x2 = endX,
                y2 = endY,
                startLevel = parentRow,
                endSpread = 0f,
                endAngle = 0f,
                targetLevel = childRow,
                startAngle = 0f,
                isLeafLink = leafLink,
                parentId = parentId,
                childId = childId,
            )
        }

        forest.all.forEach { node ->
            val baseY = rowY[node.row]
            if (node.spine) {
                val plaque = plaques[node.row]
                val tilt = 0f
                cards += PersonCard(
                    person = node.person,
                    x = plaque.cx - plaque.width * 0.5f,
                    y = plaque.cy - plaque.height * 0.5f,
                    width = plaque.width,
                    height = plaque.height,
                    isSpouse = false,
                    level = node.row,
                    tiltAngle = tilt,
                    role = LeafRole.TRUNK_FOUNDER,
                    stemX = plaque.cx,
                    stemY = plaque.cy,
                    leafScale = scale,
                )
                cardIds += node.person.id
                node.companions.forEachIndexed { k, sp ->
                    val stemX = node.companionCx[k]
                    cards += PersonCard(
                        person = sp,
                        x = stemX - leafW * 0.5f,
                        y = baseY - leafH,
                        width = leafW,
                        height = leafH,
                        isSpouse = true,
                        level = node.row,
                        tiltAngle = -0.05f,
                        role = LeafRole.COMPANION_SPOUSE,
                        stemX = stemX,
                        stemY = baseY,
                        leafScale = scale,
                    )
                    cardIds += sp.id
                    // Short horizontal twig under the companion leaf row.
                    val dir = if (stemX < centerX) -1f else 1f
                    val twigStartX = centerX + dir * trunkHalfAt(baseY)
                    limbs += OakLimb(
                        waypoints = listOf(
                            BranchWaypoint(twigStartX, baseY + 2f, 5.2f * max(0.75f, scale)),
                            BranchWaypoint(stemX, baseY + 0.5f, 2.6f * max(0.75f, scale)),
                        ),
                        startDirX = dir,
                        startDirY = 0f,
                        endDirX = dir,
                        endDirY = 0f,
                        flare = 1.1f,
                        softRoot = true,
                        tension0 = 0.25f,
                        tension1 = 0.25f,
                        parentId = node.person.id,
                        childId = sp.id,
                    )
                }
            } else {
                val pCx = node.personCx
                cards += PersonCard(
                    person = node.person,
                    x = pCx - node.w * 0.5f,
                    y = baseY - node.h,
                    width = node.w,
                    height = node.h,
                    isSpouse = false,
                    level = node.row,
                    tiltAngle = 0f,
                    role = node.role,
                    stemX = pCx,
                    stemY = baseY,
                    leafScale = scale,
                )
                cardIds += node.person.id
                if (node.children.isEmpty()) leafIds += node.person.id
                node.companions.forEachIndexed { k, sp ->
                    val sw = node.spouseWs[k]
                    val sh = node.spouseHs[k]
                    val cCx = node.companionCx[k]
                    cards += PersonCard(
                        person = sp,
                        x = cCx - sw * 0.5f,
                        y = baseY - sh,
                        width = sw,
                        height = sh,
                        isSpouse = true,
                        level = node.row,
                        tiltAngle = -0.05f,
                        role = LeafRole.COMPANION_SPOUSE,
                        stemX = cCx,
                        stemY = baseY,
                        leafScale = scale,
                    )
                    cardIds += sp.id
                }
            }
        }

        // Limbs: parent -> child (organic curved S-limbs).
        forest.all.forEach { parent ->
            val parentBaseY = rowY[parent.row]
            parent.children.forEach { child ->
                val childStemX = if (child.spine) centerX else child.personCx
                val childStemY = if (child.spine) rowY[child.row] else rowY[child.row]
                if (parent.spine) {
                    if (child.spine) return@forEach // connected by the sculpted trunk itself
                    val top = parent.topSpine
                    if (top) {
                        val sx = centerX
                        val sy = trunkTopY
                        // Rise above the top-row companion leaves before fanning out, so the
                        // crown limbs only enter the empty band between the top two generations.
                        val crownLeadY = parentBaseY - leafH - 8f
                        emitOrganicLimb(
                            parentId = parent.person.id,
                            childId = child.person.id,
                            startX = sx, startY = sy, leadY = crownLeadY,
                            curveStartX = sx, curveStartY = crownLeadY,
                            endX = childStemX, endY = childStemY,
                            w0 = limbW0Base * 1.9f, w1 = if (child.children.isEmpty()) limbW1Leaf else limbW1Base * 1.15f,
                            softRoot = true,
                            parentRow = parent.row, childRow = child.row,
                            leafLink = child.children.isEmpty(),
                        )
                    } else {
                        val yStart = parentBaseY - leafH - 8f
                        val side = if (child.anchor < centerX) -1f else 1f
                        val sx = centerX + side * trunkHalfAt(yStart)
                        val sy = yStart
                        emitOrganicLimb(
                            parentId = parent.person.id,
                            childId = child.person.id,
                            startX = sx, startY = sy, leadY = null,
                            curveStartX = sx, curveStartY = sy,
                            endX = childStemX, endY = childStemY,
                            w0 = limbW0Base * 1.9f, w1 = if (child.children.isEmpty()) limbW1Leaf else limbW1Base * 1.15f,
                            softRoot = true,
                            parentRow = parent.row, childRow = child.row,
                            leafLink = child.children.isEmpty(),
                        )
                    }
                } else {
                    val (ex, ey) = caseBase.crownExit(parent.personCx, parentBaseY, 0f, parent.h)
                    val leadY = parentBaseY - parent.h - 6f
                    emitOrganicLimb(
                        parentId = parent.person.id,
                        childId = child.person.id,
                        startX = ex, startY = ey, leadY = leadY,
                        curveStartX = ex, curveStartY = leadY,
                        endX = childStemX, endY = childStemY,
                        w0 = limbW0Base, w1 = if (child.children.isEmpty()) limbW1Leaf else limbW1Base,
                        softRoot = false,
                        parentRow = parent.row, childRow = child.row,
                        leafLink = child.children.isEmpty(),
                    )
                }
            }
        }

        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }
        val baseSpec = PosterSpec.forStyle(tree.style)
        val crownMidY = if (maxRow > trunkTopIdx) (rowY[trunkTopIdx] + rowY[maxRow] - leafH) * 0.5f else trunkTopY - 120f
        val crownRy = ((rowY[trunkTopIdx] - (rowY[maxRow] - leafH)) * 0.5f + leafH).coerceAtLeast(120f)
        val spec = baseSpec.copy(
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = crownMidY,
            canopyRx = posterW * 0.44f,
            canopyRy = crownRy,
            crownY = trunkTopY,
            ringOriginY = trunkTopY,
            ringRx = posterW * 0.46f,
            ringRy = crownRy,
            trunkWaistX = centerX,
            trunkWaistY = (trunkTopY + trunkBottomY) * 0.5f,
            trunkTopY = trunkTopY,
            trunkBottomY = trunkBottomY,
            trunkTopW = topW,
            trunkBottomW = bottomW,
        )

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = tree.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeometry,
            cards = cards,
            limbs = limbs,
            links = links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxRow + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxRow,
            crownX = centerX,
            crownY = trunkTopY,
            canopyRadius = (spec.canopyRx + spec.canopyRy) * 0.5f,
            canopyRadiusX = spec.canopyRx,
            canopyRadiusY = spec.canopyRy,
            canopyCenterY = crownMidY,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
        )
    }

    // ------------------------------------------------------------------
    // Geometric renderer (INVERTED_PYRAMID + GEOMETRIC_TREE)
    // ------------------------------------------------------------------

    private data class GeoCardMeasure(val w: Float, val h: Float)

    private fun measureGeoCard(name: String, role: LeafRole, compact: Boolean): GeoCardMeasure {
        val label = shortArabicLeafName(name)
        val n = label.length
        return when (role) {
            LeafRole.TRUNK_FOUNDER -> {
                val fs = if (n <= 7) 25f else 22f
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 44f).coerceIn(92f, 152f)
                GeoCardMeasure(w, 48f)
            }
            LeafRole.COMPANION_SPOUSE -> {
                val fs = if (compact) 16f else 18f
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 32f).coerceIn(68f, 118f)
                GeoCardMeasure(w, if (compact) 34f else 38f)
            }
            LeafRole.ORIGIN_MAJOR, LeafRole.ORIGIN_BRANCH -> {
                val fs = if (compact) (if (n <= 7) 19f else 17f) else (if (n <= 7) 22f else 19.5f)
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 38f)
                    .coerceIn(if (compact) 74f else 84f, 144f)
                GeoCardMeasure(w, if (compact) 40f else 46f)
            }
            LeafRole.TERMINAL_LEAF -> {
                val fs = if (compact) (if (n <= 7) 18f else 16f) else (if (n <= 7) 20.5f else 18f)
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 34f)
                    .coerceIn(if (compact) 68f else 78f, 134f)
                GeoCardMeasure(w, if (compact) 38f else 43f)
            }
        }
    }

    private fun buildGeometric(tree: FamilyTree, trunkChain: List<Person>, forest: Forest): TreeLayout {
        val style = tree.style
        val compact = true
        val hGap = 8f
        val sibGap = 16f
        val splitGap = 18f
        val maxCardH = 48f
        val rowGap = maxCardH + 42f
        val topPad = TOP_HEADER_CLEARANCE
        val maxRow = forest.maxRow
        val rowY = FloatArray(maxRow + 1) { g -> topPad + maxCardH + (maxRow - g) * rowGap }
        val trunkCount = forest.spine.size
        val trunkTopIdx = trunkCount - 1

        val metrics = object : Metrics {
            override fun roleOf(node: TNode): LeafRole = when {
                node.spine -> LeafRole.TRUNK_FOUNDER
                node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                node.parent?.spine == true -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            override fun ownW(person: Person, role: LeafRole): Float = measureGeoCard(person.name, role, compact).w
            override fun ownH(person: Person, role: LeafRole): Float = measureGeoCard(person.name, role, compact).h
            override fun compW(person: Person): Float = measureGeoCard(person.name, LeafRole.COMPANION_SPOUSE, compact).w
            override fun compH(person: Person): Float = measureGeoCard(person.name, LeafRole.COMPANION_SPOUSE, compact).h
            override fun hGap(): Float = hGap
            override fun siblingGap(): Float = sibGap
            override fun tiltPad(node: TNode, halfSpan: Float): Float = 0f
            override fun spineExtents(node: TNode, w: Float, halfSpan: Float, compWs: FloatArray): Pair<Float, Float> {
                val left = w * 0.5f
                var right = w * 0.5f
                if (compWs.isNotEmpty()) {
                    var compTotal = 0f
                    compWs.forEachIndexed { idx, cw ->
                        if (idx > 0) compTotal += hGap
                        compTotal += cw
                    }
                    right = w * 0.5f + hGap + compTotal
                }
                return left to right
            }
            override fun spineSplitGap(): Float = splitGap
            override fun leafScale(): Float = 1f
        }
        sizeNodes(forest, metrics)
        val spineHalfByRow = forest.spine.associate { it.row to it.w * 0.5f + 8f }
        val halfW = computeCompact(forest, metrics) { row -> spineHalfByRow[row] ?: 48f }
        val sideMargin = 84f
        val posterW = 2f * halfW + 2f * sideMargin
        val centerX = posterW * 0.5f

        val cards = ArrayList<PersonCard>(tree.persons.size)
        val geoPaths = ArrayList<GeoConnector>()
        val geoJoints = ArrayList<GeoJoint>()
        val links = ArrayList<TreeLink>()
        val leafIds = HashSet<String>()
        val cardById = HashMap<String, PersonCard>()

        forest.all.forEach { node ->
            node.personCx += centerX
            node.anchor = node.personCx
            node.companionCx.forEachIndexed { k, _ -> node.companionCx[k] += centerX }
        }

        fun addCard(
            person: Person,
            cx: Float,
            bottomY: Float,
            w: Float,
            h: Float,
            isSpouse: Boolean,
            level: Int,
            role: LeafRole,
        ): PersonCard {
            val card = PersonCard(
                person = person,
                x = cx - w * 0.5f,
                y = bottomY - h,
                width = w,
                height = h,
                isSpouse = isSpouse,
                level = level,
                tiltAngle = 0f,
                role = role,
                stemX = cx,
                stemY = bottomY,
                leafScale = 1f,
            )
            cards += card
            cardById[person.id] = card
            return card
        }

        forest.all.forEach { node ->
            val baseY = rowY[node.row]
            if (node.spine) {
                node.personCx = centerX
                addCard(node.person, centerX, baseY, node.w, node.h, isSpouse = false, level = node.row, role = LeafRole.TRUNK_FOUNDER)
                node.companions.forEachIndexed { k, sp ->
                    val sw = node.spouseWs[k]
                    val sh = node.spouseHs[k]
                    val cCx = node.companionCx[k]
                    addCard(sp, cCx, baseY, sw, sh, isSpouse = true, level = node.row, role = LeafRole.COMPANION_SPOUSE)
                }
            } else {
                val pCx = node.personCx
                addCard(node.person, pCx, baseY, node.w, node.h, isSpouse = false, level = node.row, role = node.role)
                if (node.children.isEmpty()) leafIds += node.person.id
                node.companions.forEachIndexed { k, sp ->
                    val sw = node.spouseWs[k]
                    val sh = node.spouseHs[k]
                    val cCx = node.companionCx[k]
                    addCard(sp, cCx, baseY, sw, sh, isSpouse = true, level = node.row, role = LeafRole.COMPANION_SPOUSE)
                }
            }
        }

        // Spouse bars always leave from the edge of the person card facing the partner,
        // so alternating left/right companions never put a bar through a card.
        forest.all.forEach { node ->
            val p = cardById[node.person.id] ?: return@forEach
            var prevRight = p
            var prevLeft = p
            node.companions.forEach { sp ->
                val sc = cardById[sp.id] ?: return@forEach
                val goRight = sc.centerX >= p.centerX
                val prev = if (goRight) prevRight else prevLeft
                val fromX = if (goRight) prev.x + prev.width else prev.x
                val toX = if (goRight) sc.x else sc.x + sc.width
                val cy = p.centerY
                geoPaths += GeoConnector(
                    points = listOf(GeoPoint(fromX, cy), GeoPoint(toX, cy)),
                    strokeWidth = 1.4f,
                    isMainSpine = false,
                    isSpouseBar = true,
                    cornerRadius = 0f,
                )
                if (goRight) prevRight = sc else prevLeft = sc
            }
        }

        // Parent -> child connectors stay inside the empty inter-row band. A straight
        // segment is used (instead of a shared horizontal bus): with the DFS row order
        // two such segments can never cross, and no two buses can overlap either.
        forest.all.forEach { parent ->
            val pCard = cardById[parent.person.id] ?: return@forEach
            val kids = parent.children
            if (kids.isEmpty()) return@forEach
            val parentTop = pCard.y
            val hasSpineChild = kids.any { it.spine }
            geoJoints += GeoJoint(x = pCard.centerX, y = parentTop, radius = 3.6f)
            kids.forEach { child ->
                val cCard = cardById[child.person.id] ?: return@forEach
                val childBottom = cCard.y + cCard.height
                val startX = pCard.centerX
                val endX = cCard.centerX
                if (child.spine) {
                    geoPaths += GeoConnector(
                        points = listOf(GeoPoint(startX, parentTop), GeoPoint(endX, childBottom)),
                        strokeWidth = 4.2f,
                        isMainSpine = true,
                        isSpouseBar = false,
                        cornerRadius = 0f,
                    )
                } else {
                    geoPaths += GeoConnector(
                        points = listOf(GeoPoint(startX, parentTop), GeoPoint(endX, childBottom)),
                        strokeWidth = 2.2f,
                        isMainSpine = false,
                        isSpouseBar = false,
                        cornerRadius = 0f,
                    )
                }
                links += TreeLink(
                    x1 = startX,
                    y1 = parentTop,
                    x2 = endX,
                    y2 = childBottom,
                    startLevel = parent.row,
                    targetLevel = child.row,
                    isLeafLink = child.children.isEmpty(),
                    parentId = parent.person.id,
                    childId = child.person.id,
                )
            }
            if (!hasSpineChild && kids.size > 1) {
                val childBottomAvg = kids.mapNotNull { cardById[it.person.id] }.maxOfOrNull { it.y + it.height } ?: parentTop
                geoJoints += GeoJoint(x = pCard.centerX, y = (parentTop + childBottomAvg) * 0.5f, radius = 2.8f)
            }
        }

        val lowestBottom = cards.maxOfOrNull { it.y + it.height } ?: (rowY[0] + 48f)
        val posterH = lowestBottom + BOTTOM_CLEARANCE
        val topCardTop = cards.minOfOrNull { it.y } ?: topPad
        val crownBottomY = rowY[trunkTopIdx]
        val crownCenterY = (topCardTop + crownBottomY) * 0.5f
        val crownHalfH = ((crownBottomY - topCardTop) * 0.5f + 60f).coerceAtLeast(140f)
        val crownHalfW = halfW + 40f

        val backdrop = if (style == TreeStyle.GEOMETRIC_TREE) {
            GeoBackdrop(
                isTreeTemplate = true,
                pedestalX = centerX,
                pedestalY = lowestBottom + 24f,
                crownCx = centerX,
                crownCy = crownCenterY,
                crownRx = crownHalfW,
                crownRy = crownHalfH,
                trunkTopY = crownCenterY + crownHalfH * 0.35f,
                trunkBottomY = lowestBottom + 6f,
                trunkTopW = 196f,
                trunkBottomW = 262f,
            )
        } else {
            val rootCard = cardById[trunkChain.first().id]
            GeoBackdrop(
                isTreeTemplate = false,
                pedestalX = rootCard?.centerX ?: centerX,
                pedestalY = (rootCard?.let { it.y + it.height } ?: lowestBottom) + 24f,
                crownCx = centerX,
                crownCy = crownCenterY,
                crownRx = crownHalfW,
                crownRy = crownHalfH,
                trunkTopY = crownCenterY + crownHalfH * 0.35f,
                trunkBottomY = lowestBottom + 6f,
            )
        }

        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }
        val baseSpec = PosterSpec.forStyle(if (style == TreeStyle.MEADOW_SKY) TreeStyle.MEADOW_SKY else TreeStyle.HERITAGE_GOLD)
        val spec = baseSpec.copy(
            style = style,
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = crownCenterY,
            canopyRx = crownHalfW,
            canopyRy = crownHalfH,
            crownY = crownBottomY,
            ringOriginY = crownBottomY,
            ringRx = crownHalfW,
            ringRy = crownHalfH,
        )

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = null,
            cards = cards,
            limbs = emptyList(),
            links = links,
            marriages = emptyList(),
            unionDots = emptyList(),
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxRow + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxRow,
            crownX = centerX,
            crownY = crownBottomY,
            canopyRadius = (crownHalfW + crownHalfH) * 0.5f,
            canopyRadiusX = crownHalfW,
            canopyRadiusY = crownHalfH,
            canopyCenterY = crownCenterY,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
            geoPaths = geoPaths,
            geoJoints = geoJoints,
            geoBackdrop = backdrop,
        )
    }
}
