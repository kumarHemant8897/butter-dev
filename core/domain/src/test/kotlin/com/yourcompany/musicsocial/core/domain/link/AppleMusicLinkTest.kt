package com.yourcompany.musicsocial.core.domain.link

import com.yourcompany.musicsocial.core.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppleMusicLinkTest {

    @Test
    fun `links to Apple are offered`() {
        assertEquals("https://music.apple.com/in/album/x?i=1", song("https://music.apple.com/in/album/x?i=1").appleMusicUrl)
    }

    @Test
    fun `anything that does not lead to Apple is not`() {
        listOf(
            null, "", "http://music.apple.com/x", "https://notapple.com/x", "https://apple.com.evil.example/x",
            "https://music.apple.com@evil.example/x", "https://evil.example/music.apple.com", "javascript:alert(1)", "not a url",
        ).forEach { assertNull(it, song(it).appleMusicUrl) }
    }

    private fun song(url: String?) = Song("itunes:1", "Title", emptyList(), null, null, 0, null, url, null)
}
