package com.mishjar.familytree.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class Gender { MALE, FEMALE }

@Serializable
enum class TreeStyle {
    HERITAGE_GOLD,
    MEADOW_SKY,
    CLASSIC_PARCHMENT,
    INVERTED_PYRAMID,
    GEOMETRIC_TREE,
    RADIAL_RINGS;

    val isGeometric: Boolean
        get() = this == INVERTED_PYRAMID || this == GEOMETRIC_TREE
}

@Serializable
data class Person(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val gender: Gender,
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val occupation: String? = null,
    val notes: String? = null,
    val fatherId: String? = null,
    val motherId: String? = null,
    val spouseId: String? = null,
    val spouseIds: List<String> = emptyList(),
) {
    val isAlive: Boolean get() = deathYear == null

    val allSpouseIds: List<String> by lazy {
        buildList {
            spouseId?.let { add(it) }
            spouseIds.forEach { if (it !in this) add(it) }
        }
    }
}

@Serializable
data class SignatureStroke(
    val points: List<Float> = emptyList(),
)

/** User drag offset (in poster pixels) for one movable poster element. */
@Serializable
data class PosterMove(
    val dx: Float = 0f,
    val dy: Float = 0f,
)

@Serializable
data class FamilyTree(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val rootPersonId: String? = null,
    val trunkAncestors: List<String> = emptyList(),
    val trunkPersonIds: List<String> = emptyList(),
    val designerName: String = "",
    val designerTitle: String = "",
    val designerSignatureStrokes: List<SignatureStroke> = emptyList(),
    val persons: List<Person> = emptyList(),
    val style: TreeStyle = TreeStyle.MEADOW_SKY,
    val hideFemales: Boolean = false,
    /** Dragged positions of the main poster elements: title, verses, tree, signature. */
    val posterMoves: Map<String, PosterMove> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    // Lazy lookup indexes keep hot paths (layout, eligibility checks, trunk walking)
    // linear instead of repeatedly scanning the whole people list.
    private val index: FamilyIndex by lazy { FamilyIndex(persons) }

    fun person(id: String?): Person? = id?.let { index.byId[it] }

    fun childrenOf(personId: String): List<Person> = index.childrenByParent[personId].orEmpty()

    /** All ids of people this person can reach through the children relation (exclusive). */
    fun descendantIds(personId: String): Set<String> {
        val result = HashSet<String>()
        val stack = ArrayDeque<String>()
        stack.add(personId)
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            index.childrenByParent[id].orEmpty().forEach { child ->
                if (result.add(child.id)) stack.add(child.id)
            }
        }
        return result
    }

    /** Every spouse id linked in either direction, de-duplicated. */
    fun linkedSpouseIds(personId: String): List<String> = index.spousesById[personId].orEmpty()
}

private class FamilyIndex(persons: List<Person>) {
    val byId: Map<String, Person> = persons.associateBy { it.id }

    val childrenByParent: Map<String, List<Person>> = buildMap<String, MutableList<Person>> {
        persons.forEach { p ->
            p.fatherId?.let { getOrPut(it) { mutableListOf() } += p }
            p.motherId?.takeIf { it != p.fatherId }?.let { getOrPut(it) { mutableListOf() } += p }
        }
    }.mapValues { it.value.toList() }

    val spousesById: Map<String, List<String>> = buildMap<String, MutableSet<String>> {
        persons.forEach { p ->
            p.allSpouseIds.forEach { other ->
                if (other != p.id) {
                    getOrPut(p.id) { LinkedHashSet() }.add(other)
                    getOrPut(other) { LinkedHashSet() }.add(p.id)
                }
            }
        }
    }.mapValues { it.value.toList() }
}
