package com.music.bitchord.data.discord

/**
 * Ariya's own Discord application, used by the desktop Rich Presence.
 *
 * Discord draws the application's registered name and icon in places the activity itself
 * cannot override, so this must be a portal entry for Ariya. It is supplied at build time
 * from `DISCORD_APPLICATION_ID`; an unset id leaves presence off instead of publishing
 * under another project's application.
 */
object DiscordApplication {
    val ID: String = System.getProperty("ariya.discord.applicationId")
        .orEmpty()
        .trim()

    val configured: Boolean get() = ID.isNotBlank()
}
