package com.yourcompany.musicsocial.data.music.mapper

import com.yourcompany.musicsocial.core.database.entity.CachedArtist
import com.yourcompany.musicsocial.core.database.entity.CachedSongEntity
import com.yourcompany.musicsocial.core.domain.model.Artist
import com.yourcompany.musicsocial.core.domain.model.CatalogRef
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.data.music.datasource.MixSongDto
import com.yourcompany.musicsocial.data.music.datasource.SongDto

internal fun SongDto.toDomain(): Song = Song(
    id = id,
    title = title,
    artists = songArtists.sortedBy { it.position }.map { Artist(it.artist.id, it.artist.name, it.artist.imageUrl) },
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    previewUrl = previewUrl,
    externalUrl = externalUrl,
    catalogRef = catalogRefOf(catalogProvider, catalogExternalId),
    genre = genre,
)

internal fun CachedSongEntity.toDomain(): Song = Song(
    id = id,
    title = title,
    artists = artists.map { Artist(it.id, it.name, it.imageUrl) },
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    previewUrl = previewUrl,
    externalUrl = externalUrl,
    catalogRef = catalogRefOf(catalogProvider, catalogExternalId),
)

internal fun Song.toEntity(cachedAtEpochMs: Long): CachedSongEntity = CachedSongEntity(
    id = id,
    title = title,
    artists = artists.map { CachedArtist(it.id, it.name, it.imageUrl) },
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    // Never stored: preview audio may be streamed but not saved or cached, so the address is fetched fresh when played.
    previewUrl = null,
    externalUrl = externalUrl,
    catalogProvider = catalogRef?.provider,
    catalogExternalId = catalogRef?.externalId,
    cachedAtEpochMs = cachedAtEpochMs,
)

private fun catalogRefOf(provider: String?, externalId: String?): CatalogRef? =
    if (provider != null && externalId != null) CatalogRef(provider, externalId) else null

/**
 * A hand-picked mix song. Rows hold display data only; the player looks up the preview at play time.
 * The artist line is display text ("A & B"), so it becomes one display artist.
 */
internal fun MixSongDto.toSong(): Song = Song(
    id = songId,
    title = title,
    artists = listOf(Artist(id = "stored:$songId", name = artistNames, imageUrl = null)),
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    previewUrl = null,
    externalUrl = externalUrl,
    catalogRef = songId.substringBefore(':', "").takeIf { it.isNotEmpty() }?.let { CatalogRef(it, songId.substringAfter(':')) },
)
