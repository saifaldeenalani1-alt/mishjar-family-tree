package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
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
    }

    private class Forest(
        val spine: List<TNode>,
        val top: TNode,
        val all: List<TNode>,
        val maxRow: Int,
    )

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
            var cursorL = -maxOf(spineHalfAtRow(row), spineExtLeft[row]) - gap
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
                    cursorL = leftEdge - gap
                }

            var cursorR = maxOf(spineHalfAtRow(row), spineExtRight[row]) + gap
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
                    cursorR = leftEdge + node.groupW + gap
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
            buildOrganic(tree, trunkChain, forest)
        }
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
