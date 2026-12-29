package com.yourcompany.musicsocial.core.domain.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLinkTest {
    @Test
    fun `an invite opens the profile it names`() {
        assertEquals(AppLink.Profile("luna.waves"), AppLink.parse("butter://u/luna.waves"))
        assertEquals(AppLink.Profile("luna"), AppLink.parse("butter://u/Luna/"))
    }

    @Test
    fun `a reset link carries its code, or says it expired`() {
        assertEquals(AppLink.PasswordReset("ab-1"), AppLink.parse("butter://reset-password?code=ab-1"))
        assertEquals(AppLink.PasswordResetExpired, AppLink.parse("butter://reset-password?error=access_denied&error_code=otp_expired"))
    }

    @Test
    fun `anything else is ignored`() {
        listOf(null, "", "not a link %%", "https://u/luna", "butter://u/", "butter://u/a b", "butter://u/../x", "butter://other/x")
            .forEach { assertNull(it, AppLink.parse(it)) }
    }

    @Test
    fun `invite links need an https page`() {
        assertEquals("https://butter.example/i/?u=luna", InviteLinks("https://butter.example/i/").linkFor("luna"))
        assertNull(InviteLinks("").linkFor("luna"))
        assertNull(InviteLinks("http://butter.example").linkFor("luna"))
    }
}
