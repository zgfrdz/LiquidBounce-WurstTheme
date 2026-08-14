package net.ccbluex.liquidbounce.features.module.modules.render

import net.ccbluex.liquidbounce.LiquidBounce
import net.ccbluex.liquidbounce.config.types.group.ToggleableValueGroup
import net.ccbluex.liquidbounce.event.EventManager
import net.ccbluex.liquidbounce.event.events.ClickGuiScaleChangeEvent
import net.ccbluex.liquidbounce.event.events.ClickGuiValueChangeEvent
import net.ccbluex.liquidbounce.features.module.ClientModule
import net.ccbluex.liquidbounce.features.module.ModuleCategories
import net.ccbluex.liquidbounce.integration.wurst.WurstClickGuiScreen
import net.ccbluex.liquidbounce.utils.client.inGame
import org.lwjgl.glfw.GLFW

object ModuleClickGui : ClientModule(
    "ClickGUI", ModuleCategories.RENDER, bind = GLFW.GLFW_KEY_RIGHT_SHIFT, disableActivation = true
) {
    override val running get() = true

    private val scale by float("Scale", 1f, 0.5f..2f).onChanged {
        EventManager.callEvent(ClickGuiScaleChangeEvent(it))
        EventManager.callEvent(ClickGuiValueChangeEvent(this))
    }

    object Snapping : ToggleableValueGroup(this, "Snapping", true) {
        private val gridSize by int("GridSize", 10, 1..100, "px")
    }

    init { tree(Snapping) }

    override fun onEnabled() {
        if (!LiquidBounce.isInitialized || !inGame) return
        mc.execute { mc.gui.setScreen(WurstClickGuiScreen()) }
        super.onEnabled()
    }
}
