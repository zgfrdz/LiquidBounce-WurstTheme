package net.ccbluex.liquidbounce.integration.screen

import com.google.common.base.Predicates
import com.mojang.realmsclient.RealmsMainScreen
import net.minecraft.client.gui.screens.DisconnectedScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.ccbluex.liquidbounce.utils.client.mc
import java.util.function.Predicate

enum class CustomScreenType(
    val routeName: String,
    private val recognizer: Predicate<Screen> = Predicates.alwaysFalse(),
    val isInGame: Boolean = false,
    private val open: Runnable = Runnable { }
) {
    HUD("hud", isInGame = true),
    CLICK_GUI("clickgui"),
    ALT_MANAGER("altmanager"),
    PROXY_MANAGER("proxymanager"),
    TITLE("title", { it is TitleScreen }, open = { mc.gui.setScreen(TitleScreen()) }),
    MULTIPLAYER(
        "multiplayer",
        { it is JoinMultiplayerScreen || it is SafetyScreen },
        open = { mc.gui.setScreen(JoinMultiplayerScreen(ScreenManager.parent)) }
    ),
    MULTIPLAYER_REALMS(
        "multiplayer_realms",
        { it is RealmsMainScreen },
        open = { mc.gui.setScreen(RealmsMainScreen(ScreenManager.parent)) }
    ),
    SINGLEPLAYER(
        "singleplayer",
        { it is SelectWorldScreen },
        open = { mc.gui.setScreen(SelectWorldScreen(ScreenManager.parent)) }
    ),
    CREATE_WORLD(
        "create_world",
        { it is CreateWorldScreen },
        open = { CreateWorldScreen.openFresh(mc) { mc.gui.setScreen(SelectWorldScreen(ScreenManager.parent)) } }
    ),
    OPTIONS(
        "options",
        { it is OptionsScreen },
        open = { mc.gui.setScreen(OptionsScreen(ScreenManager.parent, mc.options, mc.level != null)) }
    ),
    GAME_MENU("game_menu", { it is PauseScreen }),
    INVENTORY("inventory", { it is InventoryScreen || it is CreativeModeInventoryScreen }),
    CONTAINER("container", { it is ContainerScreen }),
    DISCONNECTED("disconnected", { it is DisconnectedScreen });

    fun open() = open.run()
    fun matches(screen: Screen) = recognizer.test(screen)

    companion object {
        fun byName(name: String) = entries.find { it.routeName.equals(name, true) }
        fun recognize(screen: Screen): CustomScreenType? = entries.find { it.matches(screen) }
    }
}
