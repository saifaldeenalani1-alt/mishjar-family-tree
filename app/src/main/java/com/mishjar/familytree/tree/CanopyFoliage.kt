package com.mishjar.familytree.tree

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class LimbSample(
    val x: Float,
    val y: Float,
    val nx: Float,
    val ny: Float,
    val halfWidth: Float,
)

data class AccentLeaf(
    val stemX: Float,
    val stemY: Float,
    val tiltDeg: Float,
    val heightPx: Float,
    val isOlive: Boolean,
    val opacity: Float = 0.90f,
)

data class CanopyGeometry(
    val limbs: List<OakLimb>,
    val accentLeaves: List<AccentLeaf>,
)

/**
 * Shared continuous oak-limb spline sampler + uncluttered outer-skirt foliage
 * caps so no painted trunk stub ever ends bare and zero decorative twigs cross
 * over interior lineage branches.
 */
object CanopyFoliage {

    private fun normVec(vx: Float, vy: Float): Pair<Float, Float> {
        val len = hypot(vx, vy).coerceAtLeast(0.0001f)
        return (vx / len) to (vy / len)
    }

    fun sampleLimb(limb: OakLimb, stepsPerSeg: Int = 18): List<LimbSample> {
        val wps = limb.waypoints
        if (wps.size < 2) return emptyList()

        if (wps.size == 2 && limb.startDirX != null && limb.startDirY != null && limb.endDirX != null && limb.endDirY != null) {
            val p0x = wps[0].x
            val p0y = wps[0].y
            val p3x = wps[1].x
            val p3y = wps[1].y
            val w0 = wps[0].width
            val w1 = wps[1].width
            val (d0x, d0y) = normVec(limb.startDirX, limb.startDirY)
            val (d3x, d3y) = normVec(limb.endDirX, limb.endDirY)

            val samples = ArrayList<LimbSample>(stepsPerSeg + 6)
            var cx0 = p0x
            var cy0 = p0y
            var cw0 = w0
            var hasLead = false
            val leadY = limb.leadY
            if (leadY != null && leadY < p0y - 0.5f) {
                hasLead = true
                val leadLen = p0y - leadY
                val approxCurve = hypot(p3x - p0x, p3y - leadY).coerceAtLeast(1f)
                val wJ = w0 + (w1 - w0) * (leadLen / (leadLen + approxCurve)).pow(0.85f)
                val leadSteps = 4
                for (i in 0..leadSteps) {
                    val f = i / leadSteps.toFloat()
                    val y = p0y + (leadY - p0y) * f
                    var w = w0 + (wJ - w0) * f
                    if (limb.flare > 1f && f < 0.16f) {
                        val ff = 1f - f / 0.16f
                        w *= 1f + (limb.flare - 1f) * (ff * ff)
                    }
                    samples += LimbSample(p0x, y, 1f, 0f, w * 0.5f)
                }
                cx0 = p0x
                cy0 = leadY
                cw0 = wJ
            }
            val chord = hypot(p3x - cx0, p3y - cy0).coerceAtLeast(1f)
            val p1x = cx0 + d0x * chord * limb.tension0
            val p1y = cy0 + d0y * chord * limb.tension0
            val p2x = p3x - d3x * chord * limb.tension1
            val p2y = p3y - d3y * chord * limb.tension1

            val startK = if (hasLead) 1 else 0
            for (i in startK..stepsPerSeg) {
                val t = i / stepsPerSeg.toFloat()
                val u = 1f - t
                val x = u * u * u * cx0 + 3f * u * u * t * p1x + 3f * u * t * t * p2x + t * t * t * p3x
                val y = u * u * u * cy0 + 3f * u * u * t * p1y + 3f * u * t * t * p2y + t * t * t * p3y
                val dx = 3f * u * u * (p1x - cx0) + 6f * u * t * (p2x - p1x) + 3f * t * t * (p3x - p2x)
                val dy = 3f * u * u * (p1y - cy0) + 6f * u * t * (p2y - p1y) + 3f * t * t * (p3y - p2y)
                val (tx, ty) = normVec(dx, dy)
                var w = cw0 + (w1 - cw0) * t.pow(0.85f)
                if (limb.flare > 1f && t < 0.16f) {
                    val f = 1f - t / 0.16f
                    w *= 1f + (limb.flare - 1f) * (f * f)
                }
                samples += LimbSample(x, y, -ty, tx, w * 0.5f)
            }
            return samples
        }

        val n = wps.size
        val tansX = FloatArray(n)
        val tansY = FloatArray(n)
        for (i in 0 until n) {
            when (i) {
                0 -> {
                    val tx = limb.startDirX ?: (wps[1].x - wps[0].x)
                    val ty = limb.startDirY ?: (wps[1].y - wps[0].y)
                    val (nx, ny) = normVec(tx, ty)
                    tansX[i] = nx
                    tansY[i] = ny
                }
                n - 1 -> {
                    val tx = limb.endDirX ?: (wps[n - 1].x - wps[n - 2].x)
                    val ty = limb.endDirY ?: (wps[n - 1].y - wps[n - 2].y)
                    val (nx, ny) = normVec(tx, ty)
                    tansX[i] = nx
                    tansY[i] = ny
                }
                else -> {
                    val (nx, ny) = normVec(wps[i + 1].x - wps[i - 1].x, wps[i + 1].y - wps[i - 1].y)
                    tansX[i] = nx
                    tansY[i] = ny
                }
            }
        }

        val samples = ArrayList<LimbSample>((n - 1) * stepsPerSeg + 1)
        val totalSegs = (n - 1).toFloat()
        for (i in 0 until n - 1) {
            val p0 = wps[i]
            val p3 = wps[i + 1]
            val segLen = hypot(p3.x - p0.x, p3.y - p0.y).coerceAtLeast(1f)
            val c = segLen * 0.38f
            val p1x = p0.x + tansX[i] * c
            val p1y = p0.y + tansY[i] * c
            val p2x = p3.x - tansX[i + 1] * c
            val p2y = p3.y - tansY[i + 1] * c

            val startK = if (i == 0) 0 else 1
            for (k in startK..stepsPerSeg) {
                val t = k / stepsPerSeg.toFloat()
                val u = 1f - t
                val x = u * u * u * p0.x + 3f * u * u * t * p1x + 3f * u * t * t * p2x + t * t * t * p3.x
                val y = u * u * u * p0.y + 3f * u * u * t * p1y + 3f * u * t * t * p2y + t * t * t * p3.y
                val dx = 3f * u * u * (p1x - p0.x) + 6f * u * t * (p2x - p1x) + 3f * t * t * (p3.x - p2x)
                val dy = 3f * u * u * (p1y - p0.y) + 6f * u * t * (p2y - p1y) + 3f * t * t * (p3.y - p2y)
                val (tx, ty) = normVec(dx, dy)
                var w = p0.width + (p3.width - p0.width) * t.pow(0.85f)
                val gt = (i + t) / totalSegs
                if (limb.flare > 1f && gt < 0.14f) {
                    val f = 1f - gt / 0.14f
                    w *= 1f + (limb.flare - 1f) * (f * f)
                }
                samples += LimbSample(x, y, -ty, tx, w * 0.5f)
            }
        }
        return samples
    }

    fun generateCanopy(layout: TreeLayout): CanopyGeometry =
        CanopyGeometry(emptyList(), emptyList())

    /**
     * Decorative plain-green foliage leaves that dress every branch the way a printed
     * family-tree poster does: small paired leaves along both sides of each limb, plus a
     * tip leaf. Placement never touches a named card, the trunk, the header or the frame
     * and is fully deterministic (same layout -> same foliage).
     */
    fun foliageLeaves(layout: TreeLayout): List<AccentLeaf> {
        if (layout.cards.isEmpty()) return emptyList()
        val pb = layout.posterBounds
        val trunk = layout.trunkGeometry
        val minX = pb.left + 92f
        val maxX = pb.right - 92f
        val minY = pb.top + 286f
        val maxY = pb.bottom - 150f
        val trunkCx = trunk?.centerX ?: layout.crownX
        val trunkTopY = trunk?.topY ?: layout.crownY
        val trunkHalfMax = trunk?.let { maxOf(it.topWidth, it.bottomWidth) * 0.5f } ?: 60f

        val cards = layout.cards
        val cardX = FloatArray(cards.size) { cards[it].centerX }
        val cardY = FloatArray(cards.size) { cards[it].centerY }
        val cardR = FloatArray(cards.size) {
            val c = cards[it]
            maxOf(c.width, c.height) * 0.58f
        }

        fun blocked(x: Float, y: Float, leafH: Float): Boolean {
            if (x < minX || x > maxX || y < minY || y > maxY) return true
            if (y > trunkTopY - 26f && abs(x - trunkCx) < trunkHalfMax + leafH * 0.55f) return true
            for (i in cardX.indices) {
                val dx = x - cardX[i]
                val dy = y - cardY[i]
                val rr = cardR[i] + leafH * 0.44f
                if (dx * dx + dy * dy < rr * rr) return true
            }
            return false
        }

        val rnd = java.util.Random(0x5EEDC0DEL xor (cards.size * 31L) xor (layout.limbs.size * 7L))
        val out = ArrayList<AccentLeaf>()
        layout.limbs.forEachIndexed { idx, limb ->
            if (out.size >= 640) return@forEachIndexed
            if (limb.softRoot || limb.waypoints.size < 2) return@forEachIndexed
            val samples = sampleLimb(limb, stepsPerSeg = 12)
            if (samples.size < 4) return@forEachIndexed
            val sides = if (idx % 2 == 0) intArrayOf(1, -1) else intArrayOf(-1, 1)
            var k = 2
            while (k < samples.size - 1 && out.size < 640) {
                val s = samples[k]
                for (side in sides) {
                    if (out.size >= 640) break
                    val leafH = 44f + rnd.nextFloat() * 12f
                    val lateral = s.halfWidth + leafH * (0.34f + rnd.nextFloat() * 0.10f)
                    val dx = side * s.nx
                    val dy = side * s.ny
                    val lx = s.x + dx * lateral
                    val ly = s.y + dy * lateral
                    if (!blocked(lx, ly, leafH)) {
                        val tilt = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dy.toDouble())).toFloat()
                        out += AccentLeaf(
                            stemX = lx - dx * leafH * 0.42f,
                            stemY = ly - dy * leafH * 0.42f,
                            tiltDeg = tilt,
                            heightPx = leafH,
                            isOlive = rnd.nextFloat() < 0.28f,
                            opacity = 0.93f + rnd.nextFloat() * 0.07f,
                        )
                    }
                }
                k += 2
            }
            // Tip leaf that continues the direction of the limb end.
            val tip = samples.last()
            val prev = samples[(samples.size - 3).coerceAtLeast(0)]
            val tvx = tip.x - prev.x
            val tvy = tip.y - prev.y
            val tl = hypot(tvx, tvy).coerceAtLeast(0.001f)
            val ux = tvx / tl
            val uy = tvy / tl
            val leafH = 48f + rnd.nextFloat() * 10f
            val reach = leafH * 0.55f + tip.halfWidth
            val lx = tip.x + ux * reach
            val ly = tip.y + uy * reach
            if (!blocked(lx, ly, leafH)) {
                val tilt = Math.toDegrees(kotlin.math.atan2(ux.toDouble(), -uy.toDouble())).toFloat()
                out += AccentLeaf(
                    stemX = lx - ux * leafH * 0.42f,
                    stemY = ly - uy * leafH * 0.42f,
                    tiltDeg = tilt,
                    heightPx = leafH,
                    isOlive = rnd.nextFloat() < 0.28f,
                    opacity = 0.93f + rnd.nextFloat() * 0.07f,
                )
            }
        }
        return out
    }

    private data class Circle(val x: Float, val y: Float, val r: Float)
}
