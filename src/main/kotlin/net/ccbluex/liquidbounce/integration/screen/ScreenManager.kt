package net.ccbluex.liquidbounce.integration.screen

import net.ccbluex.liquidbounce.event.EventListener
import net.ccbluex.liquidbounce.utils.client.mc
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen

/**
 * Native screen manager. LiquidBounce no longer replaces Minecraft screens with a web theme,
 * so this is only a minimal placeholder for legacy interop callers.
 */
object ScreenManager : EventListener {
    val screenAcknowledgement = ScreenAcknowledgement()
    val parent: Screen get() = mc.gui.screen() ?: TitleScreen()
    val screen: CustomScreen? get() = null

    @JvmStatic
    // Legacy interop helper kept for the Java mixins: the web/CEF client screens were removed,
    // so no screen is ever considered a "client screen" anymore.
    @Suppress("detekt:FunctionOnlyReturningConstant", "detekt:UnusedParameter")
    fun isClientScreen(screen: Screen?): Boolean = false
}
