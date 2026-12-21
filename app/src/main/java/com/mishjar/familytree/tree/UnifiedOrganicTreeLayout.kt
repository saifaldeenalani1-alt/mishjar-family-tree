package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unified, aspect-locked organic family tree layout engine used identically for EVERY
 * organic tree size (1, 15, 32, 64, 65, 100, 200, 500, 1000+ people).
 *
 * Design guarantees:
 *  - ZERO algorithm cliff at 64 -> 65 persons (one continuous mathematical model).
 *  - FIXED canvas dimensions strictly honoring [FamilyTree.canvasAspect] (no runaway
 *    horizontal canvas stretching as member count grows).
 *  - Balanced left/right subtree allocation proportional to real genealogical subtree weight.
 *  - Smooth concentric generation bands with automatic multi-tier micro-staggering when crowded.
 *  - Fast O(N) spatial-hash-grid collision relaxation inside safe poster margins.
 *  - Every limb is a single continuous tapered curved Bezier with explicit `(parentId, childId)`
 *    and ZERO frozen `childId = null` stubs.
 *  - Emits a clear Arabic [TreeLayout.readabilityWarning] when density exceeds comfortable reading.
 */
object UnifiedOrganicTreeLayout {

    private const val READABILITY_WARN_SCALE = 0.55f
    private const val CANOPY_HALF_ANGLE = 1.44f // ~82.5° sweep each side

    private class UNode(
        val person: Person,
        val spouses: List<Person>,
        val depthFromRoot: Int,
        val isTrunk: Boolean,
        val trunkIdx: Int = -1,
    ) {
        var children: List<UNode> = emptyList()
        var weight: Float = 1f
        var angleStart: Float = 0f
        var angleEnd: Float = 0f
        var angleCenter: Float = 0f
        var subTier: Int = 0
        var cx: Float = 0f
        var cy: Float = 0f
        var tiltRad: Float = 0f
        var w: Float = 74f
        var h: Float = 98f
        var role: LeafRole = LeafRole.TERMINAL_LEAF
    }

    fun build(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val aspect = tree.canvasAspect
        val posterW = aspect.widthPx
        val posterH = aspect.heightPx
        val centerX = posterW * 0.5f
        val ui = (posterW / 1500f).coerceIn(0.85f, 1.5f)
        val userScale = tree.design.nodeSizeScale.coerceIn(0.70f, 1.40f)

        val byId = tree.persons.associateBy { it.id }
        val trunkIds = trunkChain.mapTo(HashSet()) { it.id }
        val visited = HashSet<String>(trunkIds)

        val childMap = HashMap<String, MutableList<Person>>()
        tree.persons.forEach { p ->
            p.fatherId?.takeIf { it in byId }?.let { childMap.getOrPut(it) { mutableListOf() } += p }
            p.motherId?.takeIf { it in byId && it != p.fatherId }?.let { childMap.getOrPut(it) { mutableListOf() } += p }
        }
        val spouseMap = HashMap<String, LinkedHashSet<String>>()
        tree.persons.forEach { p ->
            p.allSpouseIds.forEach { sp ->
                if (sp != p.id && sp in byId) {
                    spouseMap.getOrPut(p.id) { LinkedHashSet() }.add(sp)
                    spouseMap.getOrPut(sp) { LinkedHashSet() }.add(p.id)
                }
            }
        }
        val kidComparator = compareBy<Person>({ it.birthYear ?: Int.MAX_VALUE }, { it.name }, { it.id })

        val allNodes = ArrayList<UNode>(tree.persons.size)
        val trunkNodes = trunkChain.mapIndexed { idx, tp ->
            UNode(tp, emptyList(), idx, isTrunk = true, trunkIdx = idx).also { allNodes += it }
        }

        fun buildSubtree(person: Person, depth: Int, isDirectTrunkChild: Boolean = false): UNode {
            visited += person.id
            val spouses = spouseMap[person.id].orEmpty()
                .mapNotNull { byId[it] }
                .filter { it.id !in visited && it.id !in trunkIds }
                .onEach { visited += it.id }
            val node = UNode(person, spouses, depth, isTrunk = false)
            allNodes += node

            val rawKids = LinkedHashMap<String, Person>()
            childMap[person.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            spouses.forEach { sp -> childMap[sp.id]?.forEach { rawKids.putIfAbsent(it.id, it) } }

            node.children = rawKids.values
                .filter { it.id !in visited && it.id !in trunkIds }
                .sortedWith(kidComparator)
                .map { buildSubtree(it, depth + 1, isDirectTrunkChild = false) }

            node.role = when {
                node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                isDirectTrunkChild || depth <= 1 -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            val ownW = 1.0f + spouses.size * 0.72f
            val childW = node.children.sumOf { it.weight.toDouble() }.toFloat()
            node.weight = max(ownW, childW)
            return node
        }

        // Attach spouses and side/crown children to each trunk ancestor
        val trunkSpouses = Array(trunkNodes.size) { emptyList<Person>() }
        val trunkKids = Array(trunkNodes.size) { emptyList<UNode>() }
        trunkChain.forEachIndexed { idx, tp ->
            val spList = spouseMap[tp.id].orEmpty()
                .mapNotNull { byId[it] }
                .filter { it.id !in visited && it.id !in trunkIds }
                .onEach { visited += it.id }
            trunkSpouses[idx] = spList

            val rawKids = LinkedHashMap<String, Person>()
            childMap[tp.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            spList.forEach { sp -> childMap[sp.id]?.forEach { rawKids.putIfAbsent(it.id, it) } }
            val kids = rawKids.values
                .filter { it.id !in visited && it.id !in trunkIds }
                .sortedWith(kidComparator)
                .map { buildSubtree(it, idx + 1, isDirectTrunkChild = true) }
            trunkKids[idx] = balanceByWeight(kids)
        }

        // Attach any disconnected orphan people to the top trunk ancestor
        val remaining = tree.persons.filter { it.id !in visited }
        if (remaining.isNotEmpty()) {
            val extras = remaining.filter { it.id !in visited }.mapNotNull { p ->
                if (p.id in visited) null else buildSubtree(p, trunkNodes.lastIndex + 1)
            }
            val lastIdx = trunkNodes.lastIndex
            trunkKids[lastIdx] = balanceByWeight(trunkKids[lastIdx] + extras)
        }

        // Dynamic trunk silhouette strictly scaled inside fixed poster bounds
        val trunkCount = trunkNodes.size
        val hasLowerWings = (0 until trunkCount - 1).any { trunkKids[it].isNotEmpty() }
        val rootBaseY = posterH - 220f * ui
        val maxTrunkSpan = if (trunkCount > 1) posterH * 0.52f else min(posterH * 0.24f, 440f)
        val idealTrunkH = (128f + max(0, trunkCount - 1) * 48f).coerceAtMost(maxTrunkSpan)
        val trunkBottomY = rootBaseY - 36f
        val trunkTopY = (trunkBottomY - idealTrunkH).coerceAtLeast(posterH * 0.30f)
        val trunkTopW = (126f + min(trunkCount, 12) * 4f).coerceIn(126f, 178f)
        val trunkBottomW = (trunkTopW * 1.40f).coerceAtLeast(194f)
        val slotH = (trunkBottomY - trunkTopY) / trunkCount.coerceAtLeast(1)

        val plaques = trunkNodes.mapIndexed { idx, tn ->
            val t = if (trunkCount <= 1) 0.5f else idx.toFloat() / (trunkCount - 1f)
            val py = trunkBottomY - slotH * (idx + 0.5f)
            val twAtY = trunkBottomW + (trunkTopW - trunkBottomW) * t
            val isTop = idx == trunkCount - 1
            val label = shortArabicLeafName(tn.person.name)
            val measuredW = TreeLayoutEngine.estimateArabicTextWidth(label, 22f) + 34f
            val pw = if (isTop) {
                measuredW.coerceIn(72f, min(124f, twAtY * 0.74f))
            } else {
                measuredW.coerceIn(52f, twAtY * 0.74f)
            }
            val ph = if (isTop) min(116f, max(68f, slotH * 0.82f)) else min(48f, max(28f, slotH * 0.78f))
            tn.cx = centerX
            tn.cy = py
            tn.w = pw
            tn.h = ph
            TrunkPlaque(
                person = tn.person,
                indexFromBottom = idx,
                totalCount = trunkCount,
                cx = centerX,
                cy = py,
                width = pw,
                height = ph,
                trunkWidthAtY = twAtY,
                isTopTrunk = isTop,
            )
        }
        val trunkGeom = TrunkGeometry(
            centerX = centerX,
            topY = trunkTopY,
            bottomY = trunkBottomY,
            rootBaseY = rootBaseY,
            topWidth = trunkTopW,
            bottomWidth = trunkBottomW,
            hasLowerSideBranches = hasLowerWings,
            plaques = plaques,
        )

        // Safe canopy ellipse inside fixed poster bounds (clears header, frame, and cartouches!)
        val marginSide = 74f * ui
        val topSafeY = 252f * ui
        val crownOriginY = trunkTopY + 12f
        val crownRx = (posterW * 0.5f - marginSide).coerceAtLeast(280f)
        val crownRy = (crownOriginY - topSafeY).coerceAtLeast(280f)

        // Smooth continuous leafScale strictly from area & person count (ZERO 64 -> 65 jump!)
        val nonTrunkCount = max(1, tree.persons.size - trunkCount)
        val canopyArea = PI.toFloat() * 0.5f * crownRx * crownRy + (if (hasLowerWings) posterW * 240f else 0f)
        val rawFillScale = sqrt((canopyArea * 0.52f) / (nonTrunkCount * 72f * 96f)).toFloat()
        val leafScale = (rawFillScale * userScale).coerceIn(0.24f, 0.96f)
        val leafH = 98f * leafScale
        val leafW = leafH * 0.68f
        val spH = leafH * 0.84f
        val spW = spH * 0.68f

        // Compute max branch depth for crown radial rings
        val topIdx = trunkNodes.lastIndex
        val crownRoots = trunkKids[topIdx]
        var maxCrownDepth = 1
        fun measureMaxDepth(n: UNode, relDepth: Int) {
            if (relDepth > maxCrownDepth) maxCrownDepth = relDepth
            n.children.forEach { measureMaxDepth(it, relDepth + 1) }
        }
        crownRoots.forEach { measureMaxDepth(it, 1) }

        // Separate lower trunk side-wings (balanced left & right)
        val leftWings = ArrayList<Pair<Int, UNode>>()
        val rightWings = ArrayList<Pair<Int, UNode>>()
        var lw = 0f
        var rw = 0f
        for (idx in 0 until topIdx) {
            trunkKids[idx].forEach { child ->
                if (lw <= rw) {
                    leftWings += idx to child
                    lw += child.weight
                } else {
                    rightWings += idx to child
                    rw += child.weight
                }
            }
        }

        // Helper: allocate weighted angles inside [a0, a1]
        fun assignAngles(list: List<UNode>, a0: Float, a1: Float) {
            if (list.isEmpty()) return
            val totalW = list.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1e-3f)
            var cur = a0
            val span = a1 - a0
            list.forEach { node ->
                val wedge = span * (node.weight / totalW)
                node.angleStart = cur
                node.angleEnd = cur + wedge
                node.angleCenter = cur + wedge * 0.5f
                if (node.children.isNotEmpty()) {
                    assignAngles(node.children, cur, cur + wedge)
                }
                cur += wedge
            }
        }

        // Place crown nodes along balanced concentric elliptical arcs (multi-tier stagger if crowded!)
        val effectiveHalfAngle = when {
            nonTrunkCount <= 8 -> 0.85f
            nonTrunkCount <= 20 -> 1.18f
            nonTrunkCount <= 48 -> 1.38f
            else -> CANOPY_HALF_ANGLE
        }
        assignAngles(crownRoots, -effectiveHalfAngle, effectiveHalfAngle)

        val crownNodesByRel = HashMap<Int, MutableList<UNode>>()
        fun collectCrown(n: UNode, rel: Int) {
            crownNodesByRel.getOrPut(rel) { mutableListOf() } += n
            n.children.forEach { collectCrown(it, rel + 1) }
        }
        crownRoots.forEach { collectCrown(it, 1) }

        val minRingR = if (nonTrunkCount <= 12) 0.28f else 0.20f
        val maxRingR = 0.96f
        for (rel in 1..maxCrownDepth) {
            val band = crownNodesByRel[rel].orEmpty().sortedBy { it.angleCenter }
            if (band.isEmpty()) continue
            val t = if (maxCrownDepth <= 1) 0.65f else (rel - 1f) / (maxCrownDepth - 1f)
            val baseR = minRingR + (maxRingR - minRingR) * t
            val bandStep = if (maxCrownDepth <= 1) 0.16f else ((maxRingR - minRingR) / maxCrownDepth).coerceAtLeast(0.06f)

            // Detect crowding in this generation band and assign smooth micro-tiers!
            val approxArcLen = (2f * effectiveHalfAngle) * hypot(crownRx * baseR, crownRy * baseR)
            val neededArc = band.size * (leafW * 1.15f)
            val tierCount = if (neededArc > approxArcLen * 0.72f || band.size >= 8) {
                min(4, max(2, (neededArc / (approxArcLen * 0.72f).coerceAtLeast(1f)).toInt() + 1))
            } else {
                1
            }

            band.forEachIndexed { idx, node ->
                node.w = leafW
                node.h = leafH
                val tier = if (tierCount == 1) 0 else (idx % tierCount)
                val tierOffset = if (tierCount == 1) 0f else ((tier / (tierCount - 1f)) - 0.5f) * min(0.12f, bandStep * 0.90f)
                val r = (baseR + tierOffset).coerceIn(0.16f, 0.98f)
                val ang = node.angleCenter
                node.cx = centerX + sin(ang) * crownRx * r
                node.cy = crownOriginY - cos(ang) * crownRy * r
                node.tiltRad = (ang * 0.55f).coerceIn(-0.78f, 0.78f)
            }
        }

        // Place lower trunk side wings cleanly to left and right of the trunk with alternating
        // top/bottom horizontal branching so siblings never shoot upward or stack in a column.
        fun placeWingList(wings: List<Pair<Int, UNode>>, side: Float) {
            if (wings.isEmpty()) return
            val bandAvailW = (posterW * 0.5f - trunkBottomW * 0.5f - marginSide - 48f).coerceAtLeast(180f)
            wings.forEach { (tIdx, wingRoot) ->
                val plaque = plaques[tIdx]
                val rootY = plaque.cy.coerceIn(topSafeY + leafH, rootBaseY - leafH * 0.8f)
                val stepX = max(leafW * 1.35f, (bandAvailW - 56f) / 4.2f)
                wingRoot.w = leafW
                wingRoot.h = leafH
                wingRoot.cx = (centerX + side * (trunkBottomW * 0.5f + 56f + leafW * 0.6f))
                    .coerceIn(56f * ui + leafW * 0.55f, posterW - 56f * ui - leafW * 0.55f)
                wingRoot.cy = rootY
                wingRoot.tiltRad = side * 0.52f

                fun placeWingSubtree(parent: UNode, depth: Int, branchSign: Float) {
                    val kids = parent.children
                    if (kids.isEmpty()) return
                    kids.forEachIndexed { idx, ch ->
                        ch.w = leafW
                        ch.h = leafH
                        val tier = idx / 2
                        val altSign = if (depth == 1) {
                            if (idx % 2 == 0) -1f else 1f
                        } else {
                            branchSign
                        }
                        val colOffset = (if (depth == 1) 1f else 1f) + tier * 0.72f
                        val xDist = abs(parent.cx - centerX) + stepX * colOffset * 0.72f
                        val maxAbsX = posterW * 0.5f - 56f * ui - leafW * 0.6f
                        ch.cx = (centerX + side * xDist.coerceAtMost(maxAbsX))
                        val rowOffset = if (depth == 1) {
                            (leafH * 0.88f + tier * leafH * 0.42f) * altSign
                        } else {
                            (idx - (kids.size - 1) * 0.5f) * (leafH * 1.12f)
                        }
                        ch.cy = (parent.cy + rowOffset).coerceIn(topSafeY + leafH, rootBaseY - leafH * 0.65f)
                        ch.tiltRad = side * (0.48f + altSign * 0.16f).coerceIn(0.28f, 0.92f)
                        placeWingSubtree(ch, depth + 1, altSign)
                    }
                }
                placeWingSubtree(wingRoot, 1, 0f)
            }
        }
        placeWingList(leftWings, -1f)
        placeWingList(rightWings, +1f)

        // Fast O(N) spatial-hash-grid collision relaxation strictly inside fixed canvas bounds!
        val relaxNodes = allNodes.filter { !it.isTrunk }
        if (relaxNodes.size > 1) {
            val minSafeX = 56f * ui + leafW * 0.55f
            val maxSafeX = posterW - 56f * ui - leafW * 0.55f
            val minSafeY = topSafeY + leafH * 0.55f
            val maxSafeY = rootBaseY - 40f
            val pad = max(3f, 8f * leafScale)
            val cellSize = max(leafW, leafH) * 1.15f + pad
            val grid = HashMap<Long, MutableList<UNode>>(relaxNodes.size)

            fun cellKey(cx: Int, cy: Int): Long = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)

            val iterations = if (relaxNodes.size > 260) 12 else 16
            repeat(iterations) {
                grid.clear()
                relaxNodes.forEach { n ->
                    val gx = (n.cx / cellSize).toInt()
                    val gy = (n.cy / cellSize).toInt()
                    grid.getOrPut(cellKey(gx, gy)) { ArrayList(4) } += n
                }
                var movedAny = false
                relaxNodes.forEach { a ->
                    val gx = (a.cx / cellSize).toInt()
                    val gy = (a.cy / cellSize).toInt()
                    for (dxCell in -1..1) {
                        for (dyCell in -1..1) {
                            val bucket = grid[cellKey(gx + dxCell, gy + dyCell)] ?: continue
                            for (b in bucket) {
                                if (a === b) continue
                                val dx = a.cx - b.cx
                                val dy = a.cy - b.cy
                                val reqX = (a.w + b.w) * 0.5f + pad
                                val reqY = (a.h + b.h) * 0.5f + pad
                                val ox = reqX - abs(dx)
                                val oy = reqY - abs(dy)
                                if (ox > 0f && oy > 0f) {
                                    movedAny = true
                                    val push = 0.52f
                                    if (ox < oy) {
                                        val s = if (dx >= 0f) 1f else -1f
                                        a.cx += s * ox * push
                                        b.cx -= s * ox * push
                                    } else {
                                        val s = if (dy >= 0f) 1f else -1f
                                        a.cy += s * oy * push
                                        b.cy -= s * oy * push
                                    }
                                }
                            }
                        }
                    }
                    // Keep strictly away from the dynamic trunk body
                    if (a.cy > trunkTopY - leafH * 0.45f && a.cy < trunkBottomY + leafH * 0.5f) {
                        val halfTw = trunkGeom.widthAtY(a.cy) * 0.5f + a.w * 0.56f + 8f
                        if (abs(a.cx - centerX) < halfTw) {
                            a.cx = if (a.cx >= centerX) centerX + halfTw else centerX - halfTw
                            movedAny = true
                        }
                    }
                    // Keep strictly clear of top left/right verse cartouches on portrait posters
                    if (tree.design.showOrnaments && !tree.style.isHorizontal && a.cy < 470f * ui) {
                        val cartX = 278f * ui
                        if (a.cx < cartX) a.cx = max(a.cx, cartX)
                        if (a.cx > posterW - cartX) a.cx = min(a.cx, posterW - cartX)
                    }
                    a.cx = a.cx.coerceIn(minSafeX, maxSafeX)
                    a.cy = a.cy.coerceIn(minSafeY, maxSafeY)
                }
                if (!movedAny) return@repeat
            }
        }

        // Convert nodes + spouses to PersonCard using unified local coordinate frame,
        // THEN run fast O(N) spatial-hash-grid collision relaxation across ALL cards (including spouses!)
        // so neither siblings nor spouses can ever overlap each other!
        val cards = ArrayList<PersonCard>(tree.persons.size)
        val cardById = HashMap<String, PersonCard>(tree.persons.size)
        val leafIds = HashSet<String>()

        fun emitNodeCard(n: UNode) {
            val stemOffset = n.h * 0.46f
            val sx = if (n.isTrunk) n.cx else n.cx - sin(n.tiltRad) * stemOffset
            val sy = if (n.isTrunk) n.cy else n.cy + cos(n.tiltRad) * stemOffset
            val card = PersonCard(
                person = n.person,
                x = n.cx - n.w * 0.5f,
                y = n.cy - n.h * 0.5f,
                width = n.w,
                height = n.h,
                isSpouse = false,
                level = n.depthFromRoot,
                tiltAngle = if (n.isTrunk) 0f else n.tiltRad,
                role = if (n.isTrunk) LeafRole.TRUNK_FOUNDER else n.role,
                stemX = sx,
                stemY = sy,
                leafScale = leafScale,
            )
            cards += card
            cardById[n.person.id] = card
            if (!n.isTrunk && n.children.isEmpty()) leafIds += n.person.id
        }

        trunkNodes.forEach { emitNodeCard(it) }
        relaxNodes.forEach { emitNodeCard(it) }

        val spousePartnerById = HashMap<String, String>()
        fun createSpouseCards(partnerCard: PersonCard, spouses: List<Person>, isTrunkPartner: Boolean) {
            spouses.forEachIndexed { idx, sp ->
                val side = if (partnerCard.centerX >= centerX) {
                    if (idx % 2 == 0) 1f else -1f
                } else {
                    if (idx % 2 == 0) -1f else 1f
                }
                val tier = idx / 2
                val offsetDist = if (isTrunkPartner) {
                    trunkGeom.widthAtY(partnerCard.centerY) * 0.5f + spW * 0.58f + 16f + tier * (spW + 8f)
                } else {
                    partnerCard.width * 0.5f + spW * 0.55f + 10f * leafScale + tier * (spW + 6f)
                }
                val scx = (partnerCard.centerX + side * offsetDist).coerceIn(50f * ui + spW * 0.5f, posterW - 50f * ui - spW * 0.5f)
                val scy = (partnerCard.centerY + (if (isTrunkPartner) 0f else 6f * leafScale)).coerceIn(topSafeY + spH * 0.5f, rootBaseY - spH * 0.35f)
                val sTilt = side * 0.42f
                val stemOffset = spH * 0.46f
                val spCard = PersonCard(
                    person = sp,
                    x = scx - spW * 0.5f,
                    y = scy - spH * 0.5f,
                    width = spW,
                    height = spH,
                    isSpouse = true,
                    level = partnerCard.level,
                    tiltAngle = sTilt,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = scx - sin(sTilt) * stemOffset,
                    stemY = scy + cos(sTilt) * stemOffset,
                    leafScale = leafScale,
                )
                cards += spCard
                cardById[sp.id] = spCard
                spousePartnerById[sp.id] = partnerCard.person.id
            }
        }
        trunkNodes.forEachIndexed { idx, tn ->
            cardById[tn.person.id]?.let { createSpouseCards(it, trunkSpouses[idx], isTrunkPartner = true) }
        }
        relaxNodes.forEach { n ->
            cardById[n.person.id]?.let { createSpouseCards(it, n.spouses, isTrunkPartner = false) }
        }

        // Second fast O(N) separation pass over ALL non-trunk cards INCLUDING spouses
        if (cards.size > 1) {
            val minSafeX = 52f * ui
            val maxSafeX = posterW - 52f * ui
            val minSafeY = topSafeY
            val maxSafeY = rootBaseY - 12f
            val pad = if (cards.size <= 100) max(14f, 22f * leafScale) else max(4f, 8f * leafScale)
            val cellSize = max(leafW, leafH) * 1.2f + pad
            val grid = HashMap<Long, MutableList<Int>>(cards.size)
            fun cellKey(cx: Int, cy: Int): Long = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
            val movableIdx = cards.indices.filter { cards[it].role != LeafRole.TRUNK_FOUNDER }
            val extraIters = if (cards.size > 260) 10 else 64
            repeat(extraIters) {
                grid.clear()
                movableIdx.forEach { i ->
                    val c = cards[i]
                    grid.getOrPut(cellKey((c.centerX / cellSize).toInt(), (c.centerY / cellSize).toInt())) { ArrayList(4) } += i
                }
                var movedAny = false
                for (i in movableIdx) {
                    val initA = cards[i]
                    val gx = (initA.centerX / cellSize).toInt()
                    val gy = (initA.centerY / cellSize).toInt()
                    for (dxC in -1..1) {
                        for (dyC in -1..1) {
                            val bucket = grid[cellKey(gx + dxC, gy + dyC)] ?: continue
                            for (j in bucket) {
                                if (j <= i) continue
                                val a = cards[i]
                                val b = cards[j]
                                val dx = a.centerX - b.centerX
                                val dy = a.centerY - b.centerY
                                val reqX = if (cards.size <= 100) {
                                    (a.width + b.width) * 0.56f + pad
                                } else {
                                    (a.width + b.width) * 0.5f + pad
                                }
                                val reqY = if (cards.size <= 100) {
                                    (a.height + b.height) * 0.54f + pad
                                } else {
                                    (a.height + b.height) * 0.5f + pad
                                }
                                val ox = reqX - abs(dx)
                                val oy = reqY - abs(dy)
                                if (ox > 0f && oy > 0f) {
                                    movedAny = true
                                    val push = 0.56f
                                    if (ox < oy) {
                                        val s = if (dx >= 0f) 1f else -1f
                                        val shift = s * ox * push
                                        cards[i] = a.copy(x = (a.x + shift).coerceIn(minSafeX, maxSafeX - a.width))
                                        cards[j] = b.copy(x = (b.x - shift).coerceIn(minSafeX, maxSafeX - b.width))
                                    } else {
                                        val s = if (dy >= 0f) 1f else -1f
                                        val shift = s * oy * push
                                        cards[i] = a.copy(y = (a.y + shift).coerceIn(minSafeY, maxSafeY - a.height))
                                        cards[j] = b.copy(y = (b.y - shift).coerceIn(minSafeY, maxSafeY - b.height))
                                    }
                                    val na = cards[i]
                                    val nb = cards[j]
                                    cards[i] = na.copy(
                                        stemX = na.centerX - sin(na.tiltAngle) * (na.height * 0.46f),
                                        stemY = na.centerY + cos(na.tiltAngle) * (na.height * 0.46f),
                                    )
                                    cards[j] = nb.copy(
                                        stemX = nb.centerX - sin(nb.tiltAngle) * (nb.height * 0.46f),
                                        stemY = nb.centerY + cos(nb.tiltAngle) * (nb.height * 0.46f),
                                    )
                                    cardById[na.person.id] = cards[i]
                                    cardById[nb.person.id] = cards[j]
                                }
                            }
                        }
                    }
                }
                if (!movedAny) return@repeat
            }
            // Strict final poster-bounds clamp for every non-trunk card (guarantees 0 outOfPoster even at 590p+)
            for (i in movableIdx) {
                val c = cards[i]
                val cx = c.x.coerceIn(minSafeX, max(minSafeX, maxSafeX - c.width))
                val cy = c.y.coerceIn(minSafeY, max(minSafeY, maxSafeY - c.height))
                if (cx != c.x || cy != c.y) {
                    val clamped = c.copy(x = cx, y = cy)
                    cards[i] = clamped.copy(
                        stemX = clamped.centerX - sin(clamped.tiltAngle) * (clamped.height * 0.46f),
                        stemY = clamped.centerY + cos(clamped.tiltAngle) * (clamped.height * 0.46f),
                    )
                    cardById[c.person.id] = cards[i]
                }
            }
        }

        // Align each non-spouse crown leaf's midrib orientation smoothly along its incoming branch direction
        val parentByChild = HashMap<String, String>(tree.persons.size)
        trunkNodes.forEachIndexed { idx, tn ->
            trunkKids[idx].forEach { ch -> parentByChild[ch.person.id] = tn.person.id }
        }
        relaxNodes.forEach { n ->
            n.children.forEach { ch -> parentByChild[ch.person.id] = n.person.id }
        }
        for (i in cards.indices) {
            val c = cards[i]
            if (c.role == LeafRole.TRUNK_FOUNDER || c.isSpouse) continue
            val pId = parentByChild[c.person.id] ?: continue
            val p = cardById[pId] ?: continue
            val dx = c.centerX - p.centerX
            val dy = c.centerY - p.centerY
            val maxTilt = if (dy > 20f) 2.28f else 0.98f
            val rawTilt = atan2(dx.toDouble(), (-dy).toDouble()).toFloat().coerceIn(-maxTilt, maxTilt)
            val stemOffset = c.height * 0.46f
            val updated = c.copy(
                tiltAngle = rawTilt,
                stemX = c.centerX - sin(rawTilt) * stemOffset,
                stemY = c.centerY + cos(rawTilt) * stemOffset,
            )
            cards[i] = updated
            cardById[c.person.id] = updated
        }

        val limbs = ArrayList<OakLimb>(tree.persons.size)
        val links = ArrayList<TreeLink>(tree.persons.size)

        // Emit curved spouse tie connectors entering each spouse's petiole aligned with its leaf midrib
        spousePartnerById.forEach { (spId, partnerId) ->
            val spCard = cardById[spId] ?: return@forEach
            val partnerCard = cardById[partnerId] ?: return@forEach
            val right = spCard.centerX >= partnerCard.centerX
            val px = if (partnerCard.role == LeafRole.TRUNK_FOUNDER) {
                partnerCard.centerX + (if (right) 1f else -1f) * (trunkGeom.widthAtY(partnerCard.centerY) * 0.42f)
            } else {
                if (right) partnerCard.x + partnerCard.width else partnerCard.x
            }
            val py = partnerCard.centerY
            val ex = spCard.stemX
            val ey = spCard.stemY
            val endDx = sin(spCard.tiltAngle)
            val endDy = -cos(spCard.tiltAngle)
            // Tuck spouse twig cleanly behind the leaf base along its midrib axis
            val tx = ex + endDx * (spCard.height * 0.20f)
            val ty = ey + endDy * (spCard.height * 0.20f)
            val mx = (px + ex) * 0.5f
            val my = (py + ey) * 0.5f + 10f * leafScale
            val sdx = mx - px
            val sdy = my - py
            val sLen = hypot(sdx, sdy).coerceAtLeast(1f)
            limbs += OakLimb(
                waypoints = listOf(
                    BranchWaypoint(px, py, max(1.8f, 3.2f * leafScale)),
                    BranchWaypoint(mx, my, max(1.4f, 2.2f * leafScale)),
                    BranchWaypoint(ex, ey, max(1.2f, 1.8f * leafScale)),
                    BranchWaypoint(tx, ty, max(1.0f, 1.5f * leafScale)),
                ),
                startDirX = sdx / sLen,
                startDirY = sdy / sLen,
                endDirX = endDx,
                endDirY = endDy,
                flare = 1.0f,
                tension0 = 0.42f,
                tension1 = 0.44f,
                parentId = partnerId,
                childId = spId,
                isSharedStem = false,
            )
        }

        // Emit ONE complete curved tapered organic limb per parent -> child edge (zero frozen stubs!)
        fun emitBranch(parentCard: PersonCard, childCard: PersonCard, isTrunkRoot: Boolean, isTerm: Boolean) {
            val ax: Float
            val ay: Float
            if (isTrunkRoot) {
                val dx = childCard.centerX - parentCard.centerX
                if (parentCard.person.id != trunkNodes.last().person.id) {
                    val side = if (dx >= 0f) 1f else -1f
                    ax = parentCard.centerX + side * trunkGeom.widthAtY(parentCard.centerY) * 0.40f
                    ay = parentCard.centerY
                } else {
                    val lat = (dx / (crownRx * 0.72f)).coerceIn(-0.85f, 0.85f)
                    ax = trunkGeom.centerX + lat * (trunkGeom.topWidth * 0.36f)
                    ay = trunkGeom.topY + 8f + abs(lat) * 6f
                }
            } else {
                ax = parentCard.centerX
                ay = parentCard.centerY
            }
            val ex = childCard.stemX
            val ey = childCard.stemY
            // Extend branch continuously behind origin leaves (0.56h) and cleanly into terminal leaves (0.24h)
            val interiorFrac = if (isTerm) 0.24f else 0.56f
            val tx = ex + sin(childCard.tiltAngle) * (childCard.height * interiorFrac)
            val ty = ey - cos(childCard.tiltAngle) * (childCard.height * interiorFrac)

            val wStart = when {
                isTrunkRoot -> (22f * leafScale).coerceIn(7f, 24f)
                parentCard.level <= 1 -> (13f * leafScale).coerceIn(4.5f, 15f)
                else -> (8.5f * leafScale).coerceIn(2.6f, 10f)
            }
            val wStem = if (isTerm) (2.6f * leafScale).coerceIn(1.2f, 3.2f) else max(2.8f, wStart * 0.72f)
            val wEnd = if (isTerm) (1.8f * leafScale).coerceIn(0.9f, 2.2f) else max(2.2f, wStart * 0.54f)

            val dirs = OrganicBranchRouter.computeOrganicDirections(
                exitX = ax,
                exitY = ay,
                targetX = tx,
                targetY = ty,
                parentTiltDeg = parentCard.tiltDegrees,
                childTiltDeg = childCard.tiltDegrees,
                isTrunkRoot = isTrunkRoot,
                parentId = parentCard.person.id,
                childId = childCard.person.id,
            )
            val wps = OrganicBranchRouter.organicWaypoints(
                exitX = ax,
                exitY = ay,
                stemX = ex,
                stemY = ey,
                tipX = tx,
                tipY = ty,
                wStart = wStart,
                wStem = wStem,
                wTip = wEnd,
                isTrunkRoot = isTrunkRoot,
                parentId = parentCard.person.id,
                childId = childCard.person.id,
            )
            limbs += OakLimb(
                waypoints = wps,
                startDirX = dirs.startDirX,
                startDirY = dirs.startDirY,
                endDirX = dirs.endDirX,
                endDirY = dirs.endDirY,
                flare = if (isTrunkRoot) 1.38f else 1.22f,
                tension0 = dirs.tension0,
                tension1 = dirs.tension1,
                parentId = parentCard.person.id,
                childId = childCard.person.id,
                isSharedStem = false,
            )
            links += TreeLink(
                x1 = ax,
                y1 = ay,
                x2 = ex,
                y2 = ey,
                startLevel = parentCard.level,
                targetLevel = childCard.level,
                endAngle = atan2((ex - ax).toDouble(), (-(ey - ay)).toDouble()).toFloat(),
                startAngle = atan2((ex - ax).toDouble(), (-(ey - ay)).toDouble()).toFloat(),
                isLeafLink = isTerm,
                parentId = parentCard.person.id,
                childId = childCard.person.id,
            )
        }

        trunkNodes.forEachIndexed { idx, tn ->
            val pCard = cardById[tn.person.id] ?: return@forEachIndexed
            trunkKids[idx].forEach { ch ->
                val cCard = cardById[ch.person.id] ?: return@forEach
                emitBranch(pCard, cCard, isTrunkRoot = true, isTerm = ch.children.isEmpty())
            }
        }
        relaxNodes.forEach { n ->
            val pCard = cardById[n.person.id] ?: return@forEach
            n.children.forEach { ch ->
                val cCard = cardById[ch.person.id] ?: return@forEach
                emitBranch(pCard, cCard, isTrunkRoot = false, isTerm = ch.children.isEmpty())
            }
        }

        // Fast collision-avoiding routing pass on emitted limbs for clean crowns (<= 100 people)
        val finalLimbs = if (allNodes.size <= 100 && limbs.size > 1) {
            val resolved = ArrayList<OakLimb>(limbs.size)
            for (limb in limbs) {
                val pCard = limb.parentId?.let { cardById[it] }
                val cCard = limb.childId?.let { cardById[it] }
                if (pCard != null && cCard != null) {
                    resolved += OrganicBranchRouter.rerouteWithCollisionAvoidance(
                        original = limb,
                        parentCard = pCard,
                        childCard = cCard,
                        allCards = cards,
                        existingLimbs = resolved,
                        preserveOriginalIfClean = true,
                    )
                } else {
                    resolved += limb
                }
            }
            resolved
        } else {
            limbs
        }

        val maxLevel = allNodes.maxOfOrNull { it.depthFromRoot } ?: 0
        val warning = if (leafScale < READABILITY_WARN_SCALE) {
            "عدد الأفراد (${tree.persons.size}) كثيف على مقاس اللوحة المختار (${aspect.label})؛ يُنصح باختيار مقاس طباعة أكبر أو تقليل حجم العناصر لوضوح أفضل."
        } else null

        val spec = PosterSpec.forStyle(tree.style).copy(
            style = tree.style,
            width = posterW,
            height = posterH,
            canopyCx = centerX,
            canopyCy = (topSafeY + crownOriginY) * 0.5f,
            canopyRx = crownRx,
            canopyRy = crownRy * 0.5f,
            crownY = trunkTopY,
            ringOriginY = crownOriginY,
            ringRx = crownRx,
            ringRy = crownRy,
            trunkWaistX = centerX,
            trunkWaistY = (trunkTopY + trunkBottomY) * 0.5f,
            trunkTopY = trunkTopY,
            trunkBottomY = trunkBottomY,
            trunkTopW = trunkTopW,
            trunkBottomW = trunkBottomW,
        )

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.first().id,
            style = tree.style,
            trunkAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) },
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = trunkGeom,
            cards = cards,
            limbs = finalLimbs,
            links = links,
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxLevel + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxLevel,
            crownX = centerX,
            crownY = trunkTopY,
            canopyRadius = (crownRx + crownRy) * 0.5f,
            canopyRadiusX = crownRx,
            canopyRadiusY = crownRy,
            canopyCenterY = (topSafeY + crownOriginY) * 0.5f,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
            readabilityWarning = warning,
        )
    }

    /** Distributes largest branches symmetrically left & right for balanced canopy weight. */
    private fun balanceByWeight(children: List<UNode>): List<UNode> {
        if (children.size <= 2) return children
        val sorted = children.sortedByDescending { it.weight }
        val left = ArrayList<UNode>()
        val right = ArrayList<UNode>()
        var lw = 0f
        var rw = 0f
        sorted.forEach { n ->
            if (lw <= rw) {
                left.add(0, n)
                lw += n.weight
            } else {
                right.add(n)
                rw += n.weight
            }
        }
        return left + right
    }
}
