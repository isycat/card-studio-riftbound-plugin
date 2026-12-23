package com.isycat.cardstudio.riftbound.model

/** The tags printed cards carry after their type: regions, then everything else (champions, kinds of unit). */
object Tags {
    /** The regions, which a type line lists before its other tags. */
    val REGIONS: List<String> =
        listOf(
            "Bandle City", "Bilgewater", "Demacia", "Freljord", "Ionia", "Ixtal",
            "Mount Targon", "Noxus", "Piltover", "Shadow Isles", "Shurima", "The Void",
            "Zaun",
        )

    /** Tags the official gallery gives cards that their type line doesn't print. */
    val UNPRINTED: Set<String> = setOf("Device")

    /** The tags printed cards use, regions first, then the rest from the most used. */
    val KNOWN: List<String> =
        REGIONS +
            listOf(
                "Yordle", "Dragon", "Poro", "Dog", "Fae", "Mech",
                "Pirate", "Spirit", "Cat", "Trifarian", "Ahri",
                "Bird", "Master Yi", "Sett", "Elite", "Kai'Sa", "Vi",
                "Akali", "Darius", "Irelia", "Jayce", "Rengar", "Shen",
                "Teemo", "Yasuo", "Ambessa", "Diana", "Draven", "Ekko",
                "Evelynn", "Ezreal", "Jinx", "Kha'Zix", "Leona", "Mel",
                "Nasus", "Ornn", "Renekton", "Riven", "Vex", "Viktor",
                "Zed", "Demon", "Fiora", "Ivern", "Jhin", "K'Sante",
                "Kennen", "LeBlanc", "Lee Sin", "Lillia", "Miss Fortune", "Poppy",
                "Pyke", "Sentinel", "Seraphine", "Volibear", "Azir", "Jarvan IV",
                "Jax", "Lucian", "Mordekaiser", "Orianna", "Rek'Sai", "Renata Glasc",
                "Rumble", "Sivir", "Ziggs", "Icathia", "Lux", "Spider",
                "Annie", "Aphelios", "Garen", "Recruit", "Yone", "Bard",
                "Soraka", "Vayne", "Gangplank", "Heimerdinger", "Illaoi", "Karma",
                "Kayle", "Kayn", "Morgana", "Sona", "Swain", "Akshan",
                "Anivia", "Ashe", "Blitzcrank", "Caitlyn", "Dr. Mundo", "Fizz",
                "Galio", "Graves", "Hwei", "Janna", "Karthus", "Katarina",
                "Kathkan", "Kog'Maw", "Lulu", "Malzahar", "Nami", "Neeko",
                "Nidalee", "Nilah", "Nocturne", "Qiyana", "Rell", "Syndra",
                "Taric", "Tryndamere", "Twisted Fate", "Udyr", "Warwick", "Xerath",
                "Xin Zhao", "Yuumi", "Zilean",
            )
}
