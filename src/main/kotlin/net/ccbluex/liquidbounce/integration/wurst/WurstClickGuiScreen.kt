/*
 * LiquidBounce native Wurst-style GUI.
 * Based on the visual architecture of Wurst 7's GPL-3.0 ClickGUI:
 * category windows, compact title bars, native Minecraft font and widgets.
 */
package net.ccbluex.liquidbounce.integration.wurst

import net.ccbluex.liquidbounce.features.module.ClientModule
import net.ccbluex.liquidbounce.features.module.ModuleManager
import net.ccbluex.liquidbounce.utils.text.asPlainText
import net.ccbluex.liquidbounce.utils.client.mc
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent

@Suppress("detekt:TooManyFunctions", "detekt:CognitiveComplexMethod", "detekt:NestedBlockDepth", "detekt:ReturnCount")
class WurstClickGuiScreen : Screen("ClickGUI".asPlainText()) {
    private data class Window(
        val title: String,
        val modules: List<ClientModule>,
        var x: Int,
        var y: Int,
        var minimized: Boolean = false,
        // Fractional scroll is accumulated so smooth-scroll (trackpads) also works.
        var scroll: Double = 0.0,
    )

    private val windows = mutableListOf<Window>()
    private var dragging: Window? = null
    private var dragDx = 0
    private var dragDy = 0
    private var activeWindow: Window? = null

    private val accent = 0xFF55AA55.toInt()
    private val panel = 0xE51A1A1A.toInt()
    private val titleBar = 0xFF252525.toInt()
    private val rowOff = 0xFF303030.toInt()
    private val rowOn = 0xFF4A8F4A.toInt()

    private companion object {
        const val WINDOW_WIDTH = 145
        const val HEADER_HEIGHT = 18
        const val ROW_HEIGHT = 15
        const val VISIBLE_ROWS = 8
    }

    override fun init() {
        windows.clear()
        val grouped = ModuleManager.getModules()
            .filter { it.name != "ClickGUI" }
            .groupBy { it.category.tag }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        var x = 8
        var y = 8
        for ((category, modules) in grouped) {
            val sorted = modules.sortedBy { it.name.lowercase() }
            val w = WINDOW_WIDTH
            if (x + w > width - 8) {
                x = 8
                y += 170
            }
            windows += Window(category, sorted, x, y)
            x += w + 5
        }
    }

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        // Deliberately use vanilla menu background: no LiquidBounce theme, shader or web texture.
        extractMenuBackground(context)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(context, mouseX, mouseY, delta)
        for (window in windows) drawWindow(context, window, mouseX, mouseY)
    }

    private fun drawWindow(context: GuiGraphicsExtractor, window: Window, mouseX: Int, mouseY: Int) {
        val body = if (window.minimized) 0 else VISIBLE_ROWS * ROW_HEIGHT + 4
        val height = HEADER_HEIGHT + body
        context.fill(window.x + 2, window.y + 2, window.x + WINDOW_WIDTH + 2, window.y + height + 2, 0x66000000)
        context.fill(window.x, window.y, window.x + WINDOW_WIDTH, window.y + height, panel)
        context.fill(window.x, window.y, window.x + WINDOW_WIDTH, window.y + HEADER_HEIGHT, titleBar)
        context.fill(window.x, window.y + HEADER_HEIGHT - 1, window.x + WINDOW_WIDTH, window.y + HEADER_HEIGHT, accent)
        context.text(font, window.title.asPlainText(), window.x + 5, window.y + 5, 0xFFFFFFFF.toInt(), true)
        if (window.minimized) return

        // NOTE: scroll is a non-negative offset; must be used positively here so that
        // rendering and click hit-testing (mouseClicked) stay in sync.
        val start = window.scroll.toInt().coerceIn(0, maxOf(0, window.modules.size - VISIBLE_ROWS))
        val end = minOf(window.modules.size, start + VISIBLE_ROWS)
        for (i in start until end) {
            val module = window.modules[i]
            val rowY = window.y + HEADER_HEIGHT + 2 + (i - start) * ROW_HEIGHT
            val hovered = mouseX >= window.x + 2 && mouseX < window.x + WINDOW_WIDTH - 2 &&
                mouseY >= rowY && mouseY < rowY + 14
            val bg = if (module.enabled) rowOn else rowOff
            context.fill(
                window.x + 2, rowY, window.x + WINDOW_WIDTH - 2, rowY + 14,
                if (hovered) bg + 0x11111111 else bg
            )
            context.text(
                font, module.name.asPlainText(), window.x + 6, rowY + 3,
                if (module.enabled) 0xFFFFFFFF.toInt() else 0xFFD0D0D0.toInt(), false
            )
        }
        if (window.modules.size > VISIBLE_ROWS) {
            context.fill(
                window.x + WINDOW_WIDTH - 3, window.y + HEADER_HEIGHT + 2,
                window.x + WINDOW_WIDTH - 2, window.y + height - 2, 0xFF555555.toInt()
            )
            val track = height - HEADER_HEIGHT - 4
            val thumb = maxOf(10, track * VISIBLE_ROWS / window.modules.size)
            val ty = window.y + HEADER_HEIGHT + 2 +
                (track - thumb) * start / maxOf(1, window.modules.size - VISIBLE_ROWS)
            context.fill(window.x + WINDOW_WIDTH - 3, ty, window.x + WINDOW_WIDTH - 2, ty + thumb, accent)
        }
    }

    private fun windowHeight(window: Window): Int =
        HEADER_HEIGHT + if (window.minimized) 0 else VISIBLE_ROWS * ROW_HEIGHT + 4

    override fun mouseClicked(click: MouseButtonEvent, doubled: Boolean): Boolean {
        val mx = click.x().toInt(); val my = click.y().toInt(); val button = click.button()
        if (button != 0 && button != 1) return super.mouseClicked(click, doubled)
        for (window in windows.asReversed()) {
            if (mx < window.x || mx >= window.x + WINDOW_WIDTH || my < window.y) continue
            if (my >= window.y + windowHeight(window)) continue
            activeWindow = window
            if (my < window.y + HEADER_HEIGHT) {
                if (button == 0) {
                    if (mx >= window.x + WINDOW_WIDTH - 18) {
                        window.minimized = !window.minimized
                    } else {
                        dragging = window
                        dragDx = mx - window.x
                        dragDy = my - window.y
                    }
                }
                return true
            }
            if (!window.minimized) {
                // Only rows that are actually rendered are clickable, keeping the
                // displayed module and the toggled module identical even when scrolled.
                val visibleRow = (my - window.y - HEADER_HEIGHT - 2) / ROW_HEIGHT
                if (visibleRow in 0 until VISIBLE_ROWS) {
                    val row = visibleRow + window.scroll.toInt()
                    if (row in window.modules.indices) {
                        if (button == 0) {
                            window.modules[row].enabled = !window.modules[row].enabled
                        } else {
                            // Right-click opens the module's graphical parameter panel.
                            mc.gui.setScreen(WurstModuleSettingsScreen(window.modules[row], this))
                        }
                        return true
                    }
                }
            }
            return true
        }
        return super.mouseClicked(click, doubled)
    }

    override fun mouseReleased(click: MouseButtonEvent): Boolean {
        if (click.button() == 0) dragging = null
        return super.mouseReleased(click)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val mx = mouseX.toInt(); val my = mouseY.toInt()
        val window = windows.asReversed().firstOrNull { w ->
            !w.minimized && mx >= w.x && mx < w.x + WINDOW_WIDTH && my >= w.y && my < w.y + windowHeight(w)
        } ?: return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        val maxScroll = maxOf(0, window.modules.size - VISIBLE_ROWS).toDouble()
        // scrollY > 0 (scroll up) decreases the offset, scrollY < 0 (scroll down) increases it.
        window.scroll = (window.scroll - scrollY).coerceIn(0.0, maxScroll)
        return true
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        dragging?.let {
            it.x = (mouseX.toInt() - dragDx).coerceIn(0, maxOf(0, width - WINDOW_WIDTH))
            it.y = (mouseY.toInt() - dragDy).coerceIn(0, maxOf(0, height - 20))
        }
        super.mouseMoved(mouseX, mouseY)
    }

    override fun mouseDragged(click: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        dragging?.let {
            it.x = (click.x().toInt() - dragDx).coerceIn(0, maxOf(0, width - WINDOW_WIDTH))
            it.y = (click.y().toInt() - dragDy).coerceIn(0, maxOf(0, height - 20))
            return true
        }
        return super.mouseDragged(click, deltaX, deltaY)
    }

    override fun keyPressed(input: KeyEvent): Boolean {
        if (input.key() == 256) {
            onClose()
            return true
        }
        return super.keyPressed(input)
    }

    override fun onClose() {
        if (mc.gui.screen() === this) mc.gui.setScreen(null)
    }

    override fun shouldCloseOnEsc() = true
    override fun isPauseScreen() = false
}
