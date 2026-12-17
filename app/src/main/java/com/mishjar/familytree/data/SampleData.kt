package com.mishjar.familytree.data

object SampleData {

    fun heritageTree(): FamilyTree {
        fun p(
            id: String,
            name: String,
            gender: Gender,
            birth: Int? = null,
            death: Int? = null,
            occupation: String? = null,
            notes: String? = null,
            father: String? = null,
            mother: String? = null,
            spouse: String? = null,
        ) = Person(
            id = id,
            name = name,
            gender = gender,
            birthYear = birth,
            deathYear = death,
            occupation = occupation,
            notes = notes,
            fatherId = father,
            motherId = mother,
            spouseId = spouse,
        )

        val persons = listOf(
            // Real multi-generation branchable trunk spine (bottom oldest -> top)
            p("t1", "غامد", Gender.MALE, notes = "الجد الأكبر الجامع لآل غامد على جذع الشجرة."),
            p("t2", "راشد بن غامد", Gender.MALE, father = "t1"),
            p("t3", "محمد بن راشد الغامدي", Gender.MALE, father = "t2"),
            p("t4", "سعيد بن محمد الغامدي", Gender.MALE, father = "t3"),
            p(
                "p1", "عبد الله بن سعيد الغامدي", Gender.MALE, 1932, 2008, "مؤسس الفرع الرئيسي",
                "عُرف بحسن الضيافة والتجارة في سوق العطارين.",
                father = "t4", spouse = "p2",
            ),
            p("p2", "فاطمة بنت أحمد الزهراني", Gender.FEMALE, 1936, 2019, "ربة منزل", spouse = "p1"),

            // Side branches directly off lower trunk ancestors (multi-origin trunk branching)
            p("b1", "فهد بن سعيد الغامدي", Gender.MALE, 1935, 2012, "تاجر", father = "t4", spouse = "b2"),
            p("b2", "منيرة بنت علي الغامدي", Gender.FEMALE, 1940, 2016, "ربة منزل", spouse = "b1"),
            p("b3", "ماجد بن فهد الغامدي", Gender.MALE, 1968, null, "أستاذ", father = "b1", mother = "b2"),
            p("b4", "شهد بنت فهد الغامدي", Gender.FEMALE, 1972, null, "طبيبة", father = "b1", mother = "b2"),
            p("b5", "ناصر بن محمد الغامدي", Gender.MALE, 1915, 1995, "قاضٍ", father = "t3"),
            p("b6", "تركي بن ناصر الغامدي", Gender.MALE, 1948, null, "مهندس", father = "b5"),
            p("b7", "نوف بنت ناصر الغامدي", Gender.FEMALE, 1952, null, "معلمة", father = "b5"),

            p(
                "p3", "محمد بن عبد الله الغامدي", Gender.MALE, 1958, null, "مهندس",
                father = "p1", mother = "p2", spouse = "p4",
            ),
            p("p4", "عائشة بنت صالح القحطاني", Gender.FEMALE, 1962, null, "معلمة", spouse = "p3"),
            p(
                "p5", "خالد بن عبد الله الغامدي", Gender.MALE, 1961, 2020, "طبيب",
                father = "p1", mother = "p2", spouse = "p6",
            ),
            p("p6", "نورة بنت سعد العتيبي", Gender.FEMALE, 1965, null, "صيدلانية", spouse = "p5"),
            p(
                "p7", "سارة بنت عبد الله الغامدي", Gender.FEMALE, 1966, null, "أستاذة جامعية",
                father = "p1", mother = "p2", spouse = "p8",
            ),
            p("p8", "سعد بن ناصر الدوسري", Gender.MALE, 1964, null, "رجل أعمال", spouse = "p7"),
            p(
                "p9", "سلطان بن عبد الله الغامدي", Gender.MALE, 1970, null, "طيار",
                father = "p1", mother = "p2", spouse = "p10",
            ),
            p("p10", "هند بنت فيصل الشهري", Gender.FEMALE, 1973, null, "مصممة", spouse = "p9"),

            p(
                "p11", "يوسف بن محمد الغامدي", Gender.MALE, 1986, null, "رجل أعمال",
                father = "p3", mother = "p4", spouse = "p12",
            ),
            p("p12", "مريم بنت حسن العمري", Gender.FEMALE, 1988, null, "طبيبة", spouse = "p11"),
            p("p13", "هدى بنت محمد الغامدي", Gender.FEMALE, 1989, null, "محاسبة", father = "p3", mother = "p4"),
            p(
                "p14", "عمر بن محمد الغامدي", Gender.MALE, 1992, null, "مهندس برمجيات",
                father = "p3", mother = "p4", spouse = "p15",
            ),
            p("p15", "سلمى بنت ماجد الحربي", Gender.FEMALE, 1994, null, "معمارية", spouse = "p14"),
            p(
                "p16", "فيصل بن خالد الغامدي", Gender.MALE, 1990, null, "محامٍ",
                father = "p5", mother = "p6", spouse = "p17",
            ),
            p("p17", "ريم بنت عادل المالكي", Gender.FEMALE, 1993, null, "صحفية", spouse = "p16"),
            p("p18", "دانة بنت خالد الغامدي", Gender.FEMALE, 1995, null, "مصورة", father = "p5", mother = "p6"),
            p(
                "p19", "عبد العزيز بن سعد الدوسري", Gender.MALE, 1991, null, "مهندس",
                father = "p8", mother = "p7", spouse = "p20",
            ),
            p("p20", "لطيفة بنت فهد الشمري", Gender.FEMALE, 1993, null, "طبيبة أسنان", spouse = "p19"),
            p("p21", "لمى بنت سعد الدوسري", Gender.FEMALE, 1996, null, "طالبة", father = "p8", mother = "p7"),
            p("p22", "بدر بن سلطان الغامدي", Gender.MALE, 1997, null, "طالب هندسة", father = "p9", mother = "p10"),

            p("p23", "آدم بن يوسف الغامدي", Gender.MALE, 2013, father = "p11", mother = "p12"),
            p("p24", "لينا بنت يوسف الغامدي", Gender.FEMALE, 2016, father = "p11", mother = "p12"),
            p("p25", "زيد بن عمر الغامدي", Gender.MALE, 2020, father = "p14", mother = "p15"),
            p("p26", "تركي بن فيصل الغامدي", Gender.MALE, 2018, father = "p16", mother = "p17"),
            p("p27", "جود بنت عبد العزيز الدوسري", Gender.FEMALE, 2022, father = "p19", mother = "p20"),
        )

        return FamilyTree(
            id = "sample-heritage-family",
            title = "شجرة عائلة الغامدي",
            description = "تسلسل الأجداد على الجذع مع تفرع الأصول والفروع والأحفاد.",
            rootPersonId = "t1",
            trunkPersonIds = listOf("t1", "t2", "t3", "t4", "p1"),
            designerName = "مشجر العائلة",
            designerTitle = "تصميم وإعداد",
            persons = persons,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
    }
}
