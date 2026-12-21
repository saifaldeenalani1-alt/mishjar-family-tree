package com.mishjar.familytree.tree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeOps
import com.mishjar.familytree.data.TreeStyle
import kotlin.math.max

/**
 * Right-to-left (RTL) balanced horizontal Reingold-Tilford layout designed specifically
 * for large families (`TreeStyle.HORIZONTAL_FAMILY`). Generations flow cleanly from right
 * (oldest ancestor) to left (youngest descendants), with smooth cubic Bezier curves,
 * balanced vertical subtree allocation, and zero edge crossings at 1000+ people.
 */
object HorizontalTreeLayout {

    private class HNode(
        val person: Person,
        val spouses: List<Person>,
        val role: LeafRole,
        val depth: Int,
    ) {
        var children: List<HNode> = emptyList()
        var w: Float = 112f
        var h: Float = 50f
        var subH: Float = 50f
        var cy: Float = 0f
        var cx: Float = 0f
    }

    fun build(tree: FamilyTree, trunkChain: List<Person>): TreeLayout {
        val byId = tree.persons.associateBy { it.id }
        val visited = HashSet<String>()
        val trunkIds = trunkChain.mapTo(HashSet()) { it.id }
        val nodeScale = tree.design.nodeSizeScale.coerceIn(0.7f, 1.45f)

        val kidComparator = compareBy<Person>({ it.birthYear ?: Int.MAX_VALUE }, { it.name }, { it.id })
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

        val allNodes = ArrayList<HNode>(tree.persons.size)

        fun buildSubtree(person: Person, depth: Int, isTrunk: Boolean): HNode {
            visited += person.id
            val spouses = spouseMap[person.id].orEmpty()
                .mapNotNull { byId[it] }
                .filter { it.id !in visited && it.id !in trunkIds }
                .onEach { visited += it.id }

            val rawKids = LinkedHashMap<String, Person>()
            childMap[person.id]?.forEach { rawKids.putIfAbsent(it.id, it) }
            spouses.forEach { sp -> childMap[sp.id]?.forEach { rawKids.putIfAbsent(it.id, it) } }

            val role = when {
                isTrunk -> LeafRole.TRUNK_FOUNDER
                rawKids.isEmpty() -> LeafRole.TERMINAL_LEAF
                depth <= 1 -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            val node = HNode(person, spouses, role, depth)
            allNodes += node

            val kids = rawKids.values
                .filter { it.id !in visited }
                .sortedWith(kidComparator)
                .map { kid ->
                    val nextIsTrunk = kid.id in trunkIds
                    buildSubtree(kid, depth + 1, nextIsTrunk)
                }
            node.children = kids
            if (kids.isEmpty() && !isTrunk) {
                // Keep terminal role accurately
            }
            return node
        }

        val rootPerson = trunkChain.first()
        val rootNode = buildSubtree(rootPerson, 0, isTrunk = true)

        // Attach any disconnected orphan branches gracefully to root
        tree.persons.forEach { p ->
            if (p.id !in visited) {
                val extra = buildSubtree(p, 1, isTrunk = false)
                rootNode.children = rootNode.children + extra
            }
        }

        val cardGapY = 20f * nodeScale
        val spouseGapY = 6f * nodeScale
        val spouseH = 38f * nodeScale
        val colStepX = 240f * nodeScale

        fun cardWidth(name: String, role: LeafRole): Float {
            val label = shortArabicLeafName(name)
            val baseFs = if (role == LeafRole.TRUNK_FOUNDER) 24f else 19f
            return (TreeLayoutEngine.estimateArabicTextWidth(label, baseFs) + 46f * nodeScale)
                .coerceIn(96f * nodeScale, 190f * nodeScale)
        }

        fun measure(node: HNode) {
            node.w = cardWidth(node.person.name, node.role)
            node.h = (if (node.role == LeafRole.TRUNK_FOUNDER) 54f else 46f) * nodeScale
            val ownStackH = node.h + node.spouses.size * (spouseH + spouseGapY)
            if (node.children.isEmpty()) {
                node.subH = ownStackH
            } else {
                var sum = 0f
                node.children.forEachIndexed { i, ch ->
                    measure(ch)
                    sum += ch.subH
                    if (i > 0) sum += cardGapY
                }
                node.subH = max(ownStackH, sum)
            }
        }
        measure(rootNode)

        val maxDepth = allNodes.maxOfOrNull { it.depth } ?: 0
        val topHeader = 285f
        val sidePad = 140f
        val bottomPad = 160f

        val contentH = rootNode.subH
        val posterH = max(1250f, topHeader + contentH + bottomPad)
        val posterW = max(1650f, sidePad * 2f + (maxDepth + 1) * colStepX + 80f)
        val startRightX = posterW - sidePad - 90f

        fun place(node: HNode, topY: Float) {
            node.cx = startRightX - node.depth * colStepX
            val ownExtraBelow = node.spouses.size * (spouseH + spouseGapY)
            val minCy = topY + node.h * 0.5f
            val maxCy = topY + node.subH - node.h * 0.5f - ownExtraBelow
            if (node.children.isEmpty()) {
                node.cy = minCy
            } else {
                val sum = node.children.sumOf { it.subH.toDouble() }.toFloat() +
                    cardGapY * (node.children.size - 1)
                var curY = topY + (node.subH - sum) * 0.5f
                node.children.forEach { ch ->
                    place(ch, curY)
                    curY += ch.subH + cardGapY
                }
                val avgCy = (node.children.first().cy + node.children.last().cy) * 0.5f
                node.cy = avgCy.coerceIn(minCy, max(minCy, maxCy))
            }
        }
        place(rootNode, topHeader)

        val cards = ArrayList<PersonCard>(allNodes.size + tree.persons.size / 4)
        val limbs = ArrayList<OakLimb>(allNodes.size)
        val links = ArrayList<TreeLink>(allNodes.size)
        val leafIds = HashSet<String>()
        val cardById = HashMap<String, PersonCard>()

        allNodes.forEach { node ->
            val role = when {
                node.role == LeafRole.TRUNK_FOUNDER -> LeafRole.TRUNK_FOUNDER
                node.children.isEmpty() -> LeafRole.TERMINAL_LEAF
                node.depth <= 1 -> LeafRole.ORIGIN_MAJOR
                else -> LeafRole.ORIGIN_BRANCH
            }
            val card = PersonCard(
                person = node.person,
                x = node.cx - node.w * 0.5f,
                y = node.cy - node.h * 0.5f,
                width = node.w,
                height = node.h,
                isSpouse = false,
                level = node.depth,
                tiltAngle = 0f,
                role = role,
                stemX = node.cx,
                stemY = node.cy,
                leafScale = nodeScale,
            )
            cards += card
            cardById[node.person.id] = card
            if (node.children.isEmpty() && role != LeafRole.TRUNK_FOUNDER) {
                leafIds += node.person.id
            }

            // Stack spouses neatly directly underneath the partner card with a short curved tie.
            var nextSpTop = card.y + card.height + spouseGapY
            node.spouses.forEach { sp ->
                val sw = cardWidth(sp.name, LeafRole.COMPANION_SPOUSE) * 0.88f
                val spCard = PersonCard(
                    person = sp,
                    x = node.cx - sw * 0.5f,
                    y = nextSpTop,
                    width = sw,
                    height = spouseH,
                    isSpouse = true,
                    level = node.depth,
                    tiltAngle = 0f,
                    role = LeafRole.COMPANION_SPOUSE,
                    stemX = node.cx,
                    stemY = nextSpTop + spouseH * 0.5f,
                    leafScale = nodeScale,
                )
                cards += spCard
                cardById[sp.id] = spCard
                nextSpTop += spouseH + spouseGapY
            }
        }

        // Smooth, strictly planar horizontal cubic-Bezier branches flowing right -> left.
        // Using exact horizontal start/end tangents with zero random vertical sway ensures
        // sibling curves never cross even on 600–1000+ person trees.
        allNodes.forEach { parent ->
            val pCard = cardById[parent.person.id] ?: return@forEach
            val baseW = when {
                parent.depth == 0 -> 13f * nodeScale
                parent.depth == 1 -> 9.5f * nodeScale
                else -> 6.0f * nodeScale
            }
            val kidCount = parent.children.size
            parent.children.forEachIndexed { idx, child ->
                val cCard = cardById[child.person.id] ?: return@forEachIndexed
                val startX = pCard.x
                // Gently fan exits vertically along the parent's left edge in exact child order
                // so sibling curves separate immediately with zero crossings or overlapping trunks.
                val startY = if (kidCount <= 1) pCard.centerY else {
                    val f = (idx + 0.5f) / kidCount.toFloat()
                    pCard.y + pCard.height * (0.20f + 0.60f * f)
                }
                val endX = cCard.x + cCard.width
                val endY = cCard.centerY
                val endW = if (child.children.isEmpty()) 2.6f * nodeScale else max(4f * nodeScale, baseW * 0.68f)
                limbs += OakLimb(
                    waypoints = listOf(
                        BranchWaypoint(startX, startY, baseW),
                        BranchWaypoint(endX, endY, endW),
                    ),
                    startDirX = -1f,
                    startDirY = 0f,
                    endDirX = -1f,
                    endDirY = 0f,
                    flare = 1.0f,
                    tension0 = 0.44f,
                    tension1 = 0.44f,
                    parentId = parent.person.id,
                    childId = child.person.id,
                )
                links += TreeLink(
                    x1 = startX,
                    y1 = startY,
                    x2 = endX,
                    y2 = endY,
                    startLevel = parent.depth,
                    targetLevel = child.depth,
                    isLeafLink = child.children.isEmpty(),
                    parentId = parent.person.id,
                    childId = child.person.id,
                )
            }
        }

        val spec = PosterSpec.PARCHMENT.copy(
            style = TreeStyle.HORIZONTAL_FAMILY,
            width = posterW,
            height = posterH,
            canopyCx = posterW * 0.5f,
            canopyCy = posterH * 0.5f,
            canopyRx = posterW * 0.44f,
            canopyRy = posterH * 0.40f,
            crownY = posterH * 0.5f,
            ringOriginY = posterH * 0.5f,
            ringRx = posterW * 0.45f,
            ringRy = posterH * 0.40f,
        )
        return TreeLayout(
            treeId = tree.id,
            rootId = rootPerson.id,
            style = TreeStyle.HORIZONTAL_FAMILY,
            trunkAncestors = trunkChain.dropLast(1).reversed().map { shortArabicLeafName(it.name) },
            trunkPersonIds = trunkChain.map { it.id },
            trunkGeometry = null,
            cards = cards,
            limbs = limbs,
            links = links,
            bounds = Bounds(0f, 0f, posterW, posterH),
            generationCount = maxDepth + 1,
            levels = cards.associate { it.person.id to it.level },
            leafIds = leafIds,
            maxLevel = maxDepth,
            crownX = startRightX,
            crownY = rootNode.cy,
            canopyRadius = max(posterW, posterH) * 0.45f,
            canopyRadiusX = posterW * 0.45f,
            canopyRadiusY = posterH * 0.40f,
            canopyCenterY = posterH * 0.5f,
            posterBounds = Bounds(0f, 0f, posterW, posterH),
            spec = spec,
        )
    }
}
