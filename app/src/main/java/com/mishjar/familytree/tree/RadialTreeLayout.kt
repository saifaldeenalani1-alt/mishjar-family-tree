package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Concentric-rings ("sunburst") layout for the radial view style.
 *
 * - The eldest ancestor sits in the centre medallion.
 * - Every generation occupies one ring.
 * - Each child owns an angular slice sized by its descendants (square-root
 *   compressed), and its own children subdivide that slice only, so two
 *   branches can never cross each other.
 */
object RadialTreeLayout {

    private const val CENTER_X = 750f
    private const val CENTER_Y = 1000f
    private const val TARGET_RING = 620f
    private const val MIN_STEP = 92f
    private const val MEDALLION_RADIUS = 92f
    private const val MARGIN = 120f
    private const val HEADER = 330f
    private const val FOOTER = 210f

    /** Identity colour per main branch so children of different parents differ in one ring. */
    private val BRANCH_COLORS = intArrayOf(
        0xFF4E7A5A.toInt(),
        0xFF9A5B66.toInt(),
        0xFF7A6A3E.toInt(),
        0xFF4F7288.toInt(),
        0xFF8A5E3A.toInt(),
        0xFF6B5E85.toInt(),
        0xFF567A76.toInt(),
        0xFF8A7248.toInt(),
    )

    private fun blendColor(from: Int, to: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return Math.round(a + (b - a) * tt)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun segmentColor(node: Node): Int {
        if (node.branch < 0) return LevelPalette.colorFor(node.level)
        val base = BRANCH_COLORS[node.branch % BRANCH_COLORS.size]
        val depth = (node.level - node.branchTop).coerceAtLeast(0)
        return blendColor(base, 0xFFFFF6E2.toInt(), min(0.42f, depth * 0.07f))
    }

    private class Node(val person: Person, val level: Int) {
        val spouses = mutableListOf<Person>()
        val children = mutableListOf<Node>()
        var weight = 1f
        var need = 0f
        var start = 0f
        var end = 0f
        var branch = -1
        var branchTop = 0
        val mid: Float get() = (start + end) * 0.5f
    }

    fun build(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val normalized = TreeOps.visibleTreeForLayout(TreeOps.migrateLegacyTrunkAncestors(tree))
        val rootPerson = TreeOps.displayRoot(normalized) ?: normalized.persons.firstOrNull()
            ?: return TreeLayout(treeId = normalized.id, rootId = null, style = normalized.style)

        val visited = mutableSetOf<String>()
        val homes = mutableListOf<Node>()

        fun measure(person: Person, level: Int): Node {
            visited.add(person.id)
            val node = Node(person, level)
            TreeOps.spousesOf(normalized, person.id).forEach { spouse ->
                if (spouse.id != person.id && visited.add(spouse.id)) node.spouses += spouse
            }
            TreeOps.childrenOf(normalized, person.id).forEach { child ->
                if (child.id !in visited) node.children += measure(child, level + 1)
            }
            node.weight = if (node.children.isEmpty()) 1f
            else node.children.sumOf { it.weight.toDouble() }.toFloat()
            return node
        }

        val root = measure(rootPerson, 0)
        // People not connected to the root still get a place on the outer rings.
        normalized.persons.forEach { person ->
            if (person.id !in visited) homes += measure(person, 1)
        }
        root.children += homes

        val allNodes = mutableListOf<Node>()
        fun collect(node: Node) {
            allNodes += node
            node.children.forEach(::collect)
        }
        collect(root)
        val maxLevel = allNodes.maxOf { it.level }

        // Deep families grow the poster instead of crushing the rings together.
        // Cap the first-generation ring radius so the 1st circle isn't absurdly far from the medallion.
        val unconstrainedStep = (TARGET_RING - MEDALLION_RADIUS) / max(1, maxLevel)
        val firstRingRadius = MEDALLION_RADIUS + 22f
        val maxFirstRing = 200f  // reasonable distance from center
        val effectiveStep = min(unconstrainedStep, maxFirstRing - firstRingRadius)
        val outerRadius = firstRingRadius + effectiveStep * max(1, maxLevel)
        val posterWidth = max(1500f, outerRadius * 2f + MARGIN * 2f)
        val posterHeight = max(2000f, outerRadius * 2f + HEADER + FOOTER)
        val centerX = posterWidth / 2f
        val centerY = HEADER + outerRadius

        fun ringFor(level: Int): Float = firstRingRadius + effectiveStep * level

        // Smallest angular width a subtree needs so its own leaf (and companions)
        // stay readable without touching a neighbour. Children are then packed with
        // at least this width before any leftover is shared by descendant count.
        fun computeNeed(node: Node): Float {
            val radius = ringFor(node.level).coerceAtLeast(1f)
            // Minimum angular span per person on the ring; compressed by radius.
            val own = max(20f, 135f * (1f + node.spouses.size * 0.8f) * 0.34f / radius)
            node.need = if (node.children.isEmpty()) own
            else max(own, node.children.sumOf { computeNeed(it).toDouble() }.toFloat())
            return node.need
        }
        computeNeed(root)

        fun assign(node: Node, start: Float, end: Float) {
            node.start = start
            node.end = end
            if (node.children.isEmpty()) return
            // First generation gets equal slices so every main branch is present around
            // the circle; deeper generations share their slice by descendant count.
            val weights = if (node.level == 0) {
                node.children.map { 1f }
            } else {
                node.children.map { it.weight.coerceAtLeast(1f).pow(0.58f) }
            }
            val total = weights.sum().coerceAtLeast(0.001f)
            val totalNeed = node.children.sumOf { it.need.toDouble() }.toFloat().coerceAtLeast(0.001f)
            val available = end - start
            // Ensure each child gets at least a minimum angular width so no branch
            // collapses to zero width even when need totals exceed the available space.
            val minPerChild = max(12f, available / max(1, node.children.size).coerceAtLeast(1f))
            val leftover = available - totalNeed
            var cursor = start
            node.children.forEachIndexed { index, child ->
                val effectiveNeed = child.need.coerceAtLeast(minPerChild)
                val span = if (leftover + effectiveNeed >= available) {
                    // space is tight: distribute proportionally but respect min width
                    available * (effectiveNeed / (node.children.sumOf { it.need.coerceAtLeast(minPerChild) }.toDouble().coerceAtLeast(0.001f)))
                } else if (leftover >= 0f) {
                    // room to spare: give each their need plus an equal share of leftovers
                    effectiveNeed + leftover * (weights[index] / total)
                } else {
                    // deficit: share the shortage proportionally
                    available * (effectiveNeed / node.children.sumOf { it.need.coerceAtLeast(minPerChild) }.toDouble().coerceAtLeast(0.001f))
                }
                assign(child, cursor, cursor + span)
                cursor += span
            }
        }
        assign(root, -PI.toFloat() / 2f, 1.5f * PI.toFloat())

        val counts = IntArray(maxLevel + 1)
        allNodes.forEach { counts[it.level] += 1 + it.spouses.size }
        fun scaleFor(level: Int): Float {
            if (level == 0) return 1f
            val radius = ringFor(level)
            val arc = (2 * PI * radius / max(1, counts[level])).toFloat()
            return minOf(1f, arc / 135f, effectiveStep * 0.74f / 98f).coerceAtLeast(0.34f)
        }

        val cards = mutableListOf<PersonCard>()
        val links = mutableListOf<TreeLink>()
        val segments = mutableListOf<RadialSegment>()
        val levels = mutableMapOf<String, Int>()
        val leafIds = mutableSetOf<String>()

        fun assignBranches(node: Node, branch: Int, top: Int) {
            node.branch = branch
            node.branchTop = top
            val branching = branch < 0 && node.children.size > 1
            node.children.forEachIndexed { index, child ->
                when {
                    branch >= 0 -> assignBranches(child, branch, top)
                    branching -> assignBranches(child, index, child.level)
                    else -> assignBranches(child, -1, top)
                }
            }
        }
        assignBranches(root, -1, 0)

        fun point(angle: Float, radius: Float): Pair<Float, Float> =
            centerX + cos(angle) * radius to centerY + sin(angle) * radius

        cards += PersonCard(
            person = root.person,
            x = centerX - 95f,
            y = centerY - 66f,
            width = 190f,
            height = 132f,
            isSpouse = false,
            level = 0,
            role = LeafRole.TRUNK_FOUNDER,
            stemX = centerX,
            stemY = centerY,
        )
        levels[root.person.id] = 0
        root.spouses.forEachIndexed { index, spouse ->
            // Companions of the eldest sit in the free annulus just outside the medallion.
            val spread = 0.55f
            val spouseAngle = PI.toFloat() / 2f + (index - (root.spouses.size - 1) / 2f) * spread
            val (px, py) = point(spouseAngle, 118f)
            cards += PersonCard(
                person = spouse,
                x = px - 23f,
                y = py - 28f,
                width = 46f,
                height = 28f,
                isSpouse = true,
                level = 0,
                role = LeafRole.COMPANION_SPOUSE,
                stemX = px,
                stemY = py,
            )
            levels[spouse.id] = 0
        }

        fun place(node: Node) {
            val level = node.level
            val radius = ringFor(level)
            // The leaf must fit inside its own angular slice (plus room for companions),
            // otherwise narrow slices would overlap their neighbours on the ring.
            val scale = scaleFor(level)
            // The person and their companions share the slice side by side so the
            // tappable cards never overlap each other.
            val members = 1 + node.spouses.size
            val slot = (node.end - node.start) / members
            // A rotated leaf's axis-aligned footprint can reach ~0.63 h on each side,
            // so the height must stay well below both the slice arc and the ring gap.
            val memberH = minOf(
                TreeLayoutEngine.LEAF_HEIGHT * scale,
                effectiveStep * 0.7f,
                slot * radius / 2.5f,
            ).coerceAtLeast(6f)
            fun placeMember(person: Person, index: Int, isSpouse: Boolean, role: LeafRole): Pair<Float, Float> {
                val memberAngle = node.start + slot * (index + 0.5f)
                val (px, py) = point(memberAngle, radius)
                val memberW = min(TreeLayoutEngine.LEAF_WIDTH * scale, slot * radius * 0.88f).coerceAtLeast(6f)
                cards += PersonCard(
                    person = person,
                    x = px - memberW * 0.5f,
                    y = py - memberH,
                    width = memberW,
                    height = memberH,
                    isSpouse = isSpouse,
                    level = max(1, level),
                    tiltAngle = Math.toRadians((Math.toDegrees(memberAngle.toDouble()) + 90.0)).toFloat(),
                    role = role,
                    stemX = px,
                    stemY = py,
                    leafScale = scale,
                )
                levels[person.id] = max(1, level)
                return px to py
            }
            val angle = node.start + slot * 0.5f
            if (level > 0) {
                placeMember(
                    node.person,
                    0,
                    false,
                    if (node.children.isEmpty()) LeafRole.TERMINAL_LEAF
                    else if (level == 1) LeafRole.ORIGIN_MAJOR else LeafRole.ORIGIN_BRANCH,
                )
                if (node.children.isEmpty()) leafIds += node.person.id
                segments += RadialSegment(node.person.id, level, node.start, node.end, color = segmentColor(node))
            }
            node.spouses.forEachIndexed { index, spouse ->
                placeMember(spouse, index + 1, true, LeafRole.COMPANION_SPOUSE)
                val spouseAngle = node.start + slot * (index + 1.5f)
                val accent = (8f / radius.coerceAtLeast(1f)).coerceAtMost(effectiveStep * 0.5f / radius)
                segments += RadialSegment(spouse.id, max(1, level), spouseAngle - accent, spouseAngle + accent, isSpouse = true, color = segmentColor(node))
            }

            node.children.forEach { child ->
                val childRadius = ringFor(child.level)
                val parentRadius = if (level == 0) MEDALLION_RADIUS else radius
                val (x1, y1) = point(angle, parentRadius)
                val (x2, y2) = point(child.mid, childRadius)
                links += TreeLink(
                    x1 = x1,
                    y1 = y1,
                    x2 = x2,
                    y2 = y2,
                    startLevel = level,
                    targetLevel = child.level,
                    startAngle = angle,
                    endAngle = child.mid,
                    isLeafLink = child.children.isEmpty(),
                    parentId = node.person.id,
                    childId = child.person.id,
                )
                place(child)
            }
        }
        place(root)

        val rings = (1..maxLevel).map(::ringFor)
        // A person can be reached twice (as a descendant and as a spouse); keep one card.
        val uniqueCards = cards.distinctBy { it.person.id }
        val spec = PosterSpec.forStyle(normalized.style).copy(width = posterWidth, height = posterHeight)
        return TreeLayout(
            treeId = normalized.id,
            rootId = root.person.id,
            style = normalized.style,
            trunkPersonIds = trunkChain.map { it.id },
            cards = uniqueCards,
            links = links,
            bounds = Bounds(0f, 0f, posterWidth, posterHeight),
            generationCount = maxLevel + 1,
            levels = levels,
            leafIds = leafIds,
            maxLevel = maxLevel,
            crownX = centerX,
            crownY = centerY,
            canopyRadius = outerRadius,
            posterBounds = Bounds(0f, 0f, posterWidth, posterHeight),
            spec = spec,
            radialRings = rings,
            radialBandWidth = effectiveStep * 0.6f,
            radialSegments = segments,
        )
    }
}
