package com.yourcompany.musicsocial.core.domain.model

/**
 * A song in the catalogue.
 *
 * Audio is not assumed to be hosted by us. A song points at a licensed catalogue entry through
 * [catalogRef], and playback uses [previewUrl] only when the provider permits previews.
 */
data class Song(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    val albumTitle: String?,
    val artworkUrl: String?,
    val durationMs: Long,
    val previewUrl: String?,
    val externalUrl: String?,
    val catalogRef: CatalogRef?,
    /** The catalogue's genre name, e.g. "Punjabi Pop". Null when unknown (songs stored in lists, older cache rows). */
    val genre: String? = null,
) {
    val artistNames: String get() = artists.joinToString(", ") { it.name }

    /** The whole song can be played, not only a preview. */
    val isFullLength: Boolean get() = catalogRef?.provider == CatalogRef.AUDIUS
}

/**
 * Songs like one that is playing: the current India chart of its genre, mixed with a few more by
 * the same artist. The catalogue has no recommendation data, so "similar" means same genre and artist.
 */
data class SimilarSongs(
    /** Genre the list is based on, or null when only the artist's songs were found. */
    val genre: String?,
    /** Lead artist name when some of their songs are included. */
    val artistName: String?,
    val songs: List<Song>,
)

/** A themed mix on Home ("Road trip", "Late night"). [artworkUrl] is the art of its first song. */
data class Mix(
    val id: String,
    val title: String,
    val tagline: String?,
    val artworkUrl: String?,
)

/** A mix with its songs: the hand-picked ones first, then current chart songs of matching genres. */
data class MixDetail(
    val mix: Mix,
    val songs: List<Song>,
)

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String?,
)

/** Reference into an external licensed catalogue, e.g. provider = "spotify", externalId = track id. */
data class CatalogRef(
    val provider: String,
    val externalId: String,
) {
    companion object {
        const val AUDIUS = "audius"
    }
}

/** An artist as shown on artist chips and artist pages. [imageUrl] is album art: the catalogue has no artist photos. */
data class ArtistProfile(
    val id: String,
    val name: String,
    val genre: String?,
    val imageUrl: String?,
)

/** An artist page: who they are and their songs, most popular first. */
data class ArtistDetail(
    val artist: ArtistProfile,
    val songs: List<Song>,
)

/** Genre charts the catalogue can provide. [id] is the provider's genre id. */
enum class ChartGenre(val id: String) {
    BOLLYWOOD("1263"),
    ;

    companion object {
        fun fromId(id: String?): ChartGenre? = entries.firstOrNull { it.id == id }
    }
}

data class Playlist(
    val id: String,
    val ownerId: String,
    val title: String,
    val description: String?,
    val coverUrl: String?,
    val isPublic: Boolean,
    val songCount: Int,
)

/** A playlist with its songs in the order they were added. */
data class PlaylistDetail(
    val playlist: Playlist,
    val songs: List<Song>,
)
