package com.mishjar.familytree.tree

import com.mishjar.familytree.data.PosterMove
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates naturally curved, organically varied cubic-Bezier / Catmull-Rom branch
 * geometry for family tree boughs and twigs so no branch ever looks like a rigid
 * straight radial broomstick.
 *
 * Also provides collision-avoiding dynamic re-routing for [LayoutTransformApplier]
 * and manual midpoint sculpting via [PosterMove] offsets.
 */
object OrganicBranchRouter {

    data class CurveDirections(
        val startDirX: Float,
        val startDirY: Float,
        val endDirX: Float,
        val endDirY: Float,
        val tension0: Float,
        val tension1: Float,
    )

    /** Deterministic signed float in [-1f, 1f] seeded from an edge's parent/child ids. */
    fun edgeHash(parentId: String?, childId: String?): Float {
        var h = (parentId?.hashCode() ?: 17) * 31 + (childId?.hashCode() ?: 37)
        h = h xor (h ushr 16)
        h *= 0x45d9f3b
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 32767.5f) - 1f
    }

    fun computeOrganicDirections(
        exitX: Float,
        exitY: Float,
        targetX: Float,
        targetY: Float,
        parentTiltDeg: Float,
        childTiltDeg: Float,
        isTrunkRoot: Boolean,
        parentId: String? = null,
        childId: String? = null,
        straighten: Float = 0f,
    ): CurveDirections {
        val dx = targetX - exitX
        val dy = targetY - exitY
        val chordDeg = Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
        val sway = edgeHash(parentId, childId)
        val s = (straighten.coerceIn(0f, 1f)) * 0.45f

        val startDeg = if (isTrunkRoot) {
            val verticalBlend = chordDeg * 0.44f + sway * 3.5f
            verticalBlend + (chordDeg * 0.72f - verticalBlend) * s
        } else {
            val organicBlend = chordDeg * 0.78f + parentTiltDeg * 0.22f
            organicBlend + (chordDeg * 0.92f - organicBlend) * s
        }

        val endDeg = childTiltDeg
        val t0 = if (isTrunkRoot) 0.48f - 0.08f * s else 0.44f - 0.07f * s
        val t1 = if (isTrunkRoot) 0.38f - 0.05f * s else 0.36f - 0.05f * s

        val sr = Math.toRadians(startDeg.toDouble())
        val er = Math.toRadians(endDeg.toDouble())
        return CurveDirections(
            startDirX = sin(sr).toFloat(),
            startDirY = (-cos(sr)).toFloat(),
            endDirX = sin(er).toFloat(),
            endDirY = (-cos(er)).toFloat(),
            tension0 = t0,
            tension1 = t1,
        )
    }

    fun organicWaypoints(
        exitX: Float,
        exitY: Float,
        stemX: Float,
        stemY: Float,
        tipX: Float,
        tipY: Float,
        wStart: Float,
        wStem: Float,
        wTip: Float,
        isTrunkRoot: Boolean,
        parentId: String? = null,
        childId: String? = null,
    ): List<BranchWaypoint> {
        val dx = stemX - exitX
        val dy = stemY - exitY
        val len = hypot(dx, dy)
        if (len < 36f) {
            return listOf(
                BranchWaypoint(exitX, exitY, wStart),
                BranchWaypoint(stemX, stemY, wStem),
                BranchWaypoint(tipX, tipY, wTip),
            )
        }
        val nx = -dy / len
        val ny = dx / len
        val h = edgeHash(parentId, childId)
        val sideSign = if (dx >= 0f) 1f else -1f
        val archFrac = if (isTrunkRoot) {
            0.055f + abs(h) * 0.025f
        } else {
            0.05f + abs(h) * 0.015f
        }
        val lateralFade = if (isTrunkRoot) (abs(dx) / 72f).coerceIn(0f, 1f) else (abs(dx) / 48f).coerceIn(0f, 1f)
        val bow = (len * archFrac * lateralFade).coerceIn(0f, if (isTrunkRoot) 24f else 16f)
        val tMid = if (isTrunkRoot) 0.42f else 0.46f
        val dirSign = if (dy < 0f) 0.82f else -0.82f
        val midX = exitX + dx * tMid + nx * bow * sideSign * dirSign
        val midY = exitY + dy * tMid + ny * bow * sideSign * dirSign
        val wMid = wStart + (wStem - wStart) * tMid.coerceIn(0.2f, 0.8f)

        return listOf(
            BranchWaypoint(exitX, exitY, wStart),
            BranchWaypoint(midX, midY, wMid),
            BranchWaypoint(stemX, stemY, wStem),
            BranchWaypoint(tipX, tipY, wTip),
        )
    }

    /** Returns live parent/child anchor endpoints for a dynamic connector. */
    fun liveAnchors(parentCard: PersonCard, childCard: PersonCard): FloatArray {
        val isSpouse = childCard.isSpouse
        val sx: Float
        val sy: Float
        if (isSpouse) {
            val right = childCard.centerX >= parentCard.centerX
            sx = if (right) parentCard.x + parentCard.width else parentCard.x
            sy = parentCard.centerY
        } else if (parentCard.role == LeafRole.TRUNK_FOUNDER) {
            sx = parentCard.centerX
            sy = parentCard.y + 8f
        } else {
            sx = parentCard.centerX
            sy = parentCard.centerY
        }

        val ex: Float
        val ey: Float
        val tx: Float
        val ty: Float
        if (isSpouse) {
            val right = childCard.centerX >= parentCard.centerX
            ex = if (right) childCard.x else childCard.x + childCard.width
            ey = childCard.centerY
            tx = ex
            ty = ey
        } else {
            ex = childCard.stemX
            ey = childCard.stemY
            // Interior anchor behind the leaf blade along its local axis:
            // origin/branch leaves extend behind the full blade (0.56h); terminal leaves tuck in (0.24h).
            val rad = childCard.tiltAngle
            val interiorFrac = if (childCard.role == LeafRole.TERMINAL_LEAF) 0.24f else 0.56f
            tx = ex + sin(rad) * (childCard.height * interiorFrac)
            ty = ey - cos(rad) * (childCard.height * interiorFrac)
        }
        return floatArrayOf(sx, sy, ex, ey, tx, ty)
    }

    /**
     * Re-computes one curved [OakLimb] connecting two live card anchor positions.
     */
    fun rerouteSingleLimb(
        original: OakLimb,
        parentCard: PersonCard,
        childCard: PersonCard,
        manualOffset: PosterMove? = null,
    ): OakLimb {
        val a = liveAnchors(parentCard, childCard)
        val sx = a[0]; val sy = a[1]; val ex = a[2]; val ey = a[3]; val tx = a[4]; val ty = a[5]
        val w0 = original.waypoints.firstOrNull()?.width ?: 8f
        val wEnd = original.waypoints.lastOrNull()?.width ?: 2.5f
        val isSpouse = childCard.isSpouse
        val dx = ex - sx
        val dy = ey - sy
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val h = edgeHash(original.parentId, original.childId)
        val sideSign = if (dx >= 0f) 1f else -1f
        val fade = (abs(dx) / 48f).coerceIn(0f, 1f)
        val autoBow = (len * (0.06f + abs(h) * 0.03f) * fade).coerceIn(0f, 24f)
        val dirSign = if (dy < 0f) 0.8f else -0.8f

        val mx = sx + dx * 0.48f + (manualOffset?.dx ?: (nx * autoBow * sideSign * dirSign))
        val my = sy + dy * 0.48f + (manualOffset?.dy ?: (ny * autoBow * sideSign * dirSign))
        val wMid = w0 + (wEnd - w0) * 0.50f
        val dEndX = sin(childCard.tiltAngle)
        val dEndY = -cos(childCard.tiltAngle)
        val startDx = (mx - sx) / hypot(mx - sx, my - sy).coerceAtLeast(1f)
        val startDy = (my - sy) / hypot(mx - sx, my - sy).coerceAtLeast(1f)

        return original.copy(
            waypoints = if (isSpouse) {
                listOf(
                    BranchWaypoint(sx, sy, w0.coerceAtMost(4f)),
                    BranchWaypoint(mx, my, ((w0 + wEnd) * 0.42f).coerceAtMost(3.2f)),
                    BranchWaypoint(ex, ey, wEnd.coerceAtMost(2.5f)),
                )
            } else {
                listOf(
                    BranchWaypoint(sx, sy, w0),
                    BranchWaypoint(mx, my, wMid),
                    BranchWaypoint(ex, ey, (wEnd * 1.15f).coerceAtMost(w0)),
                    BranchWaypoint(tx, ty, wEnd),
                )
            },
            startDirX = startDx,
            startDirY = startDy,
            endDirX = dEndX,
            endDirY = dEndY,
            leadY = null,
            isSharedStem = false,
        )
    }

    /**
     * Collision-avoiding dynamic path router for moved/reconnected branches.
     * Prefers natural organic curve, then evaluates smooth lateral deflections and S-curves
     * to route around unrelated person cards and non-sibling branches.
     */
    fun rerouteWithCollisionAvoidance(
        original: OakLimb,
        parentCard: PersonCard,
        childCard: PersonCard,
        allCards: List<PersonCard>,
        existingLimbs: List<OakLimb>,
        manualOffset: PosterMove? = null,
        preserveOriginalIfClean: Boolean = false,
    ): OakLimb {
        val base = if (preserveOriginalIfClean && (manualOffset == null || (manualOffset.dx == 0f && manualOffset.dy == 0f))) {
            original
        } else {
            rerouteSingleLimb(original, parentCard, childCard, manualOffset)
        }
        if (manualOffset != null && (manualOffset.dx != 0f || manualOffset.dy != 0f)) {
            return base
        }
        val pId = original.parentId
        val cId = original.childId
        val a0 = liveAnchors(parentCard, childCard)
        val marginBox = 260f
        val boxMinX = min(a0[0], a0[2]) - marginBox
        val boxMaxX = max(a0[0], a0[2]) + marginBox
        val boxMinY = min(a0[1], a0[3]) - marginBox
        val boxMaxY = max(a0[1], a0[3]) + marginBox

        val obstacles = allCards.filter { card ->
            !card.hidden && card.person.id != pId && card.person.id != cId &&
                card.x + card.width >= boxMinX && card.x <= boxMaxX &&
                card.y + card.height >= boxMinY && card.y <= boxMaxY
        }
        val otherLimbSamples = existingLimbs.mapNotNull { other ->
            if (other.childId == cId || other.parentId == cId || other.childId == pId) {
                null
            } else {
                val wps = other.waypoints
                if (wps.size < 2) return@mapNotNull null
                var oMinX = Float.POSITIVE_INFINITY
                var oMaxX = Float.NEGATIVE_INFINITY
                var oMinY = Float.POSITIVE_INFINITY
                var oMaxY = Float.NEGATIVE_INFINITY
                for (wp in wps) {
                    if (wp.x < oMinX) oMinX = wp.x
                    if (wp.x > oMaxX) oMaxX = wp.x
                    if (wp.y < oMinY) oMinY = wp.y
                    if (wp.y > oMaxY) oMaxY = wp.y
                }
                if (oMaxX < boxMinX || oMinX > boxMaxX || oMaxY < boxMinY || oMinY > boxMaxY) {
                    null
                } else {
                    val s = CanopyFoliage.sampleLimb(other, stepsPerSeg = 8)
                    if (s.size >= 2) (other.parentId == pId) to s else null
                }
            }
        }

        fun score(limb: OakLimb): Int {
            val pts = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 8)
            if (pts.size < 2) return 0
            var minLx = Float.POSITIVE_INFINITY
            var maxLx = Float.NEGATIVE_INFINITY
            var minLy = Float.POSITIVE_INFINITY
            var maxLy = Float.NEGATIVE_INFINITY
            for (p in pts) {
                if (p.x < minLx) minLx = p.x
                if (p.x > maxLx) maxLx = p.x
                if (p.y < minLy) minLy = p.y
                if (p.y > maxLy) maxLy = p.y
            }
            var hardCuts = 0
            var softBrushes = 0
            val pad = 6.5f
            val hardInset = 1.5f
            for (card in obstacles) {
                if (card.x + card.width + pad < minLx || card.x - pad > maxLx ||
                    card.y + card.height + pad < minLy || card.y - pad > maxLy
                ) continue
                var hitHard = false
                var hitSoft = false
                for (i in 0 until pts.lastIndex) {
                    val ax = pts[i].x; val ay = pts[i].y
                    val bx = pts[i + 1].x; val by = pts[i + 1].y
                    if (max(ax, bx) + pad < card.x || min(ax, bx) - pad > card.x + card.width ||
                        max(ay, by) + pad < card.y || min(ay, by) - pad > card.y + card.height
                    ) continue
                    val mx = (ax + bx) * 0.5f; val my = (ay + by) * 0.5f
                    if (
                        (ax in (card.x + hardInset)..(card.x + card.width - hardInset) && ay in (card.y + hardInset)..(card.y + card.height - hardInset)) ||
                        (bx in (card.x + hardInset)..(card.x + card.width - hardInset) && by in (card.y + hardInset)..(card.y + card.height - hardInset)) ||
                        (mx in (card.x + hardInset)..(card.x + card.width - hardInset) && my in (card.y + hardInset)..(card.y + card.height - hardInset))
                    ) {
                        hitHard = true
                        break
                    }
                    if (
                        (ax in (card.x - pad)..(card.x + card.width + pad) && ay in (card.y - pad)..(card.y + card.height + pad)) ||
                        (bx in (card.x - pad)..(card.x + card.width + pad) && by in (card.y - pad)..(card.y + card.height + pad)) ||
                        (mx in (card.x - pad)..(card.x + card.width + pad) && my in (card.y - pad)..(card.y + card.height + pad))
                    ) {
                        hitSoft = true
                    }
                }
                if (hitHard) hardCuts++ else if (hitSoft) softBrushes++
            }
            var crossHits = 0
            for ((isSibling, oPts) in otherLimbSamples) {
                outer@ for (i in 0 until pts.lastIndex) {
                    val ax = pts[i].x; val ay = pts[i].y; val bx = pts[i + 1].x; val by = pts[i + 1].y
                    val mx = (ax + bx) * 0.5f; val my = (ay + by) * 0.5f
                    // Allow sibling limbs to diverge cleanly inside the shared parent box
                    if (isSibling &&
                        mx in (parentCard.x - 4f)..(parentCard.x + parentCard.width + 4f) &&
                        my in (parentCard.y - 4f)..(parentCard.y + parentCard.height + 4f)
                    ) continue
                    val sMinX = min(ax, bx); val sMaxX = max(ax, bx)
                    val sMinY = min(ay, by); val sMaxY = max(ay, by)
                    for (j in 0 until oPts.lastIndex) {
                        val cx = oPts[j].x; val cy = oPts[j].y; val dx2 = oPts[j + 1].x; val dy2 = oPts[j + 1].y
                        if (max(cx, dx2) < sMinX || min(cx, dx2) > sMaxX ||
                            max(cy, dy2) < sMinY || min(cy, dy2) > sMaxY
                        ) continue
                        if (segmentsCross(ax, ay, bx, by, cx, cy, dx2, dy2)) {
                            crossHits++
                            break@outer
                        }
                    }
                }
            }
            return crossHits * 120 + hardCuts * 100 + softBrushes * 4
        }

        var best = base
        var bestScore = score(base)
        if (bestScore == 0) return base

        val sx = base.waypoints.first().x
        val sy = base.waypoints.first().y
        val w0 = base.waypoints.first().width
        val wEnd = base.waypoints.last().width
        val ex = childCard.stemX
        val ey = childCard.stemY
        val tx = base.waypoints.last().x
        val ty = base.waypoints.last().y
        val dx = ex - sx
        val dy = ey - sy
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val dEndX = sin(childCard.tiltAngle)
        val dEndY = -cos(childCard.tiltAngle)
        val keep4Wps = !childCard.isSpouse || base.waypoints.size >= 4
        val offsets = floatArrayOf(0f, 18f, 36f, 64f, 96f, 136f, 184f, 230f)
        val ts = floatArrayOf(0.50f, 0.34f, 0.66f, 0.22f, 0.78f)

        for (off in offsets) {
            val signs = if (off == 0f) floatArrayOf(1f) else floatArrayOf(1f, -1f)
            for (sign in signs) {
                for (t in ts) {
                    val mx = sx + dx * t + nx * off * sign
                    val my = sy + dy * t + ny * off * sign
                    val wMid = w0 + (wEnd - w0) * t
                    val candLen = hypot(mx - sx, my - sy).coerceAtLeast(1f)
                    val candStartDx = (mx - sx) / candLen
                    val candStartDy = (my - sy) / candLen
                    val trialWps = if (keep4Wps) {
                        val wStem = if (childCard.isSpouse) {
                            max(1.2f, 1.8f).coerceAtMost(w0)
                        } else {
                            (wEnd * 1.15f).coerceAtMost(w0)
                        }
                        listOf(
                            BranchWaypoint(sx, sy, w0),
                            BranchWaypoint(mx, my, wMid),
                            BranchWaypoint(ex, ey, wStem),
                            BranchWaypoint(tx, ty, wEnd),
                        )
                    } else {
                        listOf(
                            BranchWaypoint(sx, sy, w0.coerceAtMost(4f)),
                            BranchWaypoint(mx, my, ((w0 + wEnd) * 0.42f).coerceAtMost(3.2f)),
                            BranchWaypoint(tx, ty, wEnd.coerceAtMost(2.5f)),
                        )
                    }
                    val trial = base.copy(
                        waypoints = trialWps,
                        startDirX = candStartDx,
                        startDirY = candStartDy,
                        endDirX = dEndX,
                        endDirY = dEndY,
                    )
                    val s = score(trial)
                    if (s < bestScore) {
                        bestScore = s
                        best = trial
                        if (bestScore == 0) return best
                    }
                }
            }
        }
        // 2-waypoint smooth C-arch / S-curve fallback if a single midpoint still hits a leaf
        if (bestScore >= 100) {
            val wStem = if (childCard.isSpouse) {
                max(1.2f, 1.8f).coerceAtMost(w0)
            } else {
                (wEnd * 1.15f).coerceAtMost(w0)
            }
            val wA = w0 + (wEnd - w0) * 0.33f
            val wB = w0 + (wEnd - w0) * 0.67f
            for (off in floatArrayOf(28f, 55f, 95f, 145f)) {
                for (signA in floatArrayOf(1f, -1f)) {
                    for (signB in floatArrayOf(signA, -signA)) {
                        val ax = sx + dx * 0.33f + nx * off * signA
                        val ay = sy + dy * 0.33f + ny * off * signA
                        val bx = sx + dx * 0.67f + nx * off * signB
                        val by = sy + dy * 0.67f + ny * off * signB
                        val candLen = hypot(ax - sx, ay - sy).coerceAtLeast(1f)
                        val trialWps = if (keep4Wps) {
                            listOf(
                                BranchWaypoint(sx, sy, w0),
                                BranchWaypoint(ax, ay, wA),
                                BranchWaypoint(bx, by, wB),
                                BranchWaypoint(ex, ey, wStem),
                                BranchWaypoint(tx, ty, wEnd),
                            )
                        } else {
                            listOf(
                                BranchWaypoint(sx, sy, w0.coerceAtMost(4f)),
                                BranchWaypoint(ax, ay, ((w0 + wEnd) * 0.50f).coerceAtMost(3.4f)),
                                BranchWaypoint(bx, by, ((w0 + wEnd) * 0.36f).coerceAtMost(3.0f)),
                                BranchWaypoint(tx, ty, wEnd.coerceAtMost(2.5f)),
                            )
                        }
                        val trial = base.copy(
                            waypoints = trialWps,
                            startDirX = (ax - sx) / candLen,
                            startDirY = (ay - sy) / candLen,
                            endDirX = dEndX,
                            endDirY = dEndY,
                        )
                        val s = score(trial)
                        if (s < bestScore) {
                            bestScore = s
                            best = trial
                            if (bestScore == 0) return best
                        }
                    }
                }
            }
        }
        return best
    }

    /** Returns the midpoint coordinate of a limb for rendering a manual curve-sculpt handle. */
    fun limbMidpoint(limb: OakLimb): Pair<Float, Float>? {
        val wps = limb.waypoints
        if (wps.size < 2) return null
        return if (wps.size >= 3) {
            wps[1].x to wps[1].y
        } else {
            ((wps.first().x + wps.last().x) * 0.5f) to ((wps.first().y + wps.last().y) * 0.5f)
        }
    }

    private fun segmentsCross(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float,
    ): Boolean {
        val o1 = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
        val o2 = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax)
        val o3 = (dx - cx) * (ay - cy) - (dy - cy) * (ax - cx)
        val o4 = (dx - cx) * (by - cy) - (dy - cy) * (bx - cx)
        return (o1 > 0f && o2 < 0f || o1 < 0f && o2 > 0f) &&
            (o3 > 0f && o4 < 0f || o3 < 0f && o4 > 0f)
    }
}
