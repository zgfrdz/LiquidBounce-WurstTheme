/*
 * LiquidBounce native module settings screen.
 *
 * Opened from the Wurst-style ClickGUI by right-clicking a module. Renders a
 * scrollable modal panel with graphical widgets (checkboxes, sliders, choice
 * lists, color editors, keybinds, text fields) for every value of the module,
 * using only the vanilla Minecraft font and GuiGraphicsExtractor pipelines.
 *
 * Interactions:
 *  - Left click a value row to change it.
 *  - Right click a value row to reset it to its default.
 *  - Scroll inside the panel to scroll the value list.
 *  - Esc / X button returns to the previous screen (the ClickGUI).
 */
package net.ccbluex.liquidbounce.integration.wurst

import com.mojang.blaze3d.platform.InputConstants
import net.ccbluex.liquidbounce.config.types.RangedValue
import net.ccbluex.liquidbounce.config.types.Value
import net.ccbluex.liquidbounce.config.types.ValueType
import net.ccbluex.liquidbounce.config.types.group.ModeValueGroup
import net.ccbluex.liquidbounce.config.types.group.ToggleableValueGroup
import net.ccbluex.liquidbounce.config.types.group.ValueGroup
import net.ccbluex.liquidbounce.config.types.list.ChoiceListValue
import net.ccbluex.liquidbounce.config.types.list.MultiChoiceListValue
import net.ccbluex.liquidbounce.config.types.list.Tagged
import net.ccbluex.liquidbounce.features.module.ClientModule
import net.ccbluex.liquidbounce.render.engine.type.Color4b
import net.ccbluex.liquidbounce.utils.client.mc
import net.ccbluex.liquidbounce.utils.input.InputBind
import net.ccbluex.liquidbounce.utils.text.asPlainText
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Suppress(
    "detekt:TooManyFunctions",
    "detekt:CognitiveComplexMethod",
    "detekt:LongMethod",
    "detekt:LargeClass",
    "detekt:NestedBlockDepth",
    "detekt:ReturnCount"
)
class WurstModuleSettingsScreen(
    private val module: ClientModule,
    private val parentScreen: Screen? = null,
) : Screen("${module.name} 参数设置".asPlainText()) {

    private enum class WidgetKind {
        GROUP_HEADER, TOGGLE_GROUP, BOOL, SLIDER, RANGE_SLIDER, CHOOSE, MULTI_CHOOSE,
        MODE, COLOR, BIND, KEY, TEXT, READ_ONLY
    }

    private class Entry(val value: Value<*>, val kind: WidgetKind, val indent: Int)

    private class SliderDrag(
        val value: Value<*>,
        val channel: Int?,
        val knobIndex: Int?,
        val railX0: Int,
        val railX1: Int
    )

    private val entries = mutableListOf<Entry>()
    private val expanded = mutableSetOf<Value<*>>()
    private var scroll = 0.0
    private var dragging: SliderDrag? = null
    private var listeningForBind: Value<*>? = null
    private var focusedText: Value<*>? = null

    private val accent = 0xFF55AA55.toInt()
    private val panel = 0xF21E1E1E.toInt()
    private val titleBar = 0xFF2B2B2B.toInt()
    private val rowBg = 0xFF303030.toInt()
    private val rowBgAlt = 0xFF2A2A2A.toInt()
    private val rowBgActive = 0xFF383838.toInt()
    private val groupBg = 0xFF262626.toInt()
    private val textColor = 0xFFFFFFFF.toInt()
    private val dimText = 0xFFB0B0B0.toInt()
    private val headerText = 0xFF9CCB9C.toInt()
    private val railBg = 0xFF181818.toInt()

    private val panelWidth = 236
    private val headerHeight = 20
    private val footerHeight = 13
    private val rowHeight = 18
    private val groupHeight = 16
    private val sliderHeight = 30
    private val optionHeight = 16
    private val colorSliderHeight = 26

    private var panelX = 0
    private var panelY = 0
    private var panelHeight = 0
    private var contentTop = 0
    private var contentBottom = 0
    private var contentHeight = 0
    private var contentTotal = 0

    init {
        rebuild()
    }

    private fun rebuild() {
        entries.clear()
        walk(module, 0)
    }

    private fun walk(group: ValueGroup, indent: Int) {
        for (value in group.inner) {
            if (group === module && value === module.enabledValue) {
                continue
            }

            when (value) {
                is ModeValueGroup<*> -> {
                    entries += Entry(value, WidgetKind.MODE, indent)
                    walk(value.activeMode, indent + 1)
                }
                is ToggleableValueGroup -> {
                    entries += Entry(value, WidgetKind.TOGGLE_GROUP, indent)
                    walk(value, indent + 1)
                }
                is ValueGroup -> {
                    entries += Entry(value, WidgetKind.GROUP_HEADER, indent)
                    walk(value, indent + 1)
                }
                else -> entries += Entry(value, classify(value), indent)
            }
        }
    }

    private fun classify(value: Value<*>): WidgetKind = when (value.valueType) {
        ValueType.BOOLEAN -> WidgetKind.BOOL
        ValueType.FLOAT, ValueType.INT -> if (value is RangedValue<*>) WidgetKind.SLIDER else WidgetKind.READ_ONLY
        ValueType.FLOAT_RANGE, ValueType.INT_RANGE -> if (value is RangedValue<*>) WidgetKind.RANGE_SLIDER else WidgetKind.READ_ONLY
        ValueType.CHOOSE -> WidgetKind.CHOOSE
        ValueType.CHOICE -> WidgetKind.MODE
        ValueType.MULTI_CHOOSE -> WidgetKind.MULTI_CHOOSE
        ValueType.COLOR -> WidgetKind.COLOR
        ValueType.BIND -> WidgetKind.BIND
        ValueType.KEY -> WidgetKind.KEY
        ValueType.TEXT -> if (value.get() is String) WidgetKind.TEXT else WidgetKind.READ_ONLY
        else -> if (value is RangedValue<*>) {
            if (value.get() is ClosedRange<*>) WidgetKind.RANGE_SLIDER else WidgetKind.SLIDER
        } else WidgetKind.READ_ONLY
    }

    // ---------------------------------------------------------------- layout

    private fun layoutPanel() {
        contentTotal = entries.sumOf { entryHeight(it) }
        contentHeight = minOf(contentTotal, (height - headerHeight - footerHeight - 24).coerceAtLeast(80))
        panelHeight = headerHeight + contentHeight + footerHeight
        panelX = (width - panelWidth) / 2
        panelY = (height - panelHeight) / 2
        contentTop = panelY + headerHeight
        contentBottom = contentTop + contentHeight
        scroll = scroll.coerceIn(0.0, maxOf(0, contentTotal - contentHeight).toDouble())
    }

    private fun entryHeight(entry: Entry): Int {
        val base = when (entry.kind) {
            WidgetKind.GROUP_HEADER -> groupHeight
            WidgetKind.SLIDER, WidgetKind.RANGE_SLIDER -> sliderHeight
            else -> rowHeight
        }
        val extra = if (entry.value in expanded) expandedHeight(entry) else 0
        return base + extra
    }

    private fun expandedHeight(entry: Entry): Int = when (entry.kind) {
        WidgetKind.CHOOSE, WidgetKind.MODE, WidgetKind.MULTI_CHOOSE -> choiceStrings(entry.value).size * optionHeight
        WidgetKind.COLOR -> 4 * colorSliderHeight
        else -> 0
    }

    private fun choiceStrings(value: Value<*>): List<String> = when (value) {
        is ChoiceListValue<*> -> value.getChoicesStrings().toList()
        is ModeValueGroup<*> -> value.getModeStrings().toList()
        is MultiChoiceListValue<*> -> value.choices.map { it.tag }
        else -> emptyList()
    }

    // ---------------------------------------------------------------- render

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractMenuBackground(context)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(context, mouseX, mouseY, delta)
        context.fill(0, 0, width, height, 0xA0000000.toInt())
        layoutPanel()
        drawPanel(context, mouseX, mouseY)
    }

    private fun drawPanel(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        // Drop shadow + panel background
        context.fill(panelX - 2, panelY - 2, panelX + panelWidth + 2, panelY + panelHeight + 2, 0x88000000.toInt())
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, panel)

        // Title bar
        context.fill(panelX, panelY, panelX + panelWidth, contentTop, titleBar)
        context.fill(panelX, contentTop - 1, panelX + panelWidth, contentTop, accent)
        context.text(
            font, "${module.name} 参数设置",
            panelX + 5, panelY + (headerHeight - font.lineHeight) / 2 + 1, textColor, true
        )

        // Close button
        val closeX = panelX + panelWidth - 18
        if (mouseX >= closeX && mouseX < panelX + panelWidth && mouseY >= panelY && mouseY < contentTop) {
            context.fill(closeX, panelY, panelX + panelWidth, contentTop, 0xFFB04040.toInt())
        }
        context.text(font, "X", closeX + 6, panelY + 3, textColor, false)

        // Footer hint
        context.fill(panelX, contentBottom, panelX + panelWidth, panelY + panelHeight, titleBar)
        context.text(
            font, "左键=修改  右键=恢复默认  滚轮=滚动  Esc=返回",
            panelX + 5, contentBottom + 2, dimText, false
        )

        // Scrollbar
        if (contentTotal > contentHeight) {
            val track = contentHeight - 2
            val thumb = maxOf(12, (track.toDouble() * contentHeight / contentTotal).toInt())
            val maxScroll = maxOf(1, contentTotal - contentHeight)
            val ty = contentTop + 1 + ((track - thumb).toDouble() * (scroll / maxScroll)).toInt()
            context.fill(panelX + panelWidth - 3, ty, panelX + panelWidth - 1, ty + thumb, 0xFF777777.toInt())
        }

        // Content (clipped to the scrollable area)
        context.enableScissor(panelX, contentTop, panelX + panelWidth, contentBottom)
        val contentW = panelWidth - 8
        var y = contentTop - scroll.toInt()
        for (entry in entries) {
            val h = entryHeight(entry)
            renderEntry(context, entry, panelX + 4, y, contentW, mouseX, mouseY)
            y += h
        }
        context.disableScissor()
    }

    private fun renderEntry(
        context: GuiGraphicsExtractor,
        entry: Entry,
        x: Int,
        y: Int,
        w: Int,
        mouseX: Int,
        mouseY: Int
    ) {
        val indent = entry.indent * 8
        when (entry.kind) {
            WidgetKind.GROUP_HEADER -> {
                context.fill(x, y, x + w, y + groupHeight, groupBg)
                context.fill(x, y + groupHeight - 1, x + w, y + groupHeight, accent)
                context.text(font, entry.value.name, x + 2 + indent, y + 4, headerText, false)
            }
            WidgetKind.TOGGLE_GROUP -> {
                val group = entry.value as ToggleableValueGroup
                drawCheckRow(context, group.name, group.enabled, x, y, indent, mouseX, mouseY)
            }
            WidgetKind.BOOL -> {
                val enabled = entry.value.get() as? Boolean == true
                drawCheckRow(context, entry.value.name, enabled, x, y, indent, mouseX, mouseY)
            }
            WidgetKind.SLIDER -> drawSliderRow(context, entry.value, x, y, w, indent)
            WidgetKind.RANGE_SLIDER -> drawRangeSliderRow(context, entry.value, x, y, w, indent)
            WidgetKind.CHOOSE, WidgetKind.MODE -> drawChoiceRow(context, entry, x, y, w, indent, mouseY, false)
            WidgetKind.MULTI_CHOOSE -> drawChoiceRow(context, entry, x, y, w, indent, mouseY, true)
            WidgetKind.COLOR -> drawColorRow(context, entry, x, y, w, indent)
            WidgetKind.BIND, WidgetKind.KEY -> drawBindRow(context, entry, x, y, w, indent)
            WidgetKind.TEXT -> drawTextRow(context, entry, x, y, w, indent)
            WidgetKind.READ_ONLY -> {
                context.text(font, entry.value.name, x + 2 + indent, y + 4, dimText, false)
                val valueText = currentDisplay(entry.value)
                context.text(font, valueText, x + w - font.width(valueText) - 2, y + 4, dimText, false)
            }
        }
    }

    private fun drawCheckRow(
        context: GuiGraphicsExtractor,
        name: String,
        enabled: Boolean,
        x: Int,
        y: Int,
        indent: Int,
        mouseX: Int,
        mouseY: Int
    ) {
        val boxX = x + 2 + indent
        val hovered = mouseX >= boxX && mouseX < boxX + 14 && mouseY >= y && mouseY < y + rowHeight
        context.fill(boxX, y + 2, boxX + 14, y + 16, if (hovered) 0xFF555555.toInt() else rowBg)
        if (enabled) {
            context.fill(boxX + 3, y + 5, boxX + 11, y + 13, accent)
        }
        context.text(font, name, boxX + 18, y + 4, textColor, false)
    }

    private fun drawSliderRow(context: GuiGraphicsExtractor, value: Value<*>, x: Int, y: Int, w: Int, indent: Int) {
        val valueText = sliderValueText(value)
        context.text(font, value.name, x + 2 + indent, y + 2, textColor, false)
        context.text(font, valueText, x + w - font.width(valueText) - 2, y + 2, accent, false)

        val railY0 = y + rowHeight - 2
        val railY1 = y + rowHeight + 4
        context.fill(x + 2, railY0, x + w - 2, railY1, railBg)
        val t = sliderNormalized(value)
        val knobX = x + 2 + ((w - 6) * t).toInt()
        context.fill(knobX, railY0, knobX + 4, railY1, accent)
    }

    private fun drawRangeSliderRow(context: GuiGraphicsExtractor, value: Value<*>, x: Int, y: Int, w: Int, indent: Int) {
        val valueText = formatRangeValue(value)
        context.text(font, value.name, x + 2 + indent, y + 2, textColor, false)
        context.text(font, valueText, x + w - font.width(valueText) - 2, y + 2, accent, false)

        val railY0 = y + rowHeight - 2
        val railY1 = y + rowHeight + 4
        context.fill(x + 2, railY0, x + w - 2, railY1, railBg)

        val (tMin, tMax) = rangeSliderNormalized(value)
        val railW = w - 6
        val knobMinX = x + 2 + (railW * tMin).toInt()
        val knobMaxX = x + 2 + (railW * tMax).toInt()

        // Highlight active span between knobs
        if (knobMaxX >= knobMinX) {
            context.fill(knobMinX, railY0 + 1, knobMaxX + 4, railY1 - 1, 0x6655AA55)
        }
        // Min & Max knobs
        context.fill(knobMinX, railY0, knobMinX + 4, railY1, accent)
        context.fill(knobMaxX, railY0, knobMaxX + 4, railY1, accent)
    }

    private fun drawChoiceRow(
        context: GuiGraphicsExtractor,
        entry: Entry,
        x: Int,
        y: Int,
        w: Int,
        indent: Int,
        mouseY: Int,
        multi: Boolean
    ) {
        val value = entry.value
        val isExpanded = value in expanded
        context.fill(x, y, x + w, y + rowHeight, if (isExpanded) rowBgActive else rowBg)

        val triX = x + 3 + indent
        if (isExpanded) {
            drawTriangleDown(context, triX, y + 6, dimText)
        } else {
            drawTriangleRight(context, triX, y + 6, dimText)
        }

        val textX = triX + 10
        context.text(font, value.name, textX, y + 4, textColor, false)

        val rightText = if (multi) multiCurrent(value) else currentDisplay(value)
        context.text(font, rightText, x + w - font.width(rightText) - 2, y + 4, accent, false)

        if (isExpanded) {
            val options = choiceStrings(value)
            for ((index, option) in options.withIndex()) {
                val optionY = y + rowHeight + index * optionHeight
                val hovered = mouseY >= optionY && mouseY < optionY + optionHeight
                val selected = optionSelected(value, option)
                context.fill(x, optionY, x + w, optionY + optionHeight, if (hovered) rowBgActive else rowBgAlt)
                if (multi) {
                    val checkX = x + 6 + indent + 12
                    context.fill(
                        checkX, optionY + 3, checkX + 10, optionY + 13,
                        if (selected) accent else 0xFF444444.toInt()
                    )
                    context.text(font, option, checkX + 14, optionY + 3, if (selected) textColor else dimText, false)
                } else {
                    context.text(
                        font, option, x + 8 + indent + 12, optionY + 3,
                        if (selected) textColor else dimText, false
                    )
                }
            }
        }
    }

    private fun drawColorRow(context: GuiGraphicsExtractor, entry: Entry, x: Int, y: Int, w: Int, indent: Int) {
        val value = entry.value
        val color = value.get() as? Color4b ?: Color4b.WHITE
        val isExpanded = value in expanded
        context.fill(x, y, x + w, y + rowHeight, if (isExpanded) rowBgActive else rowBg)

        val triX = x + 3 + indent
        if (isExpanded) {
            drawTriangleDown(context, triX, y + 6, dimText)
        } else {
            drawTriangleRight(context, triX, y + 6, dimText)
        }

        val textX = triX + 10
        context.text(font, value.name, textX, y + 4, textColor, false)

        val hex = colorHex(color)
        val swatchX = x + w - 40
        context.text(font, hex, swatchX - font.width(hex) - 4, y + 4, dimText, false)
        context.fill(swatchX, y + 3, swatchX + 18, y + 15, 0xFF000000.toInt())
        context.fill(swatchX + 1, y + 4, swatchX + 17, y + 14, color.argb)

        if (isExpanded) {
            for (channel in 0 until 4) {
                val channelY = y + rowHeight + channel * colorSliderHeight
                val label = COLOR_CHANNELS[channel]
                val channelValue = when (channel) {
                    0 -> color.r
                    1 -> color.g
                    2 -> color.b
                    else -> color.a
                }
                context.text(font, label, x + 6 + indent, channelY + 2, dimText, false)
                val railY0 = channelY + 16
                val railY1 = channelY + 24
                context.fill(x + 26, railY0, x + w - 2, railY1, railBg)
                val knobX = x + 26 + ((w - 28) * channelValue / 255.0).toInt()
                context.fill(knobX, railY0, knobX + 4, railY1, accent)
                val valueText = channelValue.toString()
                context.text(font, valueText, x + w - font.width(valueText) - 2, channelY + 2, accent, false)
            }
        }
    }

    private fun drawBindRow(context: GuiGraphicsExtractor, entry: Entry, x: Int, y: Int, w: Int, indent: Int) {
        val listening = listeningForBind === entry.value
        context.fill(x, y, x + w, y + rowHeight, if (listening) 0xFF3A5A3A.toInt() else rowBg)
        context.text(font, entry.value.name, x + 2 + indent, y + 4, textColor, false)

        val display = when {
            listening -> "按任意键..."
            entry.kind == WidgetKind.BIND -> (entry.value.get() as? InputBind)?.keyName ?: "None"
            else -> keyNameOf(entry.value.get() as? InputConstants.Key)
        }
        context.text(
            font, display, x + w - font.width(display) - 2, y + 4,
            if (listening) 0xFFFFD75F.toInt() else accent, false
        )
    }

    private fun drawTextRow(context: GuiGraphicsExtractor, entry: Entry, x: Int, y: Int, w: Int, indent: Int) {
        val focused = focusedText === entry.value
        val text = entry.value.get() as? String ?: ""
        context.fill(x, y, x + w, y + rowHeight, if (focused) rowBgActive else rowBg)
        context.text(font, entry.value.name, x + 2 + indent, y + 4, dimText, false)

        val fieldX = x + 2 + indent + 16
        val fieldW = w - (fieldX - x) - 2
        val shown = truncateToFit(text, fieldW)
        context.text(font, shown, fieldX, y + 4, if (focused) textColor else dimText, false)
        if (focused) {
            context.fill(fieldX + font.width(shown), y + 3, fieldX + font.width(shown) + 1, y + 15, textColor)
        }
    }

    private fun drawTriangleDown(context: GuiGraphicsExtractor, cx: Int, cy: Int, color: Int) {
        context.fill(cx, cy, cx + 7, cy + 1, color)
        context.fill(cx + 1, cy + 1, cx + 6, cy + 2, color)
        context.fill(cx + 2, cy + 2, cx + 5, cy + 3, color)
        context.fill(cx + 3, cy + 3, cx + 4, cy + 4, color)
    }

    private fun drawTriangleRight(context: GuiGraphicsExtractor, cx: Int, cy: Int, color: Int) {
        context.fill(cx, cy, cx + 1, cy + 7, color)
        context.fill(cx + 1, cy + 1, cx + 2, cy + 6, color)
        context.fill(cx + 2, cy + 2, cx + 3, cy + 5, color)
        context.fill(cx + 3, cy + 3, cx + 4, cy + 4, color)
    }

    // ---------------------------------------------------------------- input

    override fun mouseClicked(click: MouseButtonEvent, doubled: Boolean): Boolean {
        val mouseX = click.x().toInt()
        val mouseY = click.y().toInt()
        val button = click.button()
        layoutPanel()

        // While listening for a bind, any mouse button becomes the new bind.
        val listening = listeningForBind
        if (listening != null) {
            if (button == 0 || button == 1 || button == 2) {
                setBindKey(listening, InputConstants.Type.MOUSE.getOrCreate(button))
                listeningForBind = null
            }
            return true
        }

        // Close button
        if (button == 0 && mouseX >= panelX + panelWidth - 18 && mouseX < panelX + panelWidth &&
            mouseY >= panelY && mouseY < contentTop
        ) {
            onClose()
            return true
        }
        // Title bar (not the close button) consumes the click
        if (mouseY >= panelY && mouseY < contentTop) {
            return true
        }

        // Content area
        if (mouseX >= panelX && mouseX < panelX + panelWidth && mouseY >= contentTop && mouseY < contentBottom) {
            var y = contentTop - scroll.toInt()
            for (entry in entries) {
                val h = entryHeight(entry)
                if (mouseY >= y && mouseY < y + h) {
                    handleEntryClick(entry, panelX + 4, y, panelWidth - 8, mouseX, mouseY, button)
                    return true
                }
                y += h
            }
        }

        return super.mouseClicked(click, doubled)
    }

    private fun handleEntryClick(entry: Entry, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int, button: Int) {
        // Clicking anything that isn't the focused text field dismisses it.
        if (entry.kind != WidgetKind.TEXT) {
            focusedText = null
        }

        when (entry.kind) {
            WidgetKind.GROUP_HEADER -> Unit
            WidgetKind.TOGGLE_GROUP -> {
                val group = entry.value as ToggleableValueGroup
                if (button == 0) {
                    group.enabled = !group.enabled
                } else {
                    entry.value.restore()
                }
            }
            WidgetKind.BOOL -> {
                if (button == 0) {
                    @Suppress("UNCHECKED_CAST")
                    (entry.value as Value<Boolean>).set(!(entry.value.get() as Boolean))
                } else {
                    entry.value.restore()
                }
            }
            WidgetKind.SLIDER -> {
                if (button == 0 && mouseY >= y + rowHeight - 2) {
                    dragging = SliderDrag(entry.value, null, null, x + 2, x + w - 2)
                    updateSlider(dragging!!, mouseX)
                } else if (button == 1) {
                    entry.value.restore()
                }
            }
            WidgetKind.RANGE_SLIDER -> {
                if (button == 0 && mouseY >= y + rowHeight - 2) {
                    val (tMin, tMax) = rangeSliderNormalized(entry.value)
                    val railW = w - 6
                    val knobMinX = x + 2 + (railW * tMin).toInt()
                    val knobMaxX = x + 2 + (railW * tMax).toInt()
                    val distMin = kotlin.math.abs(mouseX - (knobMinX + 2))
                    val distMax = kotlin.math.abs(mouseX - (knobMaxX + 2))
                    val knobIndex = if (distMin <= distMax) 0 else 1
                    dragging = SliderDrag(entry.value, null, knobIndex, x + 2, x + w - 2)
                    updateSlider(dragging!!, mouseX)
                } else if (button == 1) {
                    entry.value.restore()
                }
            }
            WidgetKind.CHOOSE, WidgetKind.MODE -> {
                if (entry.value in expanded) {
                    val options = choiceStrings(entry.value)
                    val index = (mouseY - y - rowHeight) / optionHeight
                    if (index in options.indices && mouseY >= y + rowHeight) {
                        if (button == 0) {
                            when (val value = entry.value) {
                                is ChoiceListValue<*> -> value.setByString(options[index])
                                is ModeValueGroup<*> -> {
                                    value.setByString(options[index])
                                    rebuild()
                                }
                                else -> {}
                            }
                            expanded.remove(entry.value)
                        } else {
                            entry.value.restore()
                        }
                        return
                    }
                }
                if (mouseY >= y && mouseY < y + rowHeight) {
                    if (button == 0) {
                        toggleExpanded(entry.value)
                    } else {
                        entry.value.restore()
                    }
                }
            }
            WidgetKind.MULTI_CHOOSE -> {
                if (entry.value in expanded) {
                    val options = choiceStrings(entry.value)
                    val index = (mouseY - y - rowHeight) / optionHeight
                    if (index in options.indices && mouseY >= y + rowHeight) {
                        if (button == 0) {
                            val multi = entry.value as MultiChoiceListValue<*>
                            val tag = multi.choices.elementAt(index)
                            @Suppress("UNCHECKED_CAST")
                            (entry.value as MultiChoiceListValue<Tagged>).toggle(tag)
                        } else {
                            entry.value.restore()
                        }
                        return
                    }
                }
                if (mouseY >= y && mouseY < y + rowHeight) {
                    if (button == 0) {
                        toggleExpanded(entry.value)
                    } else {
                        entry.value.restore()
                    }
                }
            }
            WidgetKind.COLOR -> {
                if (entry.value in expanded) {
                    val index = (mouseY - y - rowHeight) / colorSliderHeight
                    if (index in 0..3 && mouseY >= y + rowHeight) {
                        if (button == 0) {
                            dragging = SliderDrag(entry.value, index, null, x + 26, x + w - 2)
                            updateSlider(dragging!!, mouseX)
                        } else {
                            entry.value.restore()
                        }
                        return
                    }
                }
                if (mouseY >= y && mouseY < y + rowHeight) {
                    if (button == 0) {
                        toggleExpanded(entry.value)
                    } else {
                        entry.value.restore()
                    }
                }
            }
            WidgetKind.BIND, WidgetKind.KEY -> {
                if (mouseY >= y && mouseY < y + rowHeight) {
                    if (button == 0) {
                        listeningForBind = if (listeningForBind === entry.value) null else entry.value
                        focusedText = null
                    } else if (button == 1) {
                        if (entry.kind == WidgetKind.BIND) {
                            clearBind(entry.value)
                        } else {
                            setKey(entry.value, InputConstants.UNKNOWN)
                        }
                    }
                }
            }
            WidgetKind.TEXT -> {
                if (mouseY >= y && mouseY < y + rowHeight) {
                    if (button == 0) {
                        focusedText = if (focusedText === entry.value) null else entry.value
                        listeningForBind = null
                    } else if (button == 1) {
                        entry.value.restore()
                    }
                }
            }
            WidgetKind.READ_ONLY -> Unit
        }
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        val drag = dragging
        if (drag != null) {
            updateSlider(drag, mouseX.toInt())
        }
        super.mouseMoved(mouseX, mouseY)
    }

    override fun mouseDragged(click: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val drag = dragging
        if (drag != null) {
            updateSlider(drag, click.x().toInt())
            return true
        }
        return super.mouseDragged(click, deltaX, deltaY)
    }

    override fun mouseReleased(click: MouseButtonEvent): Boolean {
        dragging = null
        return super.mouseReleased(click)
    }

    override fun mouseScrolled(
        mouseX: Double,
        mouseY: Double,
        horizontalAmount: Double,
        verticalAmount: Double
    ): Boolean {
        val mx = mouseX.toInt()
        val my = mouseY.toInt()
        if (mx >= panelX && mx < panelX + panelWidth && my >= contentTop && my < contentBottom) {
            layoutPanel()
            val maxScroll = maxOf(0, contentTotal - contentHeight).toDouble()
            scroll = (scroll - verticalAmount).coerceIn(0.0, maxScroll)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    override fun keyPressed(input: KeyEvent): Boolean {
        val key = input.key()
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            when {
                listeningForBind != null -> listeningForBind = null
                focusedText != null -> focusedText = null
                else -> onClose()
            }
            return true
        }

        val listening = listeningForBind
        if (listening != null) {
            if (!isModifierKey(key)) {
                setBindKey(listening, InputConstants.Type.KEYSYM.getOrCreate(key))
                listeningForBind = null
            }
            return true
        }

        val focused = focusedText
        if (focused != null) {
            when (key) {
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> focusedText = null
                GLFW.GLFW_KEY_BACKSPACE -> {
                    val text = focused.get() as? String ?: ""
                    @Suppress("UNCHECKED_CAST")
                    (focused as Value<String>).set(text.dropLast(1))
                }
                else -> Unit
            }
            return true
        }

        return super.keyPressed(input)
    }

    override fun charTyped(input: CharacterEvent): Boolean {
        val focused = focusedText
        if (focused != null && input.isAllowedChatCharacter()) {
            val text = focused.get() as? String ?: ""
            @Suppress("UNCHECKED_CAST")
            (focused as Value<String>).set(text + input.codepointAsString())
            return true
        }
        return super.charTyped(input)
    }

    override fun onClose() {
        if (mc.gui.screen() === this) {
            mc.gui.setScreen(parentScreen)
        }
    }

    override fun isPauseScreen() = false

    // ---------------------------------------------------------------- helpers

    private fun toggleExpanded(value: Value<*>) {
        if (value in expanded) expanded.remove(value) else expanded.add(value)
    }

    private fun getRangeBounds(value: Value<*>): Pair<Double, Double>? {
        if (value !is RangedValue<*>) return null
        val range = value.range
        val min = when (val start = range.start) {
            is Float -> start.toDouble()
            is Int -> start.toDouble()
            is Long -> start.toDouble()
            is Double -> start
            else -> return null
        }
        val max = when (val end = range.endInclusive) {
            is Float -> end.toDouble()
            is Int -> end.toDouble()
            is Long -> end.toDouble()
            is Double -> end
            else -> return null
        }
        return if (max > min) Pair(min, max) else null
    }

    private fun updateSlider(drag: SliderDrag, mouseX: Int) {
        val t = ((mouseX - drag.railX0).toDouble() / (drag.railX1 - drag.railX0).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        val value = drag.value

        if (drag.channel != null) {
            val color = value.get() as? Color4b ?: return
            val raw = (t * 255).roundToInt().coerceIn(0, 255)
            val newColor = when (drag.channel) {
                0 -> Color4b(raw, color.g, color.b, color.a)
                1 -> Color4b(color.r, raw, color.b, color.a)
                2 -> Color4b(color.r, color.g, raw, color.a)
                3 -> Color4b(color.r, color.g, color.b, raw)
                else -> return
            }
            @Suppress("UNCHECKED_CAST")
            (value as Value<Color4b>).set(newColor)
            return
        }

        if (value !is RangedValue<*>) return
        val bounds = getRangeBounds(value) ?: return
        val (min, max) = bounds
        val raw = min + (max - min) * t

        if (drag.knobIndex != null) {
            // Range slider update (0 = min, 1 = max)
            when (val cur = value.get()) {
                is ClosedFloatingPointRange<*> -> {
                    var curMin = (cur.start as Float)
                    var curMax = (cur.endInclusive as Float)
                    val rawF = raw.toFloat()
                    if (drag.knobIndex == 0) {
                        curMin = minOf(rawF, curMax)
                    } else {
                        curMax = maxOf(rawF, curMin)
                    }
                    value.setByString("${formatFloat(curMin)}..${formatFloat(curMax)}")
                }
                is IntRange -> {
                    var curMin = cur.first
                    var curMax = cur.last
                    val rawI = raw.roundToInt()
                    if (drag.knobIndex == 0) {
                        curMin = minOf(rawI, curMax)
                    } else {
                        curMax = maxOf(rawI, curMin)
                    }
                    value.setByString("$curMin..$curMax")
                }
                is LongRange -> {
                    var curMin = cur.first
                    var curMax = cur.last
                    val rawL = raw.roundToLong()
                    if (drag.knobIndex == 0) {
                        curMin = minOf(rawL, curMax)
                    } else {
                        curMax = maxOf(rawL, curMin)
                    }
                    value.setByString("$curMin..$curMax")
                }
                is ClosedRange<*> -> {
                    val rawF = raw.toFloat()
                    value.setByString("${formatFloat(rawF)}..${formatFloat(rawF)}")
                }
            }
            return
        }

        // Single slider update
        when (value.get()) {
            is Float -> value.setByString(formatFloat(raw.toFloat()))
            is Int -> value.setByString(raw.roundToInt().toString())
            is Long -> value.setByString(raw.roundToLong().toString())
            is Double -> value.setByString(formatFloat(raw.toFloat()))
            else -> {}
        }
    }

    private fun sliderNormalized(value: Value<*>): Double {
        if (value !is RangedValue<*>) return 0.0
        val bounds = getRangeBounds(value) ?: return 0.0
        val (min, max) = bounds
        val current = when (val c = value.get()) {
            is Float -> c.toDouble()
            is Int -> c.toDouble()
            is Long -> c.toDouble()
            is Double -> c
            else -> return 0.0
        }
        return ((current - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    private fun rangeSliderNormalized(value: Value<*>): Pair<Double, Double> {
        val bounds = getRangeBounds(value) ?: return Pair(0.0, 1.0)
        val (bMin, bMax) = bounds
        val cur = value.get()
        val (vMin, vMax) = when (cur) {
            is ClosedFloatingPointRange<*> -> Pair((cur.start as Number).toDouble(), (cur.endInclusive as Number).toDouble())
            is IntRange -> Pair(cur.first.toDouble(), cur.last.toDouble())
            is LongRange -> Pair(cur.first.toDouble(), cur.last.toDouble())
            is ClosedRange<*> -> Pair((cur.start as Number).toDouble(), (cur.endInclusive as Number).toDouble())
            else -> return Pair(0.0, 1.0)
        }
        val tMin = ((vMin - bMin) / (bMax - bMin)).coerceIn(0.0, 1.0)
        val tMax = ((vMax - bMin) / (bMax - bMin)).coerceIn(0.0, 1.0)
        return Pair(minOf(tMin, tMax), maxOf(tMin, tMax))
    }

    private fun sliderValueText(value: Value<*>): String {
        if (value !is RangedValue<*>) return ""
        val suffix = value.suffix
        return when (val current = value.get()) {
            is Float -> formatFloat(current) + suffix
            is Double -> formatFloat(current.toFloat()) + suffix
            is Int -> current.toString() + suffix
            is Long -> current.toString() + suffix
            else -> ""
        }
    }

    private fun formatRangeValue(value: Value<*>): String {
        val suffix = (value as? RangedValue<*>)?.suffix ?: ""
        return when (val cur = value.get()) {
            is ClosedFloatingPointRange<*> -> {
                val start = cur.start as? Float ?: (cur.start as Number).toFloat()
                val end = cur.endInclusive as? Float ?: (cur.endInclusive as Number).toFloat()
                "${formatFloat(start)} - ${formatFloat(end)}$suffix"
            }
            is IntRange -> "${cur.first} - ${cur.last}$suffix"
            is LongRange -> "${cur.first} - ${cur.last}$suffix"
            is ClosedRange<*> -> "${cur.start} - ${cur.endInclusive}$suffix"
            else -> currentDisplay(value)
        }
    }

    private fun optionSelected(value: Value<*>, option: String): Boolean = when (value) {
        is ChoiceListValue<*> -> value.getTagValue()?.toString() == option
        is ModeValueGroup<*> -> value.activeMode.name == option
        is MultiChoiceListValue<*> -> value.choices.any { it.tag == option && it in value.get() }
        else -> false
    }

    private fun currentDisplay(value: Value<*>): String {
        if (value is MultiChoiceListValue<*>) return multiCurrent(value)
        val suffix = (value as? RangedValue<*>)?.suffix ?: ""
        return when (val v = value.get()) {
            null -> "None"
            is ClosedFloatingPointRange<*> -> {
                val start = v.start as? Float ?: (v.start as Number).toFloat()
                val end = v.endInclusive as? Float ?: (v.endInclusive as Number).toFloat()
                "${formatFloat(start)} - ${formatFloat(end)}$suffix"
            }
            is IntRange -> "${v.first} - ${v.last}$suffix"
            is LongRange -> "${v.first} - ${v.last}$suffix"
            is ClosedRange<*> -> "${v.start} - ${v.endInclusive}$suffix"
            is Array<*> -> v.joinToString(", ", "[", "]")
            is IntArray -> v.joinToString(", ", "[", "]")
            is FloatArray -> v.map { formatFloat(it) }.joinToString(", ", "[", "]")
            is DoubleArray -> v.map { formatFloat(it.toFloat()) }.joinToString(", ", "[", "]")
            is LongArray -> v.joinToString(", ", "[", "]")
            is Collection<*> -> v.joinToString(", ", "[", "]")
            is Color4b -> colorHex(v)
            is InputBind -> v.keyName
            is InputConstants.Key -> keyNameOf(v)
            is Tagged -> v.tag
            is Float -> formatFloat(v) + suffix
            is Double -> formatFloat(v.toFloat()) + suffix
            is Int, is Long, is Short, is Byte -> v.toString() + suffix
            is Boolean -> if (v) "开启" else "关闭"
            is String -> v
            else -> value.getTagValue().let { tag ->
                when (tag) {
                    is Array<*> -> tag.joinToString(", ", "[", "]")
                    is IntArray -> tag.joinToString(", ", "[", "]")
                    is FloatArray -> tag.joinToString(", ", "[", "]")
                    is DoubleArray -> tag.joinToString(", ", "[", "]")
                    else -> tag.toString()
                }
            }
        }
    }

    private fun multiCurrent(value: Value<*>): String {
        val multi = value as? MultiChoiceListValue<*> ?: return ""
        return "${multi.get().size}/${multi.choices.size}"
    }

    private fun colorHex(color: Color4b): String =
        "#%02X%02X%02X".format(Locale.ROOT, color.r, color.g, color.b)

    private fun keyNameOf(key: InputConstants.Key?): String {
        if (key == null || key == InputConstants.UNKNOWN) return "None"
        return key.name.split('.').drop(2).joinToString("_").uppercase(Locale.ROOT)
    }

    private fun truncateToFit(text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var result = text
        while (result.length > 1 && font.width(result) > maxWidth) {
            result = result.dropLast(1)
        }
        return result
    }

    private fun formatFloat(value: Float): String {
        val text = "%.3f".format(Locale.ROOT, value).trimEnd('0').trimEnd('.')
        return if (text == "-0") "0" else text
    }

    private fun setBindKey(value: Value<*>, key: InputConstants.Key) {
        val current = value.get() as? InputBind
        val action = current?.action ?: InputBind.BindAction.TOGGLE
        @Suppress("UNCHECKED_CAST")
        (value as Value<InputBind>).set(InputBind(key, action, emptySet()))
    }

    private fun clearBind(value: Value<*>) {
        val current = value.get() as? InputBind
        val action = current?.action ?: InputBind.BindAction.TOGGLE
        @Suppress("UNCHECKED_CAST")
        (value as Value<InputBind>).set(InputBind(InputConstants.UNKNOWN, action, emptySet()))
    }

    private fun setKey(value: Value<*>, key: InputConstants.Key) {
        @Suppress("UNCHECKED_CAST")
        (value as Value<InputConstants.Key>).set(key)
    }

    private fun isModifierKey(key: Int): Boolean = key == GLFW.GLFW_KEY_LEFT_SHIFT ||
        key == GLFW.GLFW_KEY_RIGHT_SHIFT ||
        key == GLFW.GLFW_KEY_LEFT_CONTROL ||
        key == GLFW.GLFW_KEY_RIGHT_CONTROL ||
        key == GLFW.GLFW_KEY_LEFT_ALT ||
        key == GLFW.GLFW_KEY_RIGHT_ALT ||
        key == GLFW.GLFW_KEY_LEFT_SUPER ||
        key == GLFW.GLFW_KEY_RIGHT_SUPER

    private companion object {
        val COLOR_CHANNELS = arrayOf("R", "G", "B", "A")
    }
}
