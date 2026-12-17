package com.mishjar.familytree

import com.mishjar.familytree.data.FamilyTree
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.Person
import com.mishjar.familytree.data.TreeStyle
import java.util.Random

/**
 * Deterministic large-family fixtures used by stress tests:
 * at least 500 people spread across at least 20 generations, with spouses,
 * multi-wife households, crowded sibling groups and optional multi-origin trunks.
 */
object StressLayoutFixture {

    private val maleNames = listOf(
        "محمد", "أحمد", "عبد الله", "خالد", "سعود", "فيصل", "ناصر", "سالم", "يوسف", "إبراهيم",
        "عمر", "عثمان", "علي", "حسن", "حسين", "طلال", "بندر", "ماجد", "راشد", "حمزة",
        "زياد", "وليد", "سامي", "فهد", "نايف", "بدر", "تركي", "منصور", "مشعل", "راكان",
    )
    private val femaleNames = listOf(
        "نورة", "سارة", "فاطمة", "مريم", "هند", "العنود", "منيرة", "لطيفة", "دانة", "ريم",
        "شهد", "جواهر", "حصة", "موضي", "عبير", "أمل", "غادة", "وفاء", "سميرة", "عائشة",
    )

    data class FamilySpec(
        val tree: FamilyTree,
        val maxGeneration: Int,
        val nonSpouseCount: Int,
        val spouseCount: Int,
    )

    /**
     * Builds a family with [generations] generations and at least [minPeople] people.
     * When [trunkCount] > 1, that many generations sit on the vertical trunk and every
     * trunk generation except the newest grows its own lateral branch.
     */
    fun build(
        generations: Int = 21,
        minPeople: Int = 520,
        style: TreeStyle = TreeStyle.MEADOW_SKY,
        trunkCount: Int = 1,
        seed: Long = 20261217L,
    ): FamilySpec {
        require(generations >= 2)
        val rng = Random(seed)
        val persons = mutableListOf<Person>()
        val fatherOf = mutableMapOf<String, String?>()
        val motherOf = mutableMapOf<String, String?>()
        val spouseIds = mutableMapOf<String, MutableList<String>>()
        val spouses = mutableSetOf<String>()
        val depthOf = mutableMapOf<String, Int>()
        var nextId = 0

        fun addPerson(
            depth: Int,
            gender: Gender,
            idPrefix: String = "p",
        ): String {
            val id = "$idPrefix${nextId++}"
            val nameList = if (gender == Gender.MALE) maleNames else femaleNames
            val name = nameList[(nextId + depth * 7) % nameList.size] + " " + id
            persons += Person(id = id, name = name, gender = gender)
            depthOf[id] = depth
            spouseIds[id] = mutableListOf()
            return id
        }

        fun marry(husbandId: String, wifeId: String) {
            spouseIds.getOrPut(husbandId) { mutableListOf() }.add(wifeId)
            spouseIds.getOrPut(wifeId) { mutableListOf() }.add(husbandId)
            spouses += wifeId
        }

        fun addWife(husbandId: String, depth: Int, force: Boolean = false): String {
            if (!force && rng.nextDouble() > 0.42) return ""
            val wifeId = addPerson(depth, Gender.FEMALE, idPrefix = "s")
            marry(husbandId, wifeId)
            return wifeId
        }

        // 1. Backbone: one lineage thread spanning every requested generation.
        var prevThread = ""
        var prevWife = ""
        val spine = mutableListOf<String>()
        for (d in 0 until generations) {
            val gid = addPerson(d, Gender.MALE)
            if (d > 0) {
                fatherOf[gid] = prevThread
                motherOf[gid] = prevWife.ifEmpty { null }
            }
            val wife = addWife(gid, d, force = true)
            spine += gid
            prevThread = gid
            prevWife = wife
        }

        // 2. Layered generations: distribute children so every generation is wide.
        val byDepth = Array(generations) { mutableListOf<String>() }
        depthOf.forEach { (id, d) -> if (id !in spouses) byDepth[d] += id }
        val childrenCount = mutableMapOf<String, Int>()
        fun childrenOfPerson(id: String): Int = childrenCount[id] ?: 0

        for (d in 0 until generations - 1) {
            val targetAtNext = ((minPeople * 0.88f) / generations).toInt().coerceAtLeast(6)
            val parents = byDepth[d].ifEmpty { byDepth[d - 1] }
            var cursor = 0
            var guard = 0
            while (byDepth[d + 1].size < targetAtNext && guard < targetAtNext * 8) {
                guard++
                val parent = parents[cursor % parents.size]
                cursor++
                val isSpineParent = parent == spine[d]
                // The spine parent already has the thread child.
                if (isSpineParent && childrenOfPerson(parent) >= 1) continue
                val gender = if (rng.nextDouble() < 0.78) Gender.MALE else Gender.FEMALE
                val child = addPerson(d + 1, gender)
                fatherOf[child] = parent
                motherOf[child] = spouseIds[parent]?.firstOrNull()
                childrenCount[parent] = childrenOfPerson(parent) + 1
                byDepth[d + 1] += child
                if (gender == Gender.MALE) addWife(child, d + 1)
            }
        }

        // 3. A handful of multi-wife households and orphans for realism.
        byDepth.forEach { level ->
            level.filter { it !in spouses && spouseIds[it]!!.size == 1 }
                .shuffled(rng)
                .take(2)
                .forEach { husband ->
                    addWife(husband, depthOf[husband] ?: 0, force = true)
                }
        }
        repeat(4) {
            val d = rng.nextInt(generations)
            addPerson(d, if (rng.nextBoolean()) Gender.MALE else Gender.FEMALE)
        }

        val finalized = persons.map { p ->
            val father = fatherOf[p.id]
            val mother = motherOf[p.id]
            val sp = spouseIds[p.id].orEmpty().distinct()
            p.copy(
                fatherId = father,
                motherId = mother,
                spouseId = sp.firstOrNull(),
                spouseIds = sp,
            )
        }
        val trunkIds = spine.take(trunkCount.coerceIn(1, generations))
        val tree = FamilyTree(
            title = "شجرة ضغط ${generations} جيلاً (${finalized.size} فرداً)",
            rootPersonId = spine.first(),
            trunkPersonIds = trunkIds,
            persons = finalized,
            style = style,
        )
        return FamilySpec(
            tree = tree,
            maxGeneration = generations,
            nonSpouseCount = byDepth.sumOf { it.size },
            spouseCount = finalized.size - byDepth.sumOf { it.size },
        )
    }
}
