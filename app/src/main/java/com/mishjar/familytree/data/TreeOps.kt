package com.mishjar.familytree.data

/**
 * Pure tree mutations. Every function returns a new immutable [FamilyTree].
 */
data class TrunkAncestorEntry(
    val personId: String? = null,
    val name: String,
)

object TreeOps {

    /**
     * Converts legacy string-only [FamilyTree.trunkAncestors] into real branchable [Person]
     * records ordered bottom-to-top in [FamilyTree.trunkPersonIds].
     */
    fun migrateLegacyTrunkAncestors(tree: FamilyTree): FamilyTree {
        if (tree.trunkAncestors.isEmpty()) return tree
        val legacyTopToBottom = tree.trunkAncestors.map { it.trim() }.filter { it.isNotEmpty() }
        if (legacyTopToBottom.isEmpty()) {
            return tree.copy(trunkAncestors = emptyList())
        }
        val root = displayRoot(tree) ?: return tree.copy(trunkAncestors = emptyList())

        val existingIds = tree.persons.map { it.id }.toMutableSet()
        fun nextId(seed: Int): String {
            var idx = seed
            while (true) {
                val candidate = "trunk-anc-$idx"
                if (existingIds.add(candidate)) return candidate
                idx++
            }
        }

        // legacyTopToBottom[0] is the direct father of root; legacyTopToBottom.last() is oldest bottom ancestor.
        val bottomToTopNames = legacyTopToBottom.reversed()
        val created = ArrayList<Person>(bottomToTopNames.size)
        var prevId: String? = null
        bottomToTopNames.forEachIndexed { idx, ancName ->
            val pid = nextId(idx + 1)
            created += Person(
                id = pid,
                name = ancName,
                gender = Gender.MALE,
                fatherId = prevId,
            )
            prevId = pid
        }

        val directFatherId = created.last().id
        val createdIds = created.map { it.id }.toSet()
        val updatedExisting = tree.persons.map { p ->
            if (p.id == root.id && p.fatherId == null) p.copy(fatherId = directFatherId) else p
        }
        val trailingTrunkIds = tree.trunkPersonIds.filter {
            it != root.id && it !in createdIds && updatedExisting.any { p -> p.id == it }
        }
        val mergedTrunkIds = (created.map { it.id } + listOf(root.id) + trailingTrunkIds).distinct()

        return tree.copy(
            rootPersonId = created.first().id,
            trunkAncestors = emptyList(),
            trunkPersonIds = mergedTrunkIds,
            persons = updatedExisting + created,
        )
    }

    /**
     * Ordered bottom (oldest trunk ancestor) -> top (youngest trunk ancestor before branches)
     * forming the main vertical trunk spine. Always starts at [displayRoot].
     */
    fun trunkChain(tree: FamilyTree): List<Person> {
        val normalized = migrateLegacyTrunkAncestors(tree)
        if (normalized.persons.isEmpty()) return emptyList()
        val root = displayRoot(normalized) ?: return emptyList()
        val rawIds = normalized.trunkPersonIds.filter { normalized.person(it) != null }.distinct()
        if (rawIds.isEmpty()) return listOf(root)

        val chain = mutableListOf<Person>()
        val seen = mutableSetOf<String>()

        if (root.id in rawIds) {
            val startIdx = rawIds.indexOf(root.id)
            chain += root
            seen += root.id
            for (i in (startIdx + 1) until rawIds.size) {
                val cand = normalized.person(rawIds[i]) ?: continue
                if (!seen.add(cand.id)) continue
                val prevId = chain.last().id
                if (cand.fatherId == prevId || cand.motherId == prevId) {
                    chain += cand
                }
            }
        } else {
            // Walk up from first recorded trunk person to displayRoot so newly added ancestors attach at bottom
            val firstRecorded = normalized.person(rawIds.first())
            val prefix = mutableListOf<Person>()
            var cursor = firstRecorded
            val climbSeen = mutableSetOf<String>()
            while (cursor != null && cursor.id != root.id && climbSeen.add(cursor.id)) {
                val parent = normalized.person(cursor.fatherId) ?: normalized.person(cursor.motherId) ?: break
                prefix += parent
                cursor = parent
            }
            prefix.reversed().forEach { p ->
                if (seen.add(p.id)) chain += p
            }
            if (seen.isEmpty() && seen.add(root.id)) {
                chain += root
            }
            rawIds.forEach { pid ->
                val cand = normalized.person(pid) ?: return@forEach
                if (seen.add(cand.id)) {
                    val prevId = chain.lastOrNull()?.id
                    if (prevId == null || cand.fatherId == prevId || cand.motherId == prevId) {
                        chain += cand
                    }
                }
            }
        }

        return if (chain.isEmpty()) listOf(root) else chain
    }

    fun childrenOf(tree: FamilyTree, personId: String): List<Person> =
        tree.childrenOf(personId)
            .sortedWith(compareBy({ it.birthYear ?: Int.MAX_VALUE }, { it.name }))

    fun spousesOf(tree: FamilyTree, personId: String): List<Person> =
        tree.linkedSpouseIds(personId).mapNotNull { tree.person(it) }.filter { it.id != personId }

    /**
     * The person at the top of the rendered tree. Climbs through the father/mother
     * chain (preferring the father) so newly added ancestors appear automatically.
     */
    fun displayRoot(tree: FamilyTree): Person? {
        if (tree.persons.isEmpty()) return null
        var current = tree.person(tree.rootPersonId)
            ?: tree.persons.firstOrNull { it.fatherId == null && it.motherId == null }
            ?: tree.persons.first()
        val seen = mutableSetOf<String>()
        while (true) {
            if (!seen.add(current.id)) break
            val next = tree.person(current.fatherId) ?: tree.person(current.motherId)
            if (next == null) break
            current = next
        }
        return current
    }

    fun isDescendant(tree: FamilyTree, ancestorId: String, candidateId: String): Boolean {
        if (ancestorId == candidateId) return true
        val seen = mutableSetOf<String>()
        val stack = ArrayDeque<String>()
        stack.add(candidateId)
        // Walk upwards through parents (at most two per person); if we reach the
        // ancestor then the candidate is one of its descendants.
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            if (!seen.add(id)) continue
            val person = tree.person(id) ?: continue
            if (person.id == ancestorId) return true
            person.fatherId?.let { stack.add(it) }
            person.motherId?.let { stack.add(it) }
        }
        return false
    }

    /** Persons that may legally become the father/mother of [person] (cycle-free). */
    fun eligibleParents(tree: FamilyTree, person: Person): List<Person> {
        val spouseSet = person.allSpouseIds.toSet()
        // Compute the descendant set once: checking every candidate separately
        // used to be quadratic (or worse) and froze the app on large trees.
        val descendants = tree.descendantIds(person.id)
        return tree.persons.filter { candidate ->
            candidate.id != person.id &&
                candidate.id !in spouseSet &&
                candidate.id !in descendants
        }.sortedWith(compareBy({ it.birthYear ?: Int.MAX_VALUE }, { it.name }))
    }

    /** Number of generations spanned by the whole forest (single linear pass). */
    fun generationCount(tree: FamilyTree): Int {
        if (tree.persons.isEmpty()) return 0
        val depth = HashMap<String, Int>(tree.persons.size)
        var maxDepth = 0
        val seeds = listOfNotNull(displayRoot(tree)) + tree.persons
        for (seed in seeds) {
            if (seed.id in depth) continue
            depth[seed.id] = 0
            val queue = ArrayDeque<Person>()
            queue.add(seed)
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst()
                val d = depth[p.id] ?: 0
                tree.childrenOf(p.id).forEach { child ->
                    if (child.id !in depth) {
                        depth[child.id] = d + 1
                        if (d + 1 > maxDepth) maxDepth = d + 1
                        queue.add(child)
                    }
                }
            }
        }
        return maxDepth + 1
    }

    private fun withAddedSpouse(person: Person, otherId: String): Person {
        val updatedIds = (person.allSpouseIds + otherId).distinct()
        return person.copy(
            spouseId = updatedIds.firstOrNull(),
            spouseIds = updatedIds,
        )
    }

    private fun withRemovedSpouse(person: Person, otherId: String): Person {
        val updatedIds = person.allSpouseIds.filter { it != otherId }
        return person.copy(
            spouseId = updatedIds.firstOrNull(),
            spouseIds = updatedIds,
        )
    }

    private fun linkIfBothFree(persons: List<Person>, firstId: String?, secondId: String?): List<Person> {
        if (firstId == null || secondId == null || firstId == secondId) return persons
        val first = persons.firstOrNull { it.id == firstId } ?: return persons
        val second = persons.firstOrNull { it.id == secondId } ?: return persons
        if (secondId in first.allSpouseIds && firstId in second.allSpouseIds) return persons
        // Only auto-link if at least one parent isn't already linked elsewhere, preserving multiple wives cleanly
        val firstHasAny = first.allSpouseIds.isNotEmpty()
        val secondHasAny = second.allSpouseIds.isNotEmpty()
        if (firstHasAny && secondHasAny) return persons
        return persons.map {
            when (it.id) {
                firstId -> withAddedSpouse(it, secondId)
                secondId -> withAddedSpouse(it, firstId)
                else -> it
            }
        }
    }

    fun addPerson(tree: FamilyTree, person: Person): FamilyTree {
        if (tree.persons.any { it.id == person.id }) return tree
        val persons = tree.persons + person
        val newRoot = tree.rootPersonId ?: person.id
        val newTrunk = if (tree.trunkPersonIds.isEmpty() && tree.persons.isEmpty()) {
            listOf(person.id)
        } else {
            tree.trunkPersonIds
        }
        return tree.copy(
            persons = linkIfBothFree(persons, person.fatherId, person.motherId),
            rootPersonId = newRoot,
            trunkPersonIds = newTrunk,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun updatePerson(tree: FamilyTree, person: Person): FamilyTree {
        if (tree.persons.none { it.id == person.id }) return tree
        val persons = tree.persons.map { if (it.id == person.id) person else it }
        return tree.copy(
            persons = linkIfBothFree(persons, person.fatherId, person.motherId),
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun deletePerson(tree: FamilyTree, personId: String): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        if (norm.persons.none { it.id == personId }) return norm
        val currentTrunk = trunkChain(norm).map { it.id }
        val trunkIdx = currentTrunk.indexOf(personId)
        val bridgeParentId = if (trunkIdx > 0 && trunkIdx < currentTrunk.lastIndex) currentTrunk[trunkIdx - 1] else null
        val bridgeChildId = if (trunkIdx >= 0 && trunkIdx < currentTrunk.lastIndex) currentTrunk[trunkIdx + 1] else null

        val remaining = norm.persons
            .filterNot { it.id == personId }
            .map { p ->
                var updated = if (personId in p.allSpouseIds) withRemovedSpouse(p, personId) else p
                if (updated.fatherId == personId) {
                    updated = updated.copy(fatherId = if (updated.id == bridgeChildId) bridgeParentId else null)
                }
                if (updated.motherId == personId) updated = updated.copy(motherId = null)
                updated
            }
        val remainingTrunkIds = norm.trunkPersonIds.filter { it != personId && remaining.any { p -> p.id == it } }
        val newRoot = if (norm.rootPersonId == personId || norm.rootPersonId == null) {
            remainingTrunkIds.firstOrNull()
                ?: remaining.firstOrNull { it.fatherId == null && it.motherId == null }?.id
                ?: remaining.firstOrNull()?.id
        } else {
            norm.rootPersonId
        }
        return norm.copy(
            persons = remaining,
            rootPersonId = newRoot,
            trunkPersonIds = remainingTrunkIds,
            nodeTransforms = norm.nodeTransforms - personId,
            nodeStyles = norm.nodeStyles - personId,
            groups = norm.groups.mapNotNull { g ->
                val members = g.memberIds.filter { it != personId }
                if (members.size >= 2) g.copy(memberIds = members) else null
            },
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun addChild(
        tree: FamilyTree,
        parent: Person,
        child: Person,
        otherParentId: String? = null,
    ): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val spouses = spousesOf(norm, parent.id)
        val other = otherParentId?.let { oid -> norm.person(oid) }
            ?: if (spouses.size == 1) spouses.first() else null
        val fatherId = if (parent.gender == Gender.MALE) parent.id else other?.id
        val motherId = if (parent.gender == Gender.FEMALE) parent.id else other?.id
        return addPerson(norm, child.copy(fatherId = fatherId, motherId = motherId))
    }

    fun addChildren(
        tree: FamilyTree,
        parent: Person,
        children: List<Person>,
        otherParentId: String? = null,
    ): FamilyTree {
        var current = tree
        children.forEach { child ->
            val latestParent = current.person(parent.id) ?: parent
            current = addChild(current, latestParent, child, otherParentId)
        }
        return current
    }

    fun addSpouse(tree: FamilyTree, anchor: Person, spouse: Person): FamilyTree {
        val added = addPerson(tree, spouse.copy(spouseId = anchor.id, spouseIds = listOf(anchor.id)))
        return linkSpouse(added, anchor.id, spouse.id)
    }

    fun addParent(tree: FamilyTree, child: Person, parent: Person, role: Gender): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val currentChain = trunkChain(norm).map { it.id }
        val isOldestTrunk = currentChain.firstOrNull() == child.id
        val added = addPerson(norm, parent)
        val persons = added.persons.map {
            if (it.id == child.id) {
                if (role == Gender.MALE) it.copy(fatherId = parent.id) else it.copy(motherId = parent.id)
            } else {
                it
            }
        }
        val childAfter = persons.firstOrNull { it.id == child.id } ?: return added
        val newTrunkIds = if (role == Gender.MALE && isOldestTrunk) {
            (listOf(parent.id) + currentChain).distinct()
        } else {
            added.trunkPersonIds
        }
        val newRootId = if (role == Gender.MALE && isOldestTrunk) parent.id else added.rootPersonId
        return added.copy(
            persons = linkIfBothFree(persons, childAfter.fatherId, childAfter.motherId),
            trunkPersonIds = newTrunkIds,
            rootPersonId = newRootId,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun promoteToTrunk(tree: FamilyTree, personId: String): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val chain = trunkChain(norm)
        if (chain.isEmpty() || chain.any { it.id == personId }) return norm
        val topId = chain.last().id
        val climbed = mutableListOf<String>()
        var cursor = norm.person(personId)
        val guard = mutableSetOf<String>()
        while (cursor != null && cursor.id != topId && guard.add(cursor.id)) {
            climbed += cursor.id
            val nextId = cursor.fatherId ?: cursor.motherId ?: break
            cursor = norm.person(nextId)
        }
        if (cursor?.id != topId) return norm
        return norm.copy(
            trunkPersonIds = (chain.map { it.id } + climbed.reversed()).distinct(),
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun demoteFromTrunk(tree: FamilyTree, personId: String): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val chain = trunkChain(norm)
        val idx = chain.indexOfFirst { it.id == personId }
        if (idx <= 0) return norm
        return norm.copy(
            trunkPersonIds = chain.take(idx).map { it.id },
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun linkSpouse(tree: FamilyTree, firstId: String, secondId: String): FamilyTree {
        if (firstId == secondId) return tree
        tree.person(firstId) ?: return tree
        tree.person(secondId) ?: return tree
        val persons = tree.persons.map { p ->
            when (p.id) {
                firstId -> withAddedSpouse(p, secondId)
                secondId -> withAddedSpouse(p, firstId)
                else -> p
            }
        }
        return tree.copy(persons = persons, updatedAt = System.currentTimeMillis())
    }

    fun unlinkSpouse(tree: FamilyTree, personId: String, targetSpouseId: String? = null): FamilyTree {
        val person = tree.person(personId) ?: return tree
        val targetId = targetSpouseId ?: spousesOf(tree, personId).firstOrNull()?.id ?: return tree
        val persons = tree.persons.map { p ->
            when (p.id) {
                personId -> withRemovedSpouse(p, targetId)
                targetId -> withRemovedSpouse(p, personId)
                else -> p
            }
        }
        return tree.copy(persons = persons, updatedAt = System.currentTimeMillis())
    }

    fun renameTree(tree: FamilyTree, title: String, description: String): FamilyTree =
        tree.copy(
            title = title.trim(),
            description = description.trim(),
            updatedAt = System.currentTimeMillis(),
        )

    fun updateTrunkAncestors(tree: FamilyTree, ancestors: List<String>): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val chain = trunkChain(norm)
        val top = chain.lastOrNull() ?: return norm
        val cleaned = ancestors.map { it.trim() }.filter { it.isNotEmpty() }
        val existingBelowReversed = chain.dropLast(1).reversed()
        val lowerEntries = cleaned.mapIndexed { idx, ancName ->
            TrunkAncestorEntry(
                personId = existingBelowReversed.getOrNull(idx)?.id,
                name = ancName,
            )
        }
        return updateTrunkChain(
            tree = norm,
            entriesTopToBottom = listOf(TrunkAncestorEntry(personId = top.id, name = top.name)) + lowerEntries,
        )
    }

    fun updateTrunkChain(tree: FamilyTree, entriesTopToBottom: List<TrunkAncestorEntry>): FamilyTree {
        val norm = migrateLegacyTrunkAncestors(tree)
        val cleaned = entriesTopToBottom.map { it.copy(name = it.name.trim()) }.filter { it.name.isNotEmpty() }
        if (cleaned.isEmpty()) return norm

        val oldChainIds = trunkChain(norm).map { it.id }.toSet()
        val bottomToTop = cleaned.reversed()
        val existingIds = norm.persons.map { it.id }.toMutableSet()
        fun nextNewId(): String {
            var idx = 1
            while (true) {
                val cand = "trunk-anc-$idx"
                if (existingIds.add(cand)) return cand
                idx++
            }
        }

        val resolvedPairs = ArrayList<Pair<String, TrunkAncestorEntry>>(bottomToTop.size)
        val usedPersonIds = mutableSetOf<String>()
        bottomToTop.forEach { entry ->
            val pid = if (entry.personId != null && norm.person(entry.personId) != null && usedPersonIds.add(entry.personId)) {
                entry.personId
            } else {
                nextNewId().also { usedPersonIds.add(it) }
            }
            resolvedPairs += pid to entry
        }

        val newTrunkIds = resolvedPairs.map { it.first }
        val newTrunkIdSet = newTrunkIds.toSet()
        val removedOldIds = oldChainIds - newTrunkIdSet
        val fallbackAncestorId = newTrunkIds.first()

        // Update or keep existing non-removed persons (re-parenting any side children of removed trunk ancestors)
        val updatedExisting = norm.persons
            .filterNot { it.id in removedOldIds }
            .map { p ->
                var cur = p
                if (cur.fatherId in removedOldIds) cur = cur.copy(fatherId = fallbackAncestorId)
                if (cur.motherId in removedOldIds) cur = cur.copy(motherId = null)
                val updatedSpouses = cur.allSpouseIds.filterNot { it in removedOldIds }
                if (updatedSpouses != cur.allSpouseIds) {
                    cur = cur.copy(spouseId = updatedSpouses.firstOrNull(), spouseIds = updatedSpouses)
                }
                cur
            }
            .associateBy { it.id }
            .toMutableMap()

        var prevTrunkId: String? = null
        resolvedPairs.forEach { (pid, entry) ->
            val prevPerson = updatedExisting[pid]
            val updated = if (prevPerson != null) {
                prevPerson.copy(name = entry.name, fatherId = prevTrunkId)
            } else {
                Person(
                    id = pid,
                    name = entry.name,
                    gender = Gender.MALE,
                    fatherId = prevTrunkId,
                )
            }
            updatedExisting[pid] = updated
            prevTrunkId = pid
        }

        // Preserve original list order roughly while keeping all created persons
        val finalPersons = buildList {
            norm.persons.forEach { old ->
                updatedExisting.remove(old.id)?.let { add(it) }
            }
            updatedExisting.values.forEach { add(it) }
        }

        return norm.copy(
            persons = finalPersons,
            rootPersonId = newTrunkIds.first(),
            trunkAncestors = emptyList(),
            trunkPersonIds = newTrunkIds,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun updateDesignerInfo(
        tree: FamilyTree,
        designerName: String,
        designerTitle: String,
        signatureStrokes: List<SignatureStroke>,
    ): FamilyTree =
        tree.copy(
            designerName = designerName.trim(),
            designerTitle = designerTitle.trim(),
            designerSignatureStrokes = signatureStrokes,
            updatedAt = System.currentTimeMillis(),
        )

    /**
     * Returns a non-destructive view of [tree] used for rendering/exporting when
     * `hideFemales` is enabled, filtering female members without mutating stored data.
     */
    fun visibleTreeForLayout(tree: FamilyTree): FamilyTree {
        if (!tree.hideFemales) return tree
        val kept = tree.persons.filter { it.gender != Gender.FEMALE }
        if (kept.isEmpty()) {
            return tree.copy(
                persons = emptyList(),
                trunkPersonIds = emptyList(),
                rootPersonId = null,
            )
        }
        val remainingIds = kept.map { it.id }.toSet()
        val sanitized = kept.map { p ->
            val sp = p.allSpouseIds.filter { it in remainingIds }
            p.copy(
                fatherId = p.fatherId?.takeIf { it in remainingIds },
                motherId = p.motherId?.takeIf { it in remainingIds },
                spouseId = sp.firstOrNull(),
                spouseIds = sp,
            )
        }
        val newTrunkIds = tree.trunkPersonIds.filter { it in remainingIds }
        val newRootId = tree.rootPersonId?.takeIf { it in remainingIds }
            ?: newTrunkIds.firstOrNull()
            ?: sanitized.first().id
        return tree.copy(
            persons = sanitized,
            trunkPersonIds = newTrunkIds,
            rootPersonId = newRootId,
        )
    }
}
