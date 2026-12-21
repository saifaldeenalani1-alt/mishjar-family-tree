package com.mishjar.familytree.data

import com.mishjar.familytree.tree.TreeLayout
import java.util.UUID

/**
 * Pure immutable mutations for canvas transforms, poster objects, branch controls,
 * lock/hide/z-order, grouping, alignment, distribution, and artistic design styling.
 * None of these functions ever modify genealogical links (`fatherId`, `motherId`, `spouseId`, `spouseIds`).
 */
object CanvasOps {

    const val MIN_SCALE = 0.45f
    const val MAX_SCALE = 2.6f

    fun normalizeDegrees(deg: Float): Float {
        var r = deg % 360f
        if (r > 180f) r -= 360f
        if (r < -180f) r += 360f
        return r
    }

    fun translateNodes(tree: FamilyTree, ids: Set<String>, dx: Float, dy: Float): FamilyTree {
        if (ids.isEmpty() || (dx == 0f && dy == 0f)) return tree
        val next = tree.nodeTransforms.toMutableMap()
        var changed = false
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(dx = cur.dx + dx, dy = cur.dy + dy)
            if (updated.isIdentity) next.remove(id) else next[id] = updated
            changed = true
        }
        return if (changed) tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis()) else tree
    }

    fun scaleNodes(tree: FamilyTree, ids: Set<String>, scaleFactor: Float): FamilyTree {
        if (ids.isEmpty() || scaleFactor == 1f || !scaleFactor.isFinite() || scaleFactor <= 0f) return tree
        val next = tree.nodeTransforms.toMutableMap()
        var changed = false
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(scale = (cur.scale * scaleFactor).coerceIn(MIN_SCALE, MAX_SCALE))
            if (updated.isIdentity) next.remove(id) else next[id] = updated
            changed = true
        }
        return if (changed) tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis()) else tree
    }

    fun rotateNodes(tree: FamilyTree, ids: Set<String>, deltaDeg: Float): FamilyTree {
        if (ids.isEmpty() || deltaDeg == 0f || !deltaDeg.isFinite()) return tree
        val next = tree.nodeTransforms.toMutableMap()
        var changed = false
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(rotationDeg = normalizeDegrees(cur.rotationDeg + deltaDeg))
            if (updated.isIdentity) next.remove(id) else next[id] = updated
            changed = true
        }
        return if (changed) tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis()) else tree
    }

    fun applyCombinedTransform(
        tree: FamilyTree,
        ids: Set<String>,
        dx: Float = 0f,
        dy: Float = 0f,
        scaleFactor: Float = 1f,
        deltaDeg: Float = 0f,
    ): FamilyTree {
        if (ids.isEmpty()) return tree
        if (dx == 0f && dy == 0f && scaleFactor == 1f && deltaDeg == 0f) return tree
        val next = tree.nodeTransforms.toMutableMap()
        var changed = false
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(
                dx = cur.dx + dx,
                dy = cur.dy + dy,
                scale = (cur.scale * scaleFactor).coerceIn(MIN_SCALE, MAX_SCALE),
                rotationDeg = normalizeDegrees(cur.rotationDeg + deltaDeg),
            )
            if (updated.isIdentity) next.remove(id) else next[id] = updated
            changed = true
        }
        return if (changed) tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis()) else tree
    }

    fun setNodeTransform(tree: FamilyTree, id: String, transform: NodeTransform): FamilyTree {
        val next = tree.nodeTransforms.toMutableMap()
        if (transform.isIdentity) next.remove(id) else next[id] = transform
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    fun setNodesLocked(tree: FamilyTree, ids: Set<String>, locked: Boolean): FamilyTree {
        if (ids.isEmpty()) return tree
        val next = tree.nodeTransforms.toMutableMap()
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            val updated = cur.copy(locked = locked)
            if (updated.isIdentity) next.remove(id) else next[id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    fun setNodesHidden(tree: FamilyTree, ids: Set<String>, hidden: Boolean): FamilyTree {
        if (ids.isEmpty()) return tree
        val next = tree.nodeTransforms.toMutableMap()
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            val updated = cur.copy(hidden = hidden)
            if (updated.isIdentity) next.remove(id) else next[id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    fun shiftNodesZ(tree: FamilyTree, ids: Set<String>, delta: Int): FamilyTree {
        if (ids.isEmpty() || delta == 0) return tree
        val next = tree.nodeTransforms.toMutableMap()
        ids.forEach { id ->
            val cur = next[id] ?: NodeTransform()
            val updated = cur.copy(zIndex = (cur.zIndex + delta).coerceIn(-50, 50))
            if (updated.isIdentity) next.remove(id) else next[id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    // ---- Unified Poster Object Operations ----

    fun applyPosterObjectTransform(
        tree: FamilyTree,
        key: String,
        dx: Float = 0f,
        dy: Float = 0f,
        scaleFactor: Float = 1f,
        deltaDeg: Float = 0f,
    ): FamilyTree {
        val cur = tree.effectivePosterObject(key)
        if (cur.locked) return tree
        if (dx == 0f && dy == 0f && scaleFactor == 1f && deltaDeg == 0f) return tree
        val updated = cur.copy(
            dx = cur.dx + dx,
            dy = cur.dy + dy,
            scale = (cur.scale * scaleFactor).coerceIn(MIN_SCALE, MAX_SCALE),
            rotationDeg = normalizeDegrees(cur.rotationDeg + deltaDeg),
        )
        val next = tree.posterObjects.toMutableMap()
        if (updated.isIdentity) next.remove(key) else next[key] = updated
        return tree.copy(posterObjects = next, updatedAt = System.currentTimeMillis())
    }

    fun setPosterObjectLocked(tree: FamilyTree, key: String, locked: Boolean): FamilyTree {
        val cur = tree.effectivePosterObject(key)
        val updated = cur.copy(locked = locked)
        val next = tree.posterObjects.toMutableMap()
        if (updated.isIdentity) next.remove(key) else next[key] = updated
        return tree.copy(posterObjects = next, updatedAt = System.currentTimeMillis())
    }

    fun setPosterObjectHidden(tree: FamilyTree, key: String, hidden: Boolean): FamilyTree {
        val cur = tree.effectivePosterObject(key)
        val updated = cur.copy(hidden = hidden)
        val next = tree.posterObjects.toMutableMap()
        if (updated.isIdentity) next.remove(key) else next[key] = updated
        return tree.copy(posterObjects = next, updatedAt = System.currentTimeMillis())
    }

    fun shiftPosterObjectZ(tree: FamilyTree, key: String, delta: Int): FamilyTree {
        val cur = tree.effectivePosterObject(key)
        val updated = cur.copy(zIndex = (cur.zIndex + delta).coerceIn(-50, 50))
        val next = tree.posterObjects.toMutableMap()
        if (updated.isIdentity) next.remove(key) else next[key] = updated
        return tree.copy(posterObjects = next, updatedAt = System.currentTimeMillis())
    }

    fun resetPosterObject(tree: FamilyTree, key: String): FamilyTree {
        val nextObj = tree.posterObjects - key
        val nextLegacy = tree.posterMoves - key
        return tree.copy(posterObjects = nextObj, posterMoves = nextLegacy, updatedAt = System.currentTimeMillis())
    }

    fun showAllHidden(tree: FamilyTree): FamilyTree {
        val nextNodes = tree.nodeTransforms.mapValues { (_, t) ->
            if (t.hidden) t.copy(hidden = false) else t
        }.filterValues { !it.isIdentity }
        val nextObjects = tree.posterObjects.mapValues { (_, t) ->
            if (t.hidden) t.copy(hidden = false) else t
        }.filterValues { !it.isIdentity }
        return tree.copy(nodeTransforms = nextNodes, posterObjects = nextObjects, updatedAt = System.currentTimeMillis())
    }

    fun hiddenCount(tree: FamilyTree): Int =
        tree.nodeTransforms.values.count { it.hidden } + tree.posterObjects.values.count { it.hidden }

    // ---- Manual Branch Curve Controls ----

    fun branchKey(parentId: String, childId: String): String = "$parentId->$childId"

    fun setBranchControl(tree: FamilyTree, parentId: String, childId: String, dx: Float, dy: Float): FamilyTree {
        val key = branchKey(parentId, childId)
        val next = tree.branchControls.toMutableMap()
        if (dx == 0f && dy == 0f) next.remove(key) else next[key] = PosterMove(dx, dy)
        return tree.copy(branchControls = next, updatedAt = System.currentTimeMillis())
    }

    fun resetBranchControl(tree: FamilyTree, parentId: String, childId: String): FamilyTree {
        val key = branchKey(parentId, childId)
        if (key !in tree.branchControls) return tree
        return tree.copy(branchControls = tree.branchControls - key, updatedAt = System.currentTimeMillis())
    }

    fun setCanvasAspect(tree: FamilyTree, aspect: CanvasAspectPreset): FamilyTree =
        tree.copy(canvasAspect = aspect, updatedAt = System.currentTimeMillis())

    // ---- Reset / Align / Distribute ----

    fun resetNodeTransforms(tree: FamilyTree, ids: Set<String>): FamilyTree {
        if (ids.isEmpty()) return tree
        val next = tree.nodeTransforms.toMutableMap()
        var changed = false
        ids.forEach { if (next.remove(it) != null) changed = true }
        return if (changed) tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis()) else tree
    }

    fun resetAllTransforms(tree: FamilyTree): FamilyTree {
        if (tree.nodeTransforms.isEmpty() && tree.posterMoves.isEmpty() &&
            tree.posterObjects.isEmpty() && tree.branchControls.isEmpty()
        ) return tree
        return tree.copy(
            nodeTransforms = emptyMap(),
            posterMoves = emptyMap(),
            posterObjects = emptyMap(),
            branchControls = emptyMap(),
            updatedAt = System.currentTimeMillis(),
        )
    }

    /** Aligns selected unlocked nodes along the same horizontal line (average centerY). */
    fun alignNodesHorizontal(tree: FamilyTree, layout: TreeLayout, ids: Set<String>): FamilyTree {
        val cards = ids.mapNotNull { layout.cardFor(it) }
        if (cards.size < 2) return tree
        val targetY = cards.sumOf { it.centerY.toDouble() }.toFloat() / cards.size
        val next = tree.nodeTransforms.toMutableMap()
        cards.forEach { c ->
            val cur = next[c.person.id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(dy = cur.dy + (targetY - c.centerY))
            if (updated.isIdentity) next.remove(c.person.id) else next[c.person.id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    /** Aligns selected unlocked nodes along the same vertical line (average centerX). */
    fun alignNodesVertical(tree: FamilyTree, layout: TreeLayout, ids: Set<String>): FamilyTree {
        val cards = ids.mapNotNull { layout.cardFor(it) }
        if (cards.size < 2) return tree
        val targetX = cards.sumOf { it.centerX.toDouble() }.toFloat() / cards.size
        val next = tree.nodeTransforms.toMutableMap()
        cards.forEach { c ->
            val cur = next[c.person.id] ?: NodeTransform()
            if (cur.locked) return@forEach
            val updated = cur.copy(dx = cur.dx + (targetX - c.centerX))
            if (updated.isIdentity) next.remove(c.person.id) else next[c.person.id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    /** Distributes 3+ selected nodes evenly horizontally between the leftmost and rightmost. */
    fun distributeNodesHorizontal(tree: FamilyTree, layout: TreeLayout, ids: Set<String>): FamilyTree {
        val cards = ids.mapNotNull { layout.cardFor(it) }.sortedBy { it.centerX }
        if (cards.size < 3) return tree
        val minX = cards.first().centerX
        val maxX = cards.last().centerX
        val step = (maxX - minX) / (cards.size - 1)
        val next = tree.nodeTransforms.toMutableMap()
        cards.forEachIndexed { idx, c ->
            val cur = next[c.person.id] ?: NodeTransform()
            if (cur.locked) return@forEachIndexed
            val targetX = minX + step * idx
            val updated = cur.copy(dx = cur.dx + (targetX - c.centerX))
            if (updated.isIdentity) next.remove(c.person.id) else next[c.person.id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    /** Distributes 3+ selected nodes evenly vertically between the topmost and bottommost. */
    fun distributeNodesVertical(tree: FamilyTree, layout: TreeLayout, ids: Set<String>): FamilyTree {
        val cards = ids.mapNotNull { layout.cardFor(it) }.sortedBy { it.centerY }
        if (cards.size < 3) return tree
        val minY = cards.first().centerY
        val maxY = cards.last().centerY
        val step = (maxY - minY) / (cards.size - 1)
        val next = tree.nodeTransforms.toMutableMap()
        cards.forEachIndexed { idx, c ->
            val cur = next[c.person.id] ?: NodeTransform()
            if (cur.locked) return@forEachIndexed
            val targetY = minY + step * idx
            val updated = cur.copy(dy = cur.dy + (targetY - c.centerY))
            if (updated.isIdentity) next.remove(c.person.id) else next[c.person.id] = updated
        }
        return tree.copy(nodeTransforms = next, updatedAt = System.currentTimeMillis())
    }

    fun createGroup(tree: FamilyTree, memberIds: Set<String>, name: String = ""): FamilyTree {
        val valid = memberIds.filter { tree.person(it) != null }.distinct()
        if (valid.size < 2) return tree
        val validSet = valid.toSet()
        val cleaned = tree.groups.mapNotNull { g ->
            val rem = g.memberIds.filter { it !in validSet }
            if (rem.size >= 2) g.copy(memberIds = rem) else null
        }
        val groupName = name.ifBlank { "مجموعة ${cleaned.size + 1}" }
        val newGroup = ElementGroup(
            id = UUID.randomUUID().toString(),
            name = groupName,
            memberIds = valid,
        )
        return tree.copy(groups = cleaned + newGroup, updatedAt = System.currentTimeMillis())
    }

    fun ungroup(tree: FamilyTree, groupId: String): FamilyTree {
        val next = tree.groups.filterNot { it.id == groupId }
        if (next.size == tree.groups.size) return tree
        return tree.copy(groups = next, updatedAt = System.currentTimeMillis())
    }

    fun groupContaining(tree: FamilyTree, personId: String): ElementGroup? =
        tree.groups.firstOrNull { personId in it.memberIds }

    /**
     * Returns all node ids belonging to the family branch rooted at [rootId]:
     * the person itself, all descendants, and their linked spouses (excluding trunk ancestors).
     */
    fun branchNodeIds(tree: FamilyTree, rootId: String): Set<String> {
        val trunkIds = TreeOps.trunkChain(tree).mapTo(HashSet()) { it.id }
        val result = LinkedHashSet<String>()
        result += rootId
        result += tree.descendantIds(rootId).filter { it !in trunkIds }
        val spouses = HashSet<String>()
        result.forEach { id ->
            tree.linkedSpouseIds(id).forEach { spId ->
                if (spId !in trunkIds) spouses += spId
            }
        }
        result += spouses
        return result
    }

    fun updateDesign(tree: FamilyTree, design: DesignConfig): FamilyTree =
        tree.copy(design = design, updatedAt = System.currentTimeMillis())

    fun applyTemplate(tree: FamilyTree, style: TreeStyle): FamilyTree =
        tree.copy(
            style = style,
            design = DesignPresets.forStyle(style),
            updatedAt = System.currentTimeMillis(),
        )

    fun updateNodeStyle(tree: FamilyTree, personId: String, override: NodeStyleOverride?): FamilyTree {
        val next = tree.nodeStyles.toMutableMap()
        if (override == null ||
            (override.shape == null && override.fillColor == null && override.borderColor == null &&
                override.borderWidth == null && override.textColor == null && override.textScale == null)
        ) {
            next.remove(personId)
        } else {
            next[personId] = override
        }
        return tree.copy(nodeStyles = next, updatedAt = System.currentTimeMillis())
    }

    fun updateNodesStyle(tree: FamilyTree, personIds: Set<String>, override: NodeStyleOverride?): FamilyTree {
        var cur = tree
        personIds.forEach { id ->
            cur = updateNodeStyle(cur, id, override)
        }
        return cur
    }
}
