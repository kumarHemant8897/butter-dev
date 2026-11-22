package com.yourcompany.musicsocial.data.music.datasource

/**
 * iTunes genre names (as found in a song's `primaryGenreName`) mapped to the genre id used by the
 * India chart feed (`in/rss/topsongs/genre=<id>`). Song lookups return only the name, so similar
 * songs need this table. Every id below was checked to return a non-empty India chart (Nov 2026).
 * A name that is missing simply means "no genre chart": the artist's songs are used instead.
 */
internal object ItunesGenres {
    private val idByName: Map<String, String> = mapOf(
        "Pop" to "14",
        "R&B/Soul" to "15",
        "Dance" to "17",
        "Hip-Hop/Rap" to "18",
        "Hip-Hop" to "18",
        "Rap" to "18",
        "Electronic" to "7",
        "Singer/Songwriter" to "10",
        "Latin" to "12",
        "Soundtrack" to "16",
        "Worldwide" to "19",
        "Alternative" to "20",
        "Rock" to "21",
        "Hard Rock" to "21",
        "K-Pop" to "51",
        "Country" to "6",
        "Jazz" to "11",
        "Classical" to "5",
        "Reggae" to "24",
        "J-Pop" to "27",
        "Metal" to "1153",
        "Lounge" to "1054",
        "Indie Rock" to "1004",
        "Ambient" to "1056",
        "Indie Pop" to "100020",
        "Indian Pop" to "1185",
        "Indian" to "1262",
        "Bollywood" to "1263",
        "Tamil" to "1264",
        "Telugu" to "1265",
        "Regional Indian" to "1266",
        "Devotional & Spiritual" to "1267",
        "Sufi" to "1268",
        "Indian Classical" to "1269",
        "Ghazals" to "1278",
        "Indian Folk" to "1279",
        "Malayalam" to "100035",
        "Kannada" to "100036",
        "Marathi" to "100037",
        "Punjabi Pop" to "100033",
        "Punjabi" to "100045",
        "Bengali" to "100046",
    )

    fun idFor(genreName: String?): String? = genreName?.trim()?.let(idByName::get)

    /**
     * Genres left out when a mix is topped up from charts: they rarely match a mood mix
     * (a devotional song in "Gym", a ringtone in "Party").
     */
    val excludedFromMixes: Set<String> = setOf(
        "Devotional & Spiritual", "Children's Music", "Holiday", "Spoken Word", "Comedy", "Fitness & Workout", "Instrumental",
    )

    /**
     * Chart songs whose title marks a version or kind that does not fit a mood mix, even when the
     * genre does: devotional songs filed under Hip-Hop or Punjabi, instrumentals, ringtones.
     */
    private val offThemeTitle = Regex(
        "\\b(instrumental|karaoke|ringtone|stuti|aarti|aarati|bhajan|mantra|chalisa|kirtan|shabad|gurbani|takbeer|quran|azan|adhan|naat)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun fitsMix(title: String, genre: String?): Boolean = genre !in excludedFromMixes && !isOffTheme(title)

    fun isOffTheme(title: String): Boolean = offThemeTitle.containsMatchIn(title)
}
