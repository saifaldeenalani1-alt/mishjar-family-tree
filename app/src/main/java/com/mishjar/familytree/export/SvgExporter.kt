package com.mishjar.familytree.export

import com.mishjar.familytree.data.BackgroundStyle
import com.mishjar.familytree.data.BranchStyle
import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.FrameStyle
import com.mishjar.familytree.data.NodeShape
import com.mishjar.familytree.data.PosterMove
import com.mishjar.familytree.tree.CanopyFoliage
import com.mishjar.familytree.tree.LayoutTransformApplier
import com.mishjar.familytree.tree.LeafRole
import com.mishjar.familytree.tree.NodeVisualResolver
import com.mishjar.familytree.tree.OakLimb
import com.mishjar.familytree.tree.PersonCard
import com.mishjar.familytree.tree.TreeLayout
import com.mishjar.familytree.tree.shortArabicLeafName
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Kotlin vector SVG exporter for crisp, infinitely scalable Arabic family tree posters.
 * Supports all 7 node shapes, curved tapered Bezier branches, ornate borders, RTL calligraphy,
 * transparent backgrounds, and large print formats (including 70×100 cm & 100×70 cm) with zero clipping.
 */
object SvgExporter {

    private fun f(v: Float): String = String.format(Locale.US, "%.2f", v)

    private fun esc(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun buildSvg(
        tree: FamilyTree,
        layout: TreeLayout,
        paper: PaperSize? = null,
        landscape: Boolean = false,
    ): String {
        val style = tree.style
        val design = tree.design
        val bg = NodeVisualResolver.effectiveBackground(style, design)
        val frame = NodeVisualResolver.effectiveFrame(style, design)
        val fontCss = NodeVisualResolver.fontFamilyCss(design)
        val cb = LayoutTransformApplier.contentBounds(layout, pad = 42f)
        val vbW = max(1f, cb.width)
        val vbH = max(1f, cb.height)
        val widthAttr = if (paper != null) "${(if (landscape) paper.heightMm else paper.widthMm).toInt()}mm" else f(vbW)
        val heightAttr = if (paper != null) "${(if (landscape) paper.widthMm else paper.heightMm).toInt()}mm" else f(vbH)

        val sb = StringBuilder(max(16_384, layout.cards.size * 512))
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="${f(cb.left)} ${f(cb.top)} ${f(vbW)} ${f(vbH)}" width="$widthAttr" height="$heightAttr" direction="rtl">""").append('\n')

        // Definitions (gradients & soft shadow filter)
        sb.append("  <defs>\n")
        sb.append("""    <linearGradient id="bgMeadow" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#CDE5F3"/><stop offset="72%" stop-color="#EBF4D9"/><stop offset="100%" stop-color="#7CA454"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="bgParchment" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#FBF7EE"/><stop offset="100%" stop-color="#EFE2C6"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="bgIvory" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#FFFDF7"/><stop offset="55%" stop-color="#FBF3DF"/><stop offset="100%" stop-color="#F1E3C1"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="trunkGrad" x1="0" y1="0" x2="1" y2="0"><stop offset="0%" stop-color="#3A2717"/><stop offset="45%" stop-color="#7E5E3D"/><stop offset="100%" stop-color="#3A2717"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="goldGrad" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#FFF8DF"/><stop offset="55%" stop-color="#F3DFAF"/><stop offset="100%" stop-color="#DFC07D"/></linearGradient>""").append('\n')
        sb.append("""    <filter id="softShadow" x="-15%" y="-15%" width="130%" height="130%"><feDropShadow dx="1.5" dy="2.5" stdDeviation="2.5" flood-color="#1A1006" flood-opacity="0.22"/></filter>""").append('\n')
        sb.append("  </defs>\n")

        // Background (omitted when TRANSPARENT)
        if (bg != BackgroundStyle.TRANSPARENT) {
            val fillRef = when (bg) {
                BackgroundStyle.MEADOW_NATURAL -> "url(#bgMeadow)"
                BackgroundStyle.IVORY_GOLD -> "url(#bgIvory)"
                BackgroundStyle.CLEAN_WHITE -> "#FFFFFF"
                else -> "url(#bgParchment)"
            }
            sb.append("""  <rect x="${f(cb.left)}" y="${f(cb.top)}" width="${f(vbW)}" height="${f(vbH)}" fill="$fillRef"/>""").append('\n')
        }

        // Frame
        val pb = layout.posterBounds
        val fs = (pb.width / 1500f).coerceIn(1f, 1.85f)
        if (frame == FrameStyle.ISLAMIC_GOLD || frame == FrameStyle.CLASSIC_BORDER) {
            val p1 = 16f * fs
            val p2 = (if (frame == FrameStyle.ISLAMIC_GOLD) 40f else 26f) * fs
            sb.append("""  <rect x="${f(pb.left + p1)}" y="${f(pb.top + p1)}" width="${f(pb.width - 2f * p1)}" height="${f(pb.height - 2f * p1)}" fill="none" stroke="#835B18" stroke-width="${f(2.8f * fs)}"/>""").append('\n')
            sb.append("""  <rect x="${f(pb.left + p2)}" y="${f(pb.top + p2)}" width="${f(pb.width - 2f * p2)}" height="${f(pb.height - 2f * p2)}" fill="none" stroke="#C59B38" stroke-width="${f(1.4f * fs)}"/>""").append('\n')
        }

        // Title & Subtitle (honoring unified posterObjects transform & hidden state)
        val titleT = tree.effectivePosterObject(com.mishjar.familytree.tree.CanvasObjectGeometry.OBJECT_TITLE)
        if (!titleT.hidden) {
            val titleBase = com.mishjar.familytree.tree.CanvasObjectGeometry.baseBounds(
                com.mishjar.familytree.tree.CanvasObjectGeometry.OBJECT_TITLE, layout, tree,
            )
            val tx = pb.centerX
            val ty = 120f * fs
            val tCx = titleBase?.centerX ?: tx
            val tCy = titleBase?.centerY ?: ty
            val title = esc(tree.title.ifBlank { "شجرة العائلة" })
            sb.append("""  <g transform="translate(${f(tCx + titleT.dx)},${f(tCy + titleT.dy)}) rotate(${f(titleT.rotationDeg)}) scale(${f(titleT.scale)}) translate(${f(-tCx)},${f(-tCy)})">""").append('\n')
            sb.append("""    <text x="${f(tx)}" y="${f(ty)}" text-anchor="middle" dominant-baseline="central" font-family="$fontCss" font-size="${f(62f * fs)}" font-weight="700" fill="#2C1A0C" direction="rtl" unicode-bidi="embed">$title</text>""").append('\n')
            if (tree.description.isNotBlank()) {
                sb.append("""    <text x="${f(tx)}" y="${f(ty + 48f * fs)}" text-anchor="middle" dominant-baseline="central" font-family="$fontCss" font-size="${f(24f * fs)}" fill="#553C26" direction="rtl" unicode-bidi="embed">${esc(tree.description)}</text>""").append('\n')
            }
            sb.append("  </g>\n")
        }

        // Tree group offset
        val treeMove = tree.posterMoves["tree"] ?: PosterMove()
        sb.append("""  <g transform="translate(${f(treeMove.dx)},${f(treeMove.dy)})">""").append('\n')

        // Trunk silhouette
        layout.trunkGeometry?.let { trunk ->
            val topHW = trunk.topWidth * 0.5f
            val botHW = trunk.bottomWidth * 0.5f
            val cx = trunk.centerX
            val d = buildString {
                append("M ${f(cx - topHW)} ${f(trunk.topY)} ")
                append("Q ${f(cx)} ${f(trunk.topY - 24f)} ${f(cx + topHW)} ${f(trunk.topY)} ")
                append("L ${f(cx + botHW)} ${f(trunk.bottomY + 12f)} ")
                append("Q ${f(cx + botHW * 1.25f)} ${f(trunk.rootBaseY)} ${f(cx + botHW * 1.4f)} ${f(trunk.rootBaseY + 14f)} ")
                append("L ${f(cx - botHW * 1.4f)} ${f(trunk.rootBaseY + 14f)} ")
                append("Q ${f(cx - botHW * 1.25f)} ${f(trunk.rootBaseY)} ${f(cx - botHW)} ${f(trunk.bottomY + 12f)} Z")
            }
            sb.append("""    <path d="$d" fill="url(#trunkGrad)" stroke="#2B1C0E" stroke-width="1.2"/>""").append('\n')
        }

        // Curved branches
        val branchHex = NodeVisualResolver.toHex(NodeVisualResolver.resolveBranchColor(style, design))
        val isMinimal = design.branchStyle == BranchStyle.MINIMAL_CLEAN
        layout.limbs.forEach { limb ->
            appendLimbSvg(sb, limb, branchHex, isMinimal, design.branchStyle == BranchStyle.ORNATE_CURVED)
        }

        // Geometric connectors
        layout.geoPaths.forEach { gp ->
            if (gp.points.size >= 2) {
                val d = buildString {
                    gp.points.forEachIndexed { i, p ->
                        append(if (i == 0) "M " else "L ").append(f(p.x)).append(' ').append(f(p.y)).append(' ')
                    }
                }
                sb.append("""    <path d="$d" fill="none" stroke="${if (gp.isMainSpine) "#835B18" else "#5A3B1E"}" stroke-width="${f(gp.strokeWidth)}" stroke-linecap="round"/>""").append('\n')
            }
        }

        // Person nodes (sorted by zIndex, omitting hidden nodes)
        val shadowAttr = if (design.showShadows) """ filter="url(#softShadow)"""" else ""
        layout.cards.filter { !it.hidden }.sortedBy { it.zIndex }.forEach { card ->
            appendCardSvg(sb, card, tree, style, fontCss, shadowAttr)
        }

        // Trunk plaques (when using dynamic trunk)
        layout.trunkGeometry?.plaques?.forEach { pl ->
            val hw = pl.width * 0.5f
            val hh = pl.height * 0.5f
            sb.append("""    <rect x="${f(pl.cx - hw)}" y="${f(pl.cy - hh)}" width="${f(pl.width)}" height="${f(pl.height)}" rx="${f(hh * 0.4f)}" fill="url(#goldGrad)" stroke="#835B18" stroke-width="1.8"$shadowAttr/>""").append('\n')
            val label = esc(shortArabicLeafName(pl.person.name))
            sb.append("""    <text x="${f(pl.cx)}" y="${f(pl.cy)}" text-anchor="middle" dominant-baseline="central" font-family="$fontCss" font-size="${f(min(pl.height * 0.52f, 24f))}" font-weight="700" fill="#241408" direction="rtl" unicode-bidi="embed">$label</text>""").append('\n')
        }

        sb.append("  </g>\n")

        // Designer signature (honoring unified posterObjects transform & hidden state)
        val sigT = tree.effectivePosterObject(com.mishjar.familytree.tree.CanvasObjectGeometry.OBJECT_SIGNATURE)
        if (!sigT.hidden && (tree.designerName.isNotBlank() || tree.designerSignatureStrokes.isNotEmpty())) {
            val sigBase = com.mishjar.familytree.tree.CanvasObjectGeometry.baseBounds(
                com.mishjar.familytree.tree.CanvasObjectGeometry.OBJECT_SIGNATURE, layout, tree,
            )
            val sx = pb.left + 275f * fs
            val sy = pb.bottom - 245f * fs
            val sCx = sigBase?.centerX ?: sx
            val sCy = sigBase?.centerY ?: sy
            sb.append("""  <g transform="translate(${f(sCx + sigT.dx)},${f(sCy + sigT.dy)}) rotate(${f(sigT.rotationDeg)}) scale(${f(sigT.scale)}) translate(${f(-sCx)},${f(-sCy)})">""").append('\n')
            if (tree.designerTitle.isNotBlank()) {
                sb.append("""    <text x="${f(sx)}" y="${f(sy - 26f * fs)}" text-anchor="middle" font-family="$fontCss" font-size="${f(16f * fs)}" fill="#6B5338" direction="rtl" unicode-bidi="embed">${esc(tree.designerTitle)}</text>""").append('\n')
            }
            if (tree.designerName.isNotBlank()) {
                sb.append("""    <text x="${f(sx)}" y="${f(sy)}" text-anchor="middle" font-family="$fontCss" font-size="${f(22f * fs)}" font-weight="700" fill="#2C1A0C" direction="rtl" unicode-bidi="embed">${esc(tree.designerName)}</text>""").append('\n')
            }
            sb.append("  </g>\n")
        }

        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun appendLimbSvg(
        sb: StringBuilder,
        limb: OakLimb,
        branchHex: String,
        isMinimal: Boolean,
        isOrnate: Boolean,
    ) {
        val samples = CanopyFoliage.sampleLimb(limb, stepsPerSeg = 12)
        if (samples.size < 2) return
        if (isMinimal) {
            val d = buildString {
                samples.forEachIndexed { i, s ->
                    append(if (i == 0) "M " else "L ").append(f(s.x)).append(' ').append(f(s.y)).append(' ')
                }
            }
            val sw = (samples.first().halfWidth * 1.1f).coerceIn(1.8f, 8f)
            sb.append("""    <path d="$d" fill="none" stroke="$branchHex" stroke-width="${f(sw)}" stroke-linecap="round"/>""").append('\n')
            return
        }
        val d = buildString {
            samples.forEachIndexed { i, s ->
                append(if (i == 0) "M " else "L ")
                append(f(s.x + s.nx * s.halfWidth)).append(' ').append(f(s.y + s.ny * s.halfWidth)).append(' ')
            }
            for (i in samples.indices.reversed()) {
                val s = samples[i]
                append("L ").append(f(s.x - s.nx * s.halfWidth)).append(' ').append(f(s.y - s.ny * s.halfWidth)).append(' ')
            }
            append('Z')
        }
        sb.append("""    <path d="$d" fill="$branchHex" stroke="#2B1C0E" stroke-width="0.6"/>""").append('\n')
        if (isOrnate && samples.first().halfWidth >= 2.8f) {
            val mid = buildString {
                samples.forEachIndexed { i, s ->
                    append(if (i == 0) "M " else "L ").append(f(s.x)).append(' ').append(f(s.y)).append(' ')
                }
            }
            sb.append("""    <path d="$mid" fill="none" stroke="#D4AF5A" stroke-opacity="0.55" stroke-width="1.2"/>""").append('\n')
        }
    }

    private fun appendCardSvg(
        sb: StringBuilder,
        card: PersonCard,
        tree: FamilyTree,
        style: com.mishjar.familytree.data.TreeStyle,
        fontCss: String,
        shadowAttr: String,
    ) {
        if (card.role == LeafRole.TRUNK_FOUNDER && style.isOrganic) return
        val visual = NodeVisualResolver.resolveNode(card, style, tree)
        val fill = NodeVisualResolver.toHex(visual.fillColor)
        val stroke = NodeVisualResolver.toHex(visual.borderColor)
        val textCol = NodeVisualResolver.toHex(visual.textColor)
        val cx = card.centerX
        val cy = card.centerY
        val w = max(card.width, 64f * card.leafScale)
        val h = max(card.height * (if (visual.shape == NodeShape.LEAF) 0.96f else 0.64f), 38f * card.leafScale)
        val hw = w * 0.5f
        val hh = h * 0.5f
        val r = min(hw, hh)
        val rotDeg = ((card.tiltDegrees % 360f) + 540f) % 360f - 180f
        val textFlip = if (rotDeg > 90f || rotDeg < -90f) """ transform="rotate(180)"""" else ""

        sb.append("""    <g transform="translate(${f(cx)},${f(cy)}) rotate(${f(rotDeg)})"$shadowAttr>""").append('\n')
        when (visual.shape) {
            NodeShape.LEAF -> {
                val lp = "M 0 ${f(-hh)} C ${f(hw * 0.92f)} ${f(-hh * 0.42f)} ${f(hw)} ${f(hh * 0.45f)} 0 ${f(hh)} C ${f(-hw)} ${f(hh * 0.45f)} ${f(-hw * 0.92f)} ${f(-hh * 0.42f)} 0 ${f(-hh)} Z"
                sb.append("""      <path d="$lp" fill="$fill" stroke="$stroke" stroke-width="${f(visual.borderWidth * 0.7f)}"/>""").append('\n')
                sb.append("""      <line x1="0" y1="${f(-hh * 0.78f)}" x2="0" y2="${f(hh * 0.85f)}" stroke="$stroke" stroke-opacity="0.35" stroke-width="0.9"/>""").append('\n')
            }
            NodeShape.DECORATIVE_CIRCLE -> {
                sb.append("""      <circle cx="0" cy="0" r="${f(r)}" fill="$fill" stroke="$stroke" stroke-width="${f(visual.borderWidth)}"/>""").append('\n')
                sb.append("""      <circle cx="0" cy="0" r="${f(r - 4f)}" fill="none" stroke="#D4AF5A" stroke-width="0.9"/>""").append('\n')
            }
            NodeShape.OVAL -> {
                sb.append("""      <ellipse cx="0" cy="0" rx="${f(hw)}" ry="${f(hh)}" fill="$fill" stroke="$stroke" stroke-width="${f(visual.borderWidth)}"/>""").append('\n')
            }
            NodeShape.FLOWER -> {
                val pr = r * 0.42f
                val dist = r * 0.6f
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    sb.append("""      <circle cx="${f(cos(a).toFloat() * dist)}" cy="${f(sin(a).toFloat() * dist)}" r="${f(pr)}" fill="$fill" stroke="$stroke" stroke-width="0.8"/>""").append('\n')
                }
                sb.append("""      <circle cx="0" cy="0" r="${f(r * 0.66f)}" fill="$fill" stroke="#D4AF5A" stroke-width="1.2"/>""").append('\n')
            }
            NodeShape.GOLD_FRAME -> {
                sb.append("""      <rect x="${f(-hw)}" y="${f(-hh)}" width="${f(w)}" height="${f(h)}" rx="${f(r * 0.25f)}" fill="$fill" stroke="#8C6218" stroke-width="${f(visual.borderWidth + 1f)}"/>""").append('\n')
                sb.append("""      <rect x="${f(-hw + 4f)}" y="${f(-hh + 4f)}" width="${f(w - 8f)}" height="${f(h - 8f)}" rx="${f(max(2f, r * 0.18f))}" fill="none" stroke="#E5C468" stroke-width="1.0"/>""").append('\n')
            }
            else -> {
                sb.append("""      <rect x="${f(-hw)}" y="${f(-hh)}" width="${f(w)}" height="${f(h)}" rx="${f(r * 0.35f)}" fill="$fill" stroke="$stroke" stroke-width="${f(visual.borderWidth)}"/>""").append('\n')
            }
        }
        val label = esc(shortArabicLeafName(card.person.name))
        val fs = NodeVisualResolver.defaultCardTextSize(w, h, shortArabicLeafName(card.person.name)) * visual.textScale
        sb.append("""      <text x="0" y="0" text-anchor="middle" dominant-baseline="central" font-family="$fontCss" font-size="${f(fs)}" font-weight="700" fill="$textCol" direction="rtl" unicode-bidi="embed"$textFlip>$label</text>""").append('\n')
        if (visual.isDeceased) {
            sb.append("""      <circle cx="0" cy="${f(hh - 4f)}" r="2.8" fill="#5A4636"/>""").append('\n')
        }
        sb.append("    </g>\n")
    }
}
