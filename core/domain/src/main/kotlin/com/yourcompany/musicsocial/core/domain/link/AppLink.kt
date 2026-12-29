package com.yourcompany.musicsocial.core.domain.link

import java.net.URI
import java.net.URLDecoder

/** A `butter://` address that opened the app. */
sealed interface AppLink {
    /** `butter://u/<username>`: an invite to someone's profile. */
    data class Profile(val username: String) : AppLink

    /** `butter://reset-password?code=...`: the link from the password reset email. */
    data class PasswordReset(val code: String) : AppLink

    /** The reset link was used already or is too old. */
    data object PasswordResetExpired : AppLink

    companion object {
        const val SCHEME = "butter"

        /** Must be in the Supabase project's list of allowed redirect URLs. */
        const val PASSWORD_RESET_URL = "$SCHEME://reset-password"

        private val USERNAME = Regex("[a-z0-9._]{3,30}")

        /** Null for anything unknown or malformed: any app or web page can send the app an address. */
        fun parse(address: String?): AppLink? {
            val uri = runCatching { URI(address.orEmpty()) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() != SCHEME) return null
            return when (uri.host) {
                "u" -> uri.path.orEmpty().trim('/').lowercase().takeIf(USERNAME::matches)?.let(::Profile)
                "reset-password" -> {
                    val code = parameters(uri.rawQuery)["code"]
                    if (code.isNullOrBlank()) PasswordResetExpired else PasswordReset(code)
                }
                else -> null
            }
        }

        private fun parameters(query: String?): Map<String, String> = query.orEmpty().split('&').mapNotNull { part ->
            val value = runCatching { URLDecoder.decode(part.substringAfter('=', ""), "UTF-8") }.getOrNull()
            value?.let { part.substringBefore('=') to it }
        }.toMap()
    }
}

/**
 * Builds invite links. Chat apps only make https addresses tappable, so an invite needs a small web
 * page that forwards to the app (web/invite/index.html). Without one [linkFor] returns null and the
 * invite names the username instead.
 */
class InviteLinks(webAddress: String) {
    private val base = webAddress.trim().trimEnd('/').takeIf { it.startsWith("https://") }

    fun linkFor(username: String): String? = base?.let { "$it/?u=$username" }
}

/** Address of the hosted privacy policy (web/privacy/index.html). [url] is null until one is configured. */
class PrivacyPolicy(webAddress: String) {
    val url: String? = webAddress.trim().takeIf { it.startsWith("https://") }
}
