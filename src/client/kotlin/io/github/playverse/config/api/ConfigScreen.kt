package io.github.playverse.config.api

import io.github.playverse.config.client.ConfigClient

/** The window with the settings of all mods. */
object ConfigScreen {

    /** Whether the window can be opened, which needs Universal Window. */
    @JvmStatic
    val isAvailable: Boolean get() = ConfigClient.hasWindows

    /**
     * Opens the window, or brings it to the front. Must be called on the client thread. Tells the player if it is not [available][isAvailable].
     *
     * @param modId the mod to show first, or null for the one that was shown last
     */
    @JvmStatic
    @JvmOverloads
    fun open(modId: String? = null) = ConfigClient.open(modId)
}
