package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Architectural geometric family-tree layouts (zero bark, wood branches, or botanical leaves):
 * - [TreeStyle.INVERTED_PYRAMID]: Bottom-up tidy Reingold-Tilford inverted pyramid with
 *   ornate double-bordered Islamic octagons/cartouches and orthogonal stepped gold connectors.
 * - [TreeStyle.GEOMETRIC_TREE]: Minimalist stylized geometric tree silhouette (smooth
 *   trunk column + translucent dome) hosting a central gilded ancestor spine, strictly
 *   horizontal side limbs with alternating UP/DOWN offshoots, and an orthogonal upper crown.
 */
object GeometricTreeLayout {

    private class GNode(
        val person: Person,
        val spouses: List<Person>,
        val role: LeafRole,
        var gen: Int = 0,
    ) {
        var children: List<GNode> = emptyList()
        var w: Float = 0f
        var h: Float = 0f
        var fs: Float = 18f
        var subW: Float = 0f
        var cx: Float = 0f
        var cy: Float = 0f
    }

    private data class CardMeasure(val w: Float, val h: Float, val fs: Float)

    private fun measureCard(name: String, role: LeafRole, compact: Boolean): CardMeasure {
        val label = shortArabicLeafName(name)
        val n = label.length
        return when (role) {
            LeafRole.TRUNK_FOUNDER -> {
                val fs = if (n <= 7) 25f else 22f
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 44f).coerceIn(92f, 152f)
                CardMeasure(w, 48f, fs)
            }
            LeafRole.COMPANION_SPOUSE -> {
                val fs = if (compact) 16f else 18f
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 32f).coerceIn(68f, 118f)
                CardMeasure(w, if (compact) 34f else 38f, fs)
            }
            LeafRole.ORIGIN_MAJOR, LeafRole.ORIGIN_BRANCH -> {
                val fs = if (compact) (if (n <= 7) 19f else 17f) else (if (n <= 7) 22f else 19.5f)
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 38f)
                    .coerceIn(if (compact) 74f else 84f, 144f)
                CardMeasure(w, if (compact) 40f else 46f, fs)
            }
            LeafRole.TERMINAL_LEAF -> {
                val fs = if (compact) (if (n <= 7) 18f else 16f) else (if (n <= 7) 20.5f else 18f)
                val w = (TreeLayoutEngine.estimateArabicTextWidth(label, fs) + 34f)
                    .coerceIn(if (compact) 68f else 78f, 134f)
                CardMeasure(w, if (compact) 38f else 43f, fs)
            }
        }
    }

    private fun tidyPass(
        root: GNode,
        compact: Boolean,
        spouseGap: Float,
        siblingGap: Float,
    ): List<GNode> {
        val all = mutableListOf<GNode>()
        fun firstPass(node: GNode, gen: Int) {
            node.gen = gen
            all += node
            val m = measureCard(node.person.name, node.role, compact)
            node.w = m.w
            node.h = m.h
            node.fs = m.fs
            var totalOwn = node.w
            node.spouses.forEach { sp ->
                totalOwn += spouseGap + measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact).w
            }
            if (node.children.isEmpty()) {
                node.subW = totalOwn
            } else {
                var sum = 0f
                node.children.forEachIndexed { idx, ch ->
                    firstPass(ch, gen + 1)
                    sum += ch.subW
                    if (idx > 0) sum += siblingGap
                }
                node.subW = max(totalOwn, sum)
            }
        }
        firstPass(root, 0)

        fun secondPass(node: GNode, leftX: Float) {
            var center = leftX + node.subW * 0.5f
            if (node.children.isNotEmpty()) {
                val sum = node.children.sumOf { it.subW.toDouble() }.toFloat() +
                    siblingGap * max(0, node.children.size - 1)
                var cur = center - sum * 0.5f
                node.children.forEach { ch ->
                    secondPass(ch, cur)
                    cur += ch.subW + siblingGap
                }
                center = (node.children.first().cx + node.children.last().cx) * 0.5f
            }
            // Shift center left by half of spouse width so (self + spouses) stay symmetrical inside [center - subW/2, center + subW/2]
            var spTotalW = 0f
            node.spouses.forEach { sp ->
                spTotalW += spouseGap + measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact).w
            }
            node.cx = center - spTotalW * 0.5f
        }
        secondPass(root, 0f)
        return all
    }

    private fun steppedUpPoints(px: Float, pyTop: Float, cx: Float, cyBot: Float, busY: Float): List<GeoPoint> =
        if (abs(px - cx) < 1.5f) {
            listOf(GeoPoint(px, pyTop), GeoPoint(cx, cyBot))
        } else {
            listOf(
                GeoPoint(px, pyTop),
                GeoPoint(px, busY),
                GeoPoint(cx, busY),
                GeoPoint(cx, cyBot),
            )
        }

    fun build(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        return when (tree.style) {
            TreeStyle.INVERTED_PYRAMID -> buildInvertedPyramid(tree, trunkChain)
            else -> buildGeometricTreeTemplate(tree, trunkChain)
        }
    }

    // -----------------------------------------------------------------------
    // Style 1: INVERTED_PYRAMID — Bottom-up architectural pyramid
    // -----------------------------------------------------------------------

    private fun buildInvertedPyramid(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val trunkIds = trunkChain.map { it.id }.toSet()
        val visited = trunkIds.toMutableSet()

        fun measureBranch(person: Person): GNode {
            visited += person.id
            val spouses = TreeOps.spousesOf(tree, person.id)
                .filter { it.id != person.id && visited.add(it.id) }
            val kids = TreeOps.childrenOf(tree, person.id)
                .filter { it.id != person.id && it.id !in visited }
                .map { measureBranch(it) }
            val role = if (kids.isEmpty()) LeafRole.TERMINAL_LEAF else LeafRole.ORIGIN_BRANCH
            return GNode(person, spouses, role).apply { children = kids }
        }

        // Convert trunkChain into bottom-up connected hierarchy attaching side children balanced left/right
        val chainNodes = trunkChain.mapIndexed { idx, p ->
            val sp = TreeOps.spousesOf(tree, p.id).filter { it.id !in visited && visited.add(it.id) }
            GNode(p, sp, LeafRole.TRUNK_FOUNDER, gen = idx)
        }
        var toggleSide = -1
        for (i in chainNodes.indices) {
            val node = chainNodes[i]
            val sideKids = TreeOps.childrenOf(tree, node.person.id)
                .filter { it.id !in trunkIds && it.id !in visited }
                .map { measureBranch(it) }
            if (i < chainNodes.lastIndex) {
                val nextTrunk = chainNodes[i + 1]
                if (sideKids.isEmpty()) {
                    node.children = listOf(nextTrunk)
                } else {
                    val leftSide = mutableListOf<GNode>()
                    val rightSide = mutableListOf<GNode>()
                    sideKids.forEach { sk ->
                        if (toggleSide < 0) leftSide += sk else rightSide += sk
                        toggleSide = -toggleSide
                    }
                    // LTR coordinate space (leftSide < nextTrunk < rightSide)
                    node.children = leftSide + nextTrunk + rightSide
                }
            } else {
                node.children = sideKids
            }
        }

        val root = chainNodes.first()
        val compact = tree.persons.size > 18
        val spouseGap = 8f
        val siblingGap = 14f
        val allNodes = tidyPass(root, compact, spouseGap, siblingGap)

        val maxGen = allNodes.maxOf { it.gen }.coerceAtLeast(1)
        val rawRowH = 112f
        allNodes.forEach { it.cy = -it.gen * rawRowH }

        val rawMinX = allNodes.minOf { it.cx - it.w * 0.5f }
        val rawMaxX = allNodes.maxOf { n ->
            n.cx + n.w * 0.5f + n.spouses.sumOf { sp ->
                (measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact).w + spouseGap).toDouble()
            }.toFloat()
        }
        val rawSpanX = (rawMaxX - rawMinX).coerceAtLeast(1f)
        val cardScale = min(1f, 1270f / rawSpanX).coerceAtLeast(0.42f)
        val posterW = max(TreeLayoutEngine.POSTER_WIDTH, rawSpanX * cardScale + 230f)
        val rawSpanY = maxGen * rawRowH
        val posterH = max(TreeLayoutEngine.POSTER_HEIGHT, rawSpanY + 545f)
        val scaleY = min(1.06f, (posterH - 525f) / max(1f, rawSpanY))

        val scaleX = min(1f, (posterW - 220f) / rawSpanX)
        val rawCenterX = (rawMinX + rawMaxX) * 0.5f
        val shiftX = posterW * 0.5f - rawCenterX * scaleX
        val shiftY = posterH - 225f

        val cards = mutableListOf<PersonCard>()
        val geoPaths = mutableListOf<GeoConnector>()
        val geoJoints = mutableListOf<GeoJoint>()
        val links = mutableListOf<TreeLink>()
        val leafIds = mutableSetOf<String>()

        data class PlacedPos(val cx: Float, val cy: Float, val w: Float, val h: Float)
        val pos = mutableMapOf<String, PlacedPos>()

        allNodes.forEach { n ->
            val cx = n.cx * scaleX + shiftX
            val cy = n.cy * scaleY + shiftY
            val m = measureCard(n.person.name, n.role, compact)
            val w = m.w * cardScale
            val h = m.h * min(1f, max(0.84f, cardScale))
            pos[n.person.id] = PlacedPos(cx, cy, w, h)
            cards += PersonCard(
                person = n.person,
                x = cx - w * 0.5f,
                y = cy - h * 0.5f,
                width = w,
                height = h,
                isSpouse = false,
                level = n.gen,
                tiltAngle = 0f,
                role = n.role,
                stemX = cx,
                stemY = cy,
                leafScale = cardScale,
            )
            if (n.role == LeafRole.TERMINAL_LEAF) {
                leafIds += n.person.id
            }

            if (n.spouses.isNotEmpty()) {
                val spGap = spouseGap * cardScale
                var curRight = cx + w * 0.5f
                n.spouses.forEach { sp ->
                    val sm = measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact)
                    val sw = sm.w * cardScale
                    val sh = sm.h * min(1f, max(0.84f, cardScale))
                    val sx = curRight + spGap + sw * 0.5f
                    cards += PersonCard(
                        person = sp,
                        x = sx - sw * 0.5f,
                        y = cy - sh * 0.5f,
                        width = sw,
                        height = sh,
                        isSpouse = true,
                        level = n.gen,
                        tiltAngle = 0f,
                        role = LeafRole.COMPANION_SPOUSE,
                        stemX = sx,
                        stemY = cy,
                        leafScale = cardScale,
                    )
                    geoPaths += GeoConnector(
                        points = listOf(GeoPoint(curRight, cy), GeoPoint(sx - sw * 0.5f, cy)),
                        strokeWidth = 1.4f,
                        isSpouseBar = true,
                        cornerRadius = 0f,
                    )
                    geoJoints += GeoJoint((curRight + sx - sw * 0.5f) * 0.5f, cy, radius = 3.5f)
                    links += TreeLink(curRight, cy, sx, cy, n.gen, targetLevel = n.gen, isLeafLink = true, parentId = n.person.id, childId = sp.id)
                    curRight = sx + sw * 0.5f
                }
            }
        }

        // Adjust centering cleanly if any rightmost spouse slightly pushed off-center
        val minCardX = cards.minOf { it.x }
        val maxCardX = cards.maxOf { it.x + it.width }
        val edgeShift = posterW * 0.5f - (minCardX + maxCardX) * 0.5f
        if (abs(edgeShift) > 1.5f) {
            cards.replaceAll { it.copy(x = it.x + edgeShift, stemX = it.stemX + edgeShift) }
            pos.entries.forEach { e -> e.setValue(e.value.copy(cx = e.value.cx + edgeShift)) }
            geoPaths.replaceAll { gp ->
                gp.copy(points = gp.points.map { GeoPoint(it.x + edgeShift, it.y) })
            }
            geoJoints.replaceAll { it.copy(x = it.x + edgeShift) }
            links.replaceAll { it.copy(x1 = it.x1 + edgeShift, x2 = it.x2 + edgeShift) }
        }

        // Add bottom->top orthogonal connectors & diamond joints
        allNodes.forEach { n ->
            if (n.children.isEmpty()) return@forEach
            val p = pos[n.person.id]!!
            val pyTop = p.cy - p.h * 0.5f
            val isTrunkParent = n.role == LeafRole.TRUNK_FOUNDER
            if (n.children.size == 1) {
                val ch = n.children.first()
                val cp = pos[ch.person.id]!!
                val cyBot = cp.cy + cp.h * 0.5f
                val busY = (pyTop + cyBot) * 0.5f
                val isSpine = isTrunkParent && ch.role == LeafRole.TRUNK_FOUNDER
                geoPaths += GeoConnector(
                    points = steppedUpPoints(p.cx, pyTop, cp.cx, cyBot, busY),
                    strokeWidth = if (isSpine) 3.2f else 2.2f,
                    isMainSpine = isSpine,
                )
                geoJoints += GeoJoint(p.cx, pyTop, radius = 3.8f)
                links += TreeLink(p.cx, pyTop, cp.cx, cyBot, n.gen, targetLevel = ch.gen, isLeafLink = ch.children.isEmpty(), parentId = n.person.id, childId = ch.person.id)
            } else {
                val childBots = n.children.map { ch -> pos[ch.person.id]!!.let { it.cy + it.h * 0.5f } }
                val highestChildBot = childBots.min()
                val busY = pyTop - max(18f, (pyTop - highestChildBot) * 0.44f)
                val minCx = min(p.cx, n.children.minOf { pos[it.person.id]!!.cx })
                val maxCx = max(p.cx, n.children.maxOf { pos[it.person.id]!!.cx })
                geoPaths += GeoConnector(listOf(GeoPoint(p.cx, pyTop), GeoPoint(p.cx, busY)), strokeWidth = 2.6f, isMainSpine = true, cornerRadius = 0f)
                geoJoints += GeoJoint(p.cx, pyTop, radius = 4.0f)
                geoPaths += GeoConnector(listOf(GeoPoint(minCx, busY), GeoPoint(maxCx, busY)), strokeWidth = 2.3f, cornerRadius = 0f)
                geoJoints += GeoJoint(p.cx, busY, radius = 3.6f)
                n.children.forEach { ch ->
                    val cp = pos[ch.person.id]!!
                    val cyBot = cp.cy + cp.h * 0.5f
                    val isSpine = isTrunkParent && ch.role == LeafRole.TRUNK_FOUNDER
                    geoPaths += GeoConnector(
                        points = listOf(GeoPoint(cp.cx, busY), GeoPoint(cp.cx, cyBot)),
                        strokeWidth = if (isSpine) 3.0f else 2.1f,
                        isMainSpine = isSpine,
                        cornerRadius = 0f,
                    )
                    geoJoints += GeoJoint(cp.cx, busY, radius = 3.2f)
                    links += TreeLink(p.cx, pyTop, cp.cx, cyBot, n.gen, targetLevel = ch.gen, isLeafLink = ch.children.isEmpty(), parentId = n.person.id, childId = ch.person.id)
                }
            }
        }

        val rootPlaced = pos[root.person.id]!!
        val spec = PosterSpec.forStyle(tree.style).copy(width = posterW, height = posterH)
        return finalizeLayout(
            tree = tree,
            trunkChain = trunkChain,
            cards = cards,
            links = links,
            leafIds = leafIds,
            maxGen = maxGen,
            spec = spec,
            geoPaths = geoPaths,
            geoJoints = geoJoints,
            geoBackdrop = GeoBackdrop(
                isTreeTemplate = false,
                pedestalX = rootPlaced.cx,
                pedestalY = rootPlaced.cy + rootPlaced.h * 0.5f,
            ),
        )
    }

    // -----------------------------------------------------------------------
    // Style 2: GEOMETRIC_TREE — Minimalist tree silhouette + central spine +
    // horizontal alternating TOP/BOTTOM limbs + orthogonal upper crown
    // -----------------------------------------------------------------------

    private fun buildGeometricTreeTemplate(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val trunkIds = trunkChain.map { it.id }.toSet()
        val visited = trunkIds.toMutableSet()

        fun measureBranch(person: Person, level: Int): GNode {
            visited += person.id
            val spouses = TreeOps.spousesOf(tree, person.id)
                .filter { it.id != person.id && visited.add(it.id) }
            val kids = TreeOps.childrenOf(tree, person.id)
                .filter { it.id != person.id && it.id !in visited }
                .map { measureBranch(it, level + 1) }
            val role = if (kids.isEmpty()) LeafRole.TERMINAL_LEAF else LeafRole.ORIGIN_BRANCH
            return GNode(person, spouses, role, gen = level).apply { children = kids }
        }

        data class AncSlot(
            val idx: Int,
            val person: Person,
            val spouses: List<Person>,
            val children: List<GNode>,
        )

        val slots = trunkChain.mapIndexed { idx, p ->
            val sp = TreeOps.spousesOf(tree, p.id).filter { it.id !in visited && visited.add(it.id) }
            val kids = TreeOps.childrenOf(tree, p.id)
                .filter { it.id !in trunkIds && it.id !in visited }
                .map { measureBranch(it, level = 1) }
            AncSlot(idx, p, sp, kids)
        }

        val count = trunkChain.size.coerceAtLeast(1)
        val hasLowerSide = slots.dropLast(1).any { it.children.isNotEmpty() }
        val topChildren = slots.last().children
        val topDepth = if (topChildren.isEmpty()) 0 else {
            fun depthOf(n: GNode): Int = if (n.children.isEmpty()) 1 else 1 + n.children.maxOf { depthOf(it) }
            topChildren.maxOf { depthOf(it) }
        }

        val slotH = when {
            count <= 1 -> 112f
            count <= 10 -> 68f
            count <= 16 -> 60f
            else -> 52f
        }
        val trunkBodyH = if (count == 1) 144f else count * slotH + 18f
        val crownHeightNeeded = when {
            topDepth <= 0 -> 140f
            topDepth == 1 -> 340f
            topDepth == 2 -> 540f
            else -> 760f
        }
        val posterW = TreeLayoutEngine.POSTER_WIDTH
        val trunkCx = posterW * 0.5f
        val neededH = max(TreeLayoutEngine.POSTER_HEIGHT, TreeLayoutEngine.MIN_CROWN_Y_CLEARANCE + crownHeightNeeded + trunkBodyH + 250f)
        val trunkBottomY = neededH - 230f
        val trunkTopY = (trunkBottomY - trunkBodyH).coerceAtLeast(TreeLayoutEngine.MIN_CROWN_Y_CLEARANCE + crownHeightNeeded)
        val trunkTopW = 186f
        val trunkBotW = 248f
        fun trunkWidthAt(y: Float): Float {
            val t = ((trunkBottomY - y) / (trunkBottomY - trunkTopY).coerceAtLeast(1f)).coerceIn(0f, 1f)
            return trunkBotW + (trunkTopW - trunkBotW) * t
        }

        val cards = mutableListOf<PersonCard>()
        val geoPaths = mutableListOf<GeoConnector>()
        val geoJoints = mutableListOf<GeoJoint>()
        val links = mutableListOf<TreeLink>()
        val leafIds = mutableSetOf<String>()

        data class PlaquePos(val person: Person, val cy: Float, val w: Float, val h: Float)
        val plaquePositions = slots.mapIndexed { idx, slot ->
            val cy = if (count == 1) (trunkTopY + trunkBottomY) * 0.5f else trunkBottomY - (idx + 0.5f) * slotH
            val m = measureCard(slot.person.name, LeafRole.TRUNK_FOUNDER, compact = false)
            val ph = min(m.h, slotH * 0.78f).coerceAtLeast(32f)
            PlaquePos(slot.person, cy, m.w, ph)
        }

        // Main vertical double spine behind plaques
        if (plaquePositions.size >= 2) {
            geoPaths += GeoConnector(
                points = listOf(GeoPoint(trunkCx, plaquePositions.first().cy), GeoPoint(trunkCx, plaquePositions.last().cy)),
                strokeWidth = 4.2f,
                isMainSpine = true,
                cornerRadius = 0f,
            )
        }

        // Emit trunk plaques
        plaquePositions.forEachIndexed { idx, pp ->
            cards += PersonCard(
                person = pp.person,
                x = trunkCx - pp.w * 0.5f,
                y = pp.cy - pp.h * 0.5f,
                width = pp.w,
                height = pp.h,
                isSpouse = false,
                level = idx,
                tiltAngle = 0f,
                role = LeafRole.TRUNK_FOUNDER,
                stemX = trunkCx,
                stemY = pp.cy,
                leafScale = 1f,
            )
        }

        // Balance lower ancestor side children left/right cleanly, preferring open side over vertically adjacent occupied side
        data class LateralItem(val trunkIdx: Int, val plaque: PlaquePos, val origin: GNode, val side: Int)
        val leftItems = mutableListOf<LateralItem>()
        val rightItems = mutableListOf<LateralItem>()
        val preferredSpouseSide = mutableMapOf<Int, Int>()
        var leftW = 0f
        var rightW = 0f
        var lastLeftIdx = -10
        var lastRightIdx = -10
        fun subWeight(n: GNode): Float = 1f + n.spouses.size * 0.8f + n.children.sumOf { subWeight(it).toDouble() }.toFloat()

        slots.dropLast(1).forEachIndexed { idx, slot ->
            val pp = plaquePositions[idx]
            if (slot.children.isEmpty()) {
                preferredSpouseSide[idx] = if (leftW <= rightW) -1 else +1
                return@forEachIndexed
            }
            var hasL = false
            var hasR = false
            slot.children.sortedByDescending { subWeight(it) }.forEach { ch ->
                val chooseLeft = when {
                    idx - lastRightIdx <= 1 && idx - lastLeftIdx > 1 -> true
                    idx - lastLeftIdx <= 1 && idx - lastRightIdx > 1 -> false
                    else -> leftW <= rightW
                }
                if (chooseLeft) {
                    leftItems += LateralItem(idx, pp, ch, -1)
                    leftW += subWeight(ch)
                    lastLeftIdx = idx
                    hasL = true
                } else {
                    rightItems += LateralItem(idx, pp, ch, +1)
                    rightW += subWeight(ch)
                    lastRightIdx = idx
                    hasR = true
                }
            }
            preferredSpouseSide[idx] = when {
                !hasR -> +1
                !hasL -> -1
                else -> +1
            }
        }

        // Place trunk spouses outside the geometric trunk silhouette edges
        val spousePadL = mutableMapOf<Int, Float>()
        val spousePadR = mutableMapOf<Int, Float>()
        val trunkSpouseCards = mutableListOf<PersonCard>()
        slots.forEachIndexed { idx, slot ->
            if (slot.spouses.isEmpty()) return@forEachIndexed
            val pp = plaquePositions[idx]
            val pref = preferredSpouseSide[idx] ?: +1
            val tHalf = trunkWidthAt(pp.cy) * 0.5f
            var curR = trunkCx + tHalf + 18f
            var curL = trunkCx - tHalf - 18f
            slot.spouses.forEachIndexed { sIdx, sp ->
                val putRight = if (pref >= 0) (sIdx % 2 == 0) else (sIdx % 2 == 1)
                val sm = measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact = false)
                val sx = if (putRight) curR + sm.w * 0.5f else curL - sm.w * 0.5f
                val plaqueEdge = if (putRight) trunkCx + pp.w * 0.5f else trunkCx - pp.w * 0.5f
                val spEdge = if (putRight) sx - sm.w * 0.5f else sx + sm.w * 0.5f
                val spCard = PersonCard(
                    person = sp,
                    x = sx - sm.w * 0.5f,
                    y = pp.cy - sm.h * 0.5f,
                    width = sm.w,
                    height = sm.h,
                    isSpouse = true,
                    level = idx,
                    tiltAngle = 0f,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = sx,
                    stemY = pp.cy,
                    leafScale = 1f,
                )
                cards += spCard
                trunkSpouseCards += spCard
                geoPaths += GeoConnector(
                    points = listOf(GeoPoint(plaqueEdge, pp.cy), GeoPoint(spEdge, pp.cy)),
                    strokeWidth = 1.4f,
                    isSpouseBar = true,
                    cornerRadius = 0f,
                )
                geoJoints += GeoJoint((trunkCx + (if (putRight) 1 else -1) * tHalf), pp.cy, radius = 3.6f)
                links += TreeLink(plaqueEdge, pp.cy, sx, pp.cy, idx, targetLevel = idx, isLeafLink = true, parentId = pp.person.id, childId = sp.id)
                if (putRight) {
                    curR = sx + sm.w * 0.5f + 12f
                    spousePadR[idx] = curR - (trunkCx + tHalf)
                } else {
                    curL = sx - sm.w * 0.5f - 12f
                    spousePadL[idx] = (trunkCx - tHalf) - curL
                }
            }
        }

        // Place lateral branches with horizontal spine & alternating TOP/BOTTOM children
        val hasDesignerSig = tree.designerName.isNotBlank() || tree.designerSignatureStrokes.isNotEmpty()
        fun placeLateralSide(items: List<LateralItem>, side: Int, padByIdx: Map<Int, Float>) {
            if (items.isEmpty()) return
            val ordered = items.sortedBy { it.trunkIdx }
            val topExts = FloatArray(ordered.size)
            val botExts = FloatArray(ordered.size)
            ordered.forEachIndexed { i, it ->
                val kids = it.origin.children
                val hasMultiGrandTop = kids.withIndex().any { (k, c) -> k % 2 == 0 && c.children.size >= 2 }
                val hasMultiGrandBot = kids.withIndex().any { (k, c) -> k % 2 == 1 && c.children.size >= 2 }
                topExts[i] = when {
                    kids.isEmpty() -> 32f
                    hasMultiGrandTop -> 146f
                    else -> 98f
                }
                botExts[i] = when {
                    kids.size >= 2 && hasMultiGrandBot -> 146f
                    kids.size >= 2 -> 98f
                    else -> 32f
                }
            }
            val spineYs = FloatArray(ordered.size) { ordered[it].plaque.cy }
            val maxBotY = if (side < 0 && hasDesignerSig) neededH - 275f else trunkBottomY
            spineYs[0] = min(spineYs[0], maxBotY - botExts[0])
            for (i in 1 until ordered.size) {
                val req = botExts[i - 1] + topExts[i] + 18f
                spineYs[i] = min(spineYs[i], spineYs[i - 1] - req)
            }

            ordered.forEachIndexed { idx, item ->
                val spineY = spineYs[idx]
                val pp = item.plaque
                val tHalf = trunkWidthAt(pp.cy) * 0.5f
                val spPad = padByIdx[item.trunkIdx] ?: 0f
                val om = measureCard(item.origin.person.name, item.origin.role, compact = false)
                var oCx = trunkCx + side * (tHalf + max(42f, spPad + 22f) + om.w * 0.5f)
                trunkSpouseCards.forEach { spc ->
                    val yHit = (spineY - om.h * 0.5f - 8f) < (spc.y + spc.height) && (spc.y - 8f) < (spineY + om.h * 0.5f)
                    val xHit = (oCx - om.w * 0.5f - 8f) < (spc.x + spc.width) && (spc.x - 8f) < (oCx + om.w * 0.5f)
                    if (yHit && xHit) {
                        oCx = if (side > 0) {
                            max(oCx, spc.x + spc.width + 16f + om.w * 0.5f)
                        } else {
                            min(oCx, spc.x - 16f - om.w * 0.5f)
                        }
                    }
                }

                cards += PersonCard(
                    person = item.origin.person,
                    x = oCx - om.w * 0.5f,
                    y = spineY - om.h * 0.5f,
                    width = om.w,
                    height = om.h,
                    isSpouse = false,
                    level = 1,
                    role = item.origin.role,
                    stemX = oCx,
                    stemY = spineY,
                )
                if (item.origin.children.isEmpty()) leafIds += item.origin.person.id

                val ancEdgeX = trunkCx + side * pp.w * 0.5f
                val oInnerX = oCx - side * om.w * 0.5f
                if (abs(pp.cy - spineY) < 2f) {
                    geoPaths += GeoConnector(listOf(GeoPoint(ancEdgeX, pp.cy), GeoPoint(oInnerX, spineY)), strokeWidth = 2.8f, cornerRadius = 0f)
                } else {
                    val midX = trunkCx + side * (tHalf + 20f)
                    geoPaths += GeoConnector(listOf(GeoPoint(ancEdgeX, pp.cy), GeoPoint(midX, pp.cy), GeoPoint(midX, spineY), GeoPoint(oInnerX, spineY)), strokeWidth = 2.8f)
                }
                geoJoints += GeoJoint(ancEdgeX, pp.cy, radius = 4.2f)
                geoJoints += GeoJoint(oInnerX, spineY, radius = 3.6f)
                links += TreeLink(ancEdgeX, pp.cy, oCx, spineY, item.trunkIdx, targetLevel = 1, isLeafLink = item.origin.children.isEmpty(), parentId = pp.person.id, childId = item.origin.person.id)

                var spineStart = oCx + side * om.w * 0.5f
                item.origin.spouses.forEach { sp ->
                    val sm = measureCard(sp.name, LeafRole.COMPANION_SPOUSE, compact = false)
                    val sx = spineStart + side * (22f + sm.w * 0.5f)
                    val spInner = sx - side * sm.w * 0.5f
                    cards += PersonCard(sp, sx - sm.w * 0.5f, spineY - sm.h * 0.5f, sm.w, sm.h, true, 1, role = LeafRole.COMPANION_SPOUSE, stemX = sx, stemY = spineY)
                    geoPaths += GeoConnector(listOf(GeoPoint(spineStart, spineY), GeoPoint(spInner, spineY)), strokeWidth = 1.4f, isSpouseBar = true, cornerRadius = 0f)
                    geoJoints += GeoJoint((spineStart + spInner) * 0.5f, spineY, radius = 3.5f)
                    links += TreeLink(spineStart, spineY, sx, spineY, 1, targetLevel = 1, isLeafLink = true, parentId = item.origin.person.id, childId = sp.id)
                    spineStart = sx + side * sm.w * 0.5f
                }

                // Order terminal siblings inner, branching siblings outer so grandchildren extend cleanly outward
                val kids = item.origin.children.sortedBy { if (it.children.isEmpty()) 0 else 1 }
                if (kids.isNotEmpty()) {
                    val stations = (kids.size + 1) / 2
                    val availW = if (side < 0) (spineStart - 104f) else ((posterW - 104f) - spineStart)
                    val hasGrand = kids.any { it.children.isNotEmpty() }
                    val reserveGrand = if (hasGrand) 118f else 0f
                    val firstDist = min(84f, max(54f, availW * 0.24f))
                    val stGap = if (stations > 1) min(132f, max(86f, (availW - firstDist - reserveGrand) / (stations - 1))) else 0f
                    val firstSx = spineStart + side * firstDist
                    val lastSx = firstSx + side * max(0, stations - 1) * stGap

                    geoPaths += GeoConnector(listOf(GeoPoint(spineStart, spineY), GeoPoint(lastSx, spineY)), strokeWidth = 2.5f, cornerRadius = 0f)
                    geoJoints += GeoJoint(spineStart, spineY, radius = 3.6f)

                    kids.forEachIndexed { kIdx, ch ->
                        val st = kIdx / 2
                        val upOrDown = if (kIdx % 2 == 0) -1f else +1f
                        val sx = firstSx + side * st * stGap
                        val cm = measureCard(ch.person.name, ch.role, compact = false)
                        val cy = spineY + upOrDown * 66f
                        cards += PersonCard(ch.person, sx - cm.w * 0.5f, cy - cm.h * 0.5f, cm.w, cm.h, false, 2, role = ch.role, stemX = sx, stemY = cy)
                        if (ch.children.isEmpty()) leafIds += ch.person.id
                        val edgeY = cy - upOrDown * cm.h * 0.5f
                        geoPaths += GeoConnector(listOf(GeoPoint(sx, spineY), GeoPoint(sx, edgeY)), strokeWidth = 2.2f, cornerRadius = 0f)
                        geoJoints += GeoJoint(sx, spineY, radius = 3.5f)
                        links += TreeLink(sx, spineY, sx, cy, 1, targetLevel = 2, isLeafLink = ch.children.isEmpty(), parentId = item.origin.person.id, childId = ch.person.id)

                        // Extend grandchildren cleanly outward along `side`
                        if (ch.children.size == 1) {
                            val gc = ch.children.first()
                            val gm = measureCard(gc.person.name, gc.role, compact = true)
                            val gx = (sx + side * (cm.w * 0.5f + 32f + gm.w * 0.5f)).coerceIn(82f + gm.w * 0.5f, posterW - 82f - gm.w * 0.5f)
                            cards += PersonCard(gc.person, gx - gm.w * 0.5f, cy - gm.h * 0.5f, gm.w, gm.h, false, 3, role = gc.role, stemX = gx, stemY = cy)
                            if (gc.children.isEmpty()) leafIds += gc.person.id
                            val chOut = sx + side * cm.w * 0.5f
                            val gcIn = gx - side * gm.w * 0.5f
                            geoPaths += GeoConnector(listOf(GeoPoint(chOut, cy), GeoPoint(gcIn, cy)), strokeWidth = 2.0f, cornerRadius = 0f)
                            geoJoints += GeoJoint(chOut, cy, radius = 3.4f)
                            links += TreeLink(chOut, cy, gx, cy, 2, targetLevel = 3, isLeafLink = true, parentId = ch.person.id, childId = gc.person.id)
                        } else if (ch.children.size >= 2) {
                            val chOut = sx + side * cm.w * 0.5f
                            val subEndX = chOut + side * (44f + (ch.children.size - 1) / 2 * 96f)
                            geoPaths += GeoConnector(listOf(GeoPoint(chOut, cy), GeoPoint(subEndX, cy)), strokeWidth = 2.0f, cornerRadius = 0f)
                            ch.children.forEachIndexed { gi, gc ->
                                val gSt = gi / 2
                                val gUD = if (gi % 2 == 0) -1f else +1f
                                val gx = (chOut + side * (44f + gSt * 96f)).coerceIn(82f, posterW - 82f)
                                val gm = measureCard(gc.person.name, gc.role, compact = true)
                                val gy = cy + gUD * 46f
                                cards += PersonCard(gc.person, gx - gm.w * 0.5f, gy - gm.h * 0.5f, gm.w, gm.h, false, 3, role = gc.role, stemX = gx, stemY = gy)
                                leafIds += gc.person.id
                                geoPaths += GeoConnector(listOf(GeoPoint(gx, cy), GeoPoint(gx, gy - gUD * gm.h * 0.5f)), strokeWidth = 1.9f, cornerRadius = 0f)
                                geoJoints += GeoJoint(gx, cy, radius = 3.0f)
                                links += TreeLink(chOut, cy, gx, gy, 2, targetLevel = 3, isLeafLink = true, parentId = ch.person.id, childId = gc.person.id)
                            }
                        }
                    }
                }
            }
        }

        placeLateralSide(leftItems, -1, spousePadL)
        placeLateralSide(rightItems, +1, spousePadR)

        // Upper Geometric Crown above top ancestor inside smooth oval canopy dome
        val crownFloorY = trunkTopY - 68f
        val crownCeilY = TreeLayoutEngine.MIN_CROWN_Y_CLEARANCE + 58f
        val crownCy = (crownFloorY + crownCeilY) * 0.5f
        val crownRy = max(250f, (crownFloorY - crownCeilY) * 0.58f)
        val crownRx = 605f

        if (topChildren.isNotEmpty()) {
            val crownRoot = GNode(trunkChain.last(), emptyList(), LeafRole.TRUNK_FOUNDER).apply { children = topChildren }
            val cCompact = topChildren.sumOf { 1 + it.children.size } > 8
            val cSpGap = 8f
            val crownNodes = tidyPass(crownRoot, cCompact, cSpGap, 14f).filter { it.person.id != trunkChain.last().id }
            val maxCg = crownNodes.maxOf { it.gen }.coerceAtLeast(1)

            val rawMinX = crownNodes.minOf { it.cx - it.w * 0.5f }
            val rawMaxX = crownNodes.maxOf { n ->
                n.cx + n.w * 0.5f + n.spouses.sumOf { (measureCard(it.name, LeafRole.COMPANION_SPOUSE, cCompact).w + cSpGap).toDouble() }.toFloat()
            }
            val cScale = min(1f, 1170f / (rawMaxX - rawMinX).coerceAtLeast(1f)).coerceAtLeast(0.45f)
            val cShiftX = trunkCx - ((rawMinX + rawMaxX) * 0.5f) * cScale

            val genSpan = (trunkTopY - 195f - (crownCeilY + 45f)).coerceAtLeast(160f)
            val stepY = if (maxCg <= 1) 0f else genSpan / (maxCg - 1)

            val cPos = mutableMapOf<String, Triple<Float, Float, Pair<Float, Float>>>()
            crownNodes.forEach { n ->
                val cx = n.cx * cScale + cShiftX
                val cy = (trunkTopY - 195f) - (n.gen - 1) * stepY
                val m = measureCard(n.person.name, n.role, cCompact)
                val w = m.w * cScale
                val h = m.h * min(1f, max(0.86f, cScale))
                cPos[n.person.id] = Triple(cx, cy, w to h)
                cards += PersonCard(n.person, cx - w * 0.5f, cy - h * 0.5f, w, h, false, n.gen, role = n.role, stemX = cx, stemY = cy, leafScale = cScale)
                if (n.role == LeafRole.TERMINAL_LEAF) leafIds += n.person.id

                var curR = cx + w * 0.5f
                n.spouses.forEach { sp ->
                    val sm = measureCard(sp.name, LeafRole.COMPANION_SPOUSE, cCompact)
                    val sw = sm.w * cScale
                    val sh = sm.h * min(1f, max(0.86f, cScale))
                    val sx = curR + cSpGap * cScale + sw * 0.5f
                    cards += PersonCard(sp, sx - sw * 0.5f, cy - sh * 0.5f, sw, sh, true, n.gen, role = LeafRole.COMPANION_SPOUSE, stemX = sx, stemY = cy, leafScale = cScale)
                    geoPaths += GeoConnector(listOf(GeoPoint(curR, cy), GeoPoint(sx - sw * 0.5f, cy)), strokeWidth = 1.4f, isSpouseBar = true, cornerRadius = 0f)
                    geoJoints += GeoJoint((curR + sx - sw * 0.5f) * 0.5f, cy, radius = 3.5f)
                    curR = sx + sw * 0.5f
                }
            }

            // Trunk top -> gen 1 crown bus
            val topPlaque = plaquePositions.last()
            val tTopY = topPlaque.cy - topPlaque.h * 0.5f
            val g1BusY = (tTopY + (trunkTopY - 195f)) * 0.52f
            val g1Xs = topChildren.map { cPos[it.person.id]!!.first } + trunkCx
            geoPaths += GeoConnector(listOf(GeoPoint(trunkCx, tTopY), GeoPoint(trunkCx, g1BusY)), strokeWidth = 3.2f, isMainSpine = true, cornerRadius = 0f)
            geoJoints += GeoJoint(trunkCx, tTopY, radius = 4.4f)
            geoPaths += GeoConnector(listOf(GeoPoint(g1Xs.min(), g1BusY), GeoPoint(g1Xs.max(), g1BusY)), strokeWidth = 2.6f, cornerRadius = 0f)
            geoJoints += GeoJoint(trunkCx, g1BusY, radius = 4.0f)
            topChildren.forEach { ch ->
                val (cx, cy, wh) = cPos[ch.person.id]!!
                val cyBot = cy + wh.second * 0.5f
                geoPaths += GeoConnector(listOf(GeoPoint(cx, g1BusY), GeoPoint(cx, cyBot)), strokeWidth = 2.4f, cornerRadius = 0f)
                geoJoints += GeoJoint(cx, g1BusY, radius = 3.5f)
                links += TreeLink(trunkCx, tTopY, cx, cyBot, topPlaque.person.let { count - 1 }, targetLevel = 1, isLeafLink = ch.children.isEmpty(), parentId = topPlaque.person.id, childId = ch.person.id)
            }

            // Crown gen N -> gen N+1
            crownNodes.forEach { n ->
                if (n.children.isEmpty()) return@forEach
                val (px, py, pwh) = cPos[n.person.id]!!
                val pyTop = py - pwh.second * 0.5f
                if (n.children.size == 1) {
                    val ch = n.children.first()
                    val (cx, cy, cwh) = cPos[ch.person.id]!!
                    val cyBot = cy + cwh.second * 0.5f
                    geoPaths += GeoConnector(steppedUpPoints(px, pyTop, cx, cyBot, (pyTop + cyBot) * 0.5f), strokeWidth = 2.2f)
                    geoJoints += GeoJoint(px, pyTop, radius = 3.5f)
                    links += TreeLink(px, pyTop, cx, cyBot, n.gen, targetLevel = ch.gen, isLeafLink = ch.children.isEmpty(), parentId = n.person.id, childId = ch.person.id)
                } else {
                    val busY = (pyTop + n.children.maxOf { cPos[it.person.id]!!.let { c -> c.second + c.third.second * 0.5f } }) * 0.5f
                    val xs = n.children.map { cPos[it.person.id]!!.first } + px
                    geoPaths += GeoConnector(listOf(GeoPoint(px, pyTop), GeoPoint(px, busY)), strokeWidth = 2.2f, cornerRadius = 0f)
                    geoJoints += GeoJoint(px, pyTop, radius = 3.5f)
                    geoPaths += GeoConnector(listOf(GeoPoint(xs.min(), busY), GeoPoint(xs.max(), busY)), strokeWidth = 2.1f, cornerRadius = 0f)
                    geoJoints += GeoJoint(px, busY, radius = 3.2f)
                    n.children.forEach { ch ->
                        val (cx, cy, cwh) = cPos[ch.person.id]!!
                        val cyBot = cy + cwh.second * 0.5f
                        geoPaths += GeoConnector(listOf(GeoPoint(cx, busY), GeoPoint(cx, cyBot)), strokeWidth = 2.1f, cornerRadius = 0f)
                        geoJoints += GeoJoint(cx, busY, radius = 3.0f)
                        links += TreeLink(px, pyTop, cx, cyBot, n.gen, targetLevel = ch.gen, isLeafLink = ch.children.isEmpty(), parentId = n.person.id, childId = ch.person.id)
                    }
                }
            }
        }

        val spec = PosterSpec.forStyle(tree.style).copy(width = posterW, height = neededH, canopyCx = trunkCx, canopyCy = crownCy, canopyRx = crownRx, canopyRy = crownRy)
        val totalDepth = max(count - 1, topDepth + count - 1)
        return finalizeLayout(
            tree = tree,
            trunkChain = trunkChain,
            cards = cards,
            links = links,
            leafIds = leafIds,
            maxGen = totalDepth,
            spec = spec,
            geoPaths = geoPaths,
            geoJoints = geoJoints,
            geoBackdrop = GeoBackdrop(
                isTreeTemplate = true,
                pedestalX = trunkCx,
                pedestalY = trunkBottomY + 18f,
                crownCx = trunkCx,
                crownCy = crownCy,
                crownRx = crownRx,
                crownRy = crownRy,
                trunkTopY = trunkTopY,
                trunkBottomY = trunkBottomY,
                trunkTopW = trunkTopW,
                trunkBottomW = trunkBotW,
            ),
        )
    }

    private fun finalizeLayout(
        tree: FamilyTree,
        trunkChain: List<Person>,
        cards: List<PersonCard>,
        links: List<TreeLink>,
        leafIds: Set<String>,
        maxGen: Int,
        spec: PosterSpec,
        geoPaths: List<GeoConnector>,
        geoJoints: List<GeoJoint>,
        geoBackdrop: GeoBackdrop,
    ): TreeLayout {
        val cardLeft = cards.minOfOrNull { it.x } ?: 120f
        val cardTop = cards.minOfOrNull { it.y } ?: 320f
        val cardRight = cards.maxOfOrNull { it.x + it.width } ?: (spec.width - 120f)
        val cardBottom = cards.maxOfOrNull { it.y + it.height } ?: (spec.height - 200f)
        val displayAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) }

        return TreeLayout(
            treeId = tree.id,
            rootId = trunkChain.firstOrNull()?.id,
            style = tree.style,
            trunkAncestors = displayAncestors,
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = null,
            cards = cards,
            limbs = emptyList(),
            links = links,
            bounds = Bounds(
                min(cardLeft - 48f, 96f),
                min(cardTop - 48f, 260f),
                max(cardRight + 48f, spec.width - 96f),
                max(cardBottom + 96f, spec.height - 140f),
            ),
            generationCount = maxGen + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxGen,
            crownX = spec.canopyCx,
            crownY = spec.crownY,
            canopyRadius = (spec.canopyRx + spec.canopyRy) * 0.5f,
            canopyRadiusX = spec.canopyRx,
            canopyRadiusY = spec.canopyRy,
            canopyCenterY = spec.canopyCy,
            posterBounds = Bounds(0f, 0f, spec.width, spec.height),
            spec = spec,
            geoPaths = geoPaths,
            geoJoints = geoJoints,
            geoBackdrop = geoBackdrop,
        )
    }
}
