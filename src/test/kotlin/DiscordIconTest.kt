package com.alananasss.kittytune

import androidx.compose.material.icons.Icons
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.ui.common.Discord
import com.alananasss.kittytune.ui.common.DiscordOff
import com.alananasss.kittytune.ui.profile.SettingsSubPage
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DiscordIconTest {

    @Test
    fun testDiscordIconVectorProperties() {
        val discord = Icons.Rounded.Discord
        assertNotNull(discord, "Discord icon vector must not be null")
        assertEquals("Discord", discord.name)
        assertEquals(24.dp, discord.defaultWidth)
        assertEquals(24.dp, discord.defaultHeight)
        assertEquals(24f, discord.viewportWidth)
        assertEquals(24f, discord.viewportHeight)
    }

    @Test
    fun testDiscordOffIconVectorProperties() {
        val discordOff = Icons.Rounded.DiscordOff
        assertNotNull(discordOff, "DiscordOff icon vector must not be null")
        assertEquals("DiscordOff", discordOff.name)
        assertEquals(24.dp, discordOff.defaultWidth)
        assertEquals(24.dp, discordOff.defaultHeight)
        assertEquals(24f, discordOff.viewportWidth)
        assertEquals(24f, discordOff.viewportHeight)
        assertEquals(2, discordOff.root.size)
        assertNotEquals(Icons.Rounded.Discord, discordOff)
        assertTrue(discordOff.root.size > Icons.Rounded.Discord.root.size)
    }

    @Test
    fun testSettingsSubPageUsesDiscordIcon() {
        assertEquals(
            Icons.Rounded.Discord,
            SettingsSubPage.SOURCES_DISCORD.icon,
            "SettingsSubPage.SOURCES_DISCORD should use Icons.Rounded.Discord instead of forum icon"
        )
    }
}
