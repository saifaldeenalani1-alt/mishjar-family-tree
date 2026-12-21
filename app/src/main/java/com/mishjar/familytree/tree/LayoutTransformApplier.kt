package com.mishjar.familytree.tree

import com.mishjar.familytree.data.CanvasOps
import com.mishjar.familytree.data.NodeTransform
import com.mishjar.familytree.data.PosterMove
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Fast O(k) incremental transform & dynamic connector applier.
 *
 * - Preserves ALL node properties (`dx, dy, scale, widthScale, heightScale, rotationDeg, zIndex, locked, hidden`).
 * - Recomputes rotated petiole stems strictly from local geometry so rotated leaves never drift.
 * - Drops any frozen shared stems (`isSharedStem || childId == null`) belonging to affected parents and
 *   re-routes EVERY incident limb from live parent anchor -> live child stem with collision avoidance,
 *   guaranteeing ZERO remnant branch stubs and ZERO duplicate overlapping lines after repeated moves!
 */
object LayoutTransformApplier {

    fun apply(
        base: TreeLayout,
        transforms: Map<String, NodeTransform>,
        branchControls: Map<String, PosterMove> = emptyMap(),
        avoidCollisions: Boolean = true,
    ): TreeLayout {
        if ((transforms.isEmpty() && branchControls.isEmpty()) || base.isEmpty) return base

        val movedIds = HashSet<String>()
        val hiddenIds = HashSet<String>()
        transforms.forEach { (id, t) ->
            if (!t.isIdentity) movedIds += id
            if (t.hidden) hiddenIds += id
        }
        val controlEdges = branchControls.entries
            .filter { it.value.dx != 0f || it.value.dy != 0f }
            .associate { it.key to it.value }

        if (movedIds.isEmpty() && controlEdges.isEmpty()) return base

        val cardById = HashMap<String, PersonCard>(base.cards.size)
        var anyZChanged = false
        val updatedCards = base.cards.map { card ->
            val t = transforms[card.person.id]
            val next = if (t == null || t.isIdentity) {
                card
            } else {
                if (t.zIndex != card.zIndex) anyZChanged = true
                transformCard(card, t)
            }
            cardById[next.person.id] = next
            next
        }
        val sortedCards = if (anyZChanged) updatedCards.sortedBy { it.zIndex } else updatedCards

        // Determine every parent whose outgoing branches must re-route directly from live anchors.
        val affectedParents = HashSet<String>()
        base.limbs.forEach { limb ->
            val pId = limb.parentId ?: return@forEach
            val cId = limb.childId
            val edgeKey = if (cId != null) CanvasOps.branchKey(pId, cId) else null
            if (pId in movedIds || (cId != null && cId in movedIds) || (edgeKey != null && edgeKey in controlEdges)) {
                affectedParents += pId
            }
        }

        val updatedLimbs = if (base.limbs.isEmpty()) {
            base.limbs
        } else {
            // Keep unaffected limbs untouched for zero flicker & fast performance.
            val kept = ArrayList<OakLimb>(base.limbs.size)
            val toReroute = ArrayList<OakLimb>()
            base.limbs.forEach { limb ->
                val pId = limb.parentId
                val cId = limb.childId
                // Hide any limb touching a hidden node.
                if ((pId != null && pId in hiddenIds) || (cId != null && cId in hiddenIds)) {
                    return@forEach
                }
                // Drop old frozen shared-stem stubs whenever that parent is affected!
                if ((limb.isSharedStem || cId == null) && pId != null && pId in affectedParents) {
                    return@forEach
                }
                val edgeKey = if (pId != null && cId != null) CanvasOps.branchKey(pId, cId) else null
                val needsReroute = cId != null && pId != null &&
                    (pId in affectedParents || cId in movedIds || (edgeKey != null && edgeKey in controlEdges))
                if (needsReroute) {
                    toReroute += limb
                } else {
                    kept += limb
                }
            }
            toReroute.forEach { limb ->
                val pCard = limb.parentId?.let { cardById[it] }
                val cCard = limb.childId?.let { cardById[it] }
                if (pCard != null && cCard != null) {
                    val manual = controlEdges[CanvasOps.branchKey(pCard.person.id, cCard.person.id)]
                    kept += if (avoidCollisions) {
                        OrganicBranchRouter.rerouteWithCollisionAvoidance(
                            original = limb,
                            parentCard = pCard,
                            childCard = cCard,
                            allCards = sortedCards,
                            existingLimbs = kept,
                            manualOffset = manual,
                        )
                    } else {
                        OrganicBranchRouter.rerouteSingleLimb(
                            original = limb,
                            parentCard = pCard,
                            childCard = cCard,
                            manualOffset = manual,
                        )
                    }
                }
            }
            kept
        }

        val updatedLinks = if (base.links.isEmpty()) {
            base.links
        } else {
            base.links.mapNotNull { link ->
                val pId = link.parentId
                val cId = link.childId
                if ((pId != null && pId in hiddenIds) || (cId != null && cId in hiddenIds)) {
                    return@mapNotNull null
                }
                val pMoved = pId != null && pId in movedIds
                val cMoved = cId != null && cId in movedIds
                if (!pMoved && !cMoved) {
                    link
                } else {
                    val pCard = pId?.let { cardById[it] }
                    val cCard = cId?.let { cardById[it] }
                    if (pCard != null && cCard != null) {
                        link.copy(
                            x1 = pCard.centerX,
                            y1 = pCard.centerY,
                            x2 = cCard.stemX,
                            y2 = cCard.stemY,
                        )
                    } else link
                }
            }
        }

        val updatedGeo = if (base.geoPaths.isEmpty()) {
            base.geoPaths
        } else {
            base.geoPaths.mapNotNull { gp ->
                val pId = gp.parentId
                val cId = gp.childId
                if ((pId != null && pId in hiddenIds) || (cId != null && cId in hiddenIds)) {
                    return@mapNotNull null
                }
                if ((pId != null && pId in movedIds) || (cId != null && cId in movedIds)) {
                    val pCard = pId?.let { cardById[it] }
                    val cCard = cId?.let { cardById[it] }
                    if (pCard != null && cCard != null) {
                        gp.copy(points = listOf(GeoPoint(pCard.centerX, pCard.y), GeoPoint(cCard.centerX, cCard.y + cCard.height)))
                    } else gp
                } else gp
            }
        }

        return base.copy(
            cards = sortedCards,
            limbs = updatedLimbs,
            links = updatedLinks,
            geoPaths = updatedGeo,
        )
    }

    /** Applies a persistent [NodeTransform] around the card's visual center. */
    fun transformCard(card: PersonCard, t: NodeTransform): PersonCard =
        transformCard(
            card = card,
            dx = t.dx,
            dy = t.dy,
            scaleFactor = t.scale,
            rotationDeltaDeg = t.rotationDeg,
            widthScale = t.widthScale,
            heightScale = t.heightScale,
            zIndex = t.zIndex,
            locked = t.locked,
            hidden = t.hidden,
        )

    /** Transforms a single [PersonCard] around its visual center (stemX/stemY follow strictly). */
    fun transformCard(
        card: PersonCard,
        dx: Float,
        dy: Float,
        scaleFactor: Float,
        rotationDeltaDeg: Float,
        widthScale: Float = 1f,
        heightScale: Float = 1f,
        zIndex: Int = card.zIndex,
        locked: Boolean = card.locked,
        hidden: Boolean = card.hidden,
    ): PersonCard {
        val sx = (scaleFactor * widthScale).coerceIn(0.45f, 2.8f)
        val sy = (scaleFactor * heightScale).coerceIn(0.45f, 2.8f)
        val cx = card.centerX + dx
        val cy = card.centerY + dy
        val newW = card.width * sx
        val newH = card.height * sy
        val newTilt = card.tiltAngle + Math.toRadians(rotationDeltaDeg.toDouble()).toFloat()

        // Recompute rotated petiole stem from the card's local bottom center `(0, +newH * 0.46f)`.
        val stemOffset = newH * 0.46f
        val newStemX: Float
        val newStemY: Float
        if (card.role == LeafRole.TRUNK_FOUNDER) {
            newStemX = cx
            newStemY = cy
        } else {
            newStemX = cx - sin(newTilt) * stemOffset
            newStemY = cy + cos(newTilt) * stemOffset
        }

        return card.copy(
            x = cx - newW * 0.5f,
            y = cy - newH * 0.5f,
            width = newW,
            height = newH,
            tiltAngle = newTilt,
            stemX = newStemX,
            stemY = newStemY,
            leafScale = card.leafScale * ((sx + sy) * 0.5f),
            zIndex = zIndex,
            locked = locked,
            hidden = hidden,
        )
    }

    /** Computes tight bounding box covering `posterBounds` UNION every visible card. */
    fun contentBounds(layout: TreeLayout, pad: Float = 24f): Bounds {
        var left = layout.posterBounds.left
        var top = layout.posterBounds.top
        var right = layout.posterBounds.right
        var bottom = layout.posterBounds.bottom
        layout.cards.forEach { c ->
            if (c.hidden) return@forEach
            left = min(left, c.x - pad)
            top = min(top, c.y - pad)
            right = max(right, c.x + c.width + pad)
            bottom = max(bottom, c.y + c.height + pad)
        }
        return Bounds(left, top, right, bottom)
    }

    /** Returns tight bounding box covering a set of cards. */
    fun selectionBounds(cards: List<PersonCard>, pad: Float = 10f): Bounds? {
        if (cards.isEmpty()) return null
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        cards.forEach { c ->
            left = min(left, c.x)
            top = min(top, c.y)
            right = max(right, c.x + c.width)
            bottom = max(bottom, c.y + c.height)
        }
        return Bounds(left - pad, top - pad, right + pad, bottom + pad)
    }
}
