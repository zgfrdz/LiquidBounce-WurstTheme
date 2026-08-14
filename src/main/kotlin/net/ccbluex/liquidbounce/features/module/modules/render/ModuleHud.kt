package net.ccbluex.liquidbounce.features.module.modules.render

import net.ccbluex.liquidbounce.event.events.ScreenRenderEvent
import net.ccbluex.liquidbounce.event.handler
import net.ccbluex.liquidbounce.features.misc.HideAppearance.isDestructed
import net.ccbluex.liquidbounce.features.misc.HideAppearance.isHidingNow
import net.ccbluex.liquidbounce.features.module.ClientModule
import net.ccbluex.liquidbounce.features.module.ModuleCategories
import net.ccbluex.liquidbounce.features.module.ModuleManager
import net.ccbluex.liquidbounce.utils.client.inGame
import net.ccbluex.liquidbounce.utils.client.mc
import net.ccbluex.liquidbounce.utils.text.asPlainText

object ModuleHud : ClientModule("HUD", ModuleCategories.RENDER, state = true, hide = true) {
    override val running get() = enabled && !isDestructed

    @Suppress("unused")
    private val nativeHudRenderer = handler<ScreenRenderEvent> { event ->
        if (!running || isHidingNow || !inGame || mc.gui.screen() != null) return@handler
        val active = ModuleManager.getModules()
            .filter { it.enabled && it !== ModuleClickGui && !it.hidden }
            .sortedByDescending { mc.font.width(it.name) }
        var y = 4
        for (module in active) {
            val text = module.name.asPlainText()
            val w = mc.font.width(text)
            event.context.fill(3, y - 1, 7 + w, y + mc.font.lineHeight + 1, 0xAA101010.toInt())
            event.context.text(mc.font, text, 5, y, 0xFFFFFFFF.toInt(), true)
            y += mc.font.lineHeight + 2
            if (y > mc.window.guiScaledHeight - 4) break
        }
    }
}
