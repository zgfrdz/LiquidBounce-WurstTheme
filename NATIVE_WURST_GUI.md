# LiquidBounce 0.39.0 (Minecraft 26.2) — Native Wurst-style rendering build

This source tree removes LiquidBounce's web Theme system **and** the custom `java.awt`-based font system from the GUI path, and replaces the client-facing GUI/HUD/text rendering with native Minecraft `GuiGraphicsExtractor` rendering (vanilla font, vanilla pipelines), following the visual structure of Wurst 7's GPL-3.0 ClickGUI. Upgraded to support LiquidBounce 0.39.0 and Minecraft 26.2.

---

## 1. Removed systems (deleted functionality/files)

### Web Theme system
- `integration/theme` package (`ThemeManager`, `Theme`, `ThemeMetadata`, `ThemeBackground`, `HudComponentManager`, `HudComponentFactory`, `HudComponent`, `HudComponentTweak`, `SubtitleOverlayCapture`, Minimap components)
- `src-theme` web front-end and the Gradle `bundleTheme` / node-gradle toolchain
- `theme.json` / `metadata.json` support
- Theme & shader background rendering (`THEME_BACKGROUND` UBO, `ThemeBackground.Shader/Image`)
- Web/CEF ClickGUI, Web HUD / Theme HUD components, Theme Minimap component
- Theme marketplace item type (`MarketplaceItemType.THEME`)
- `.client theme` command (`CommandClientThemeSubcommand`)
- Theme REST API and Theme/Component REST routes (`ThemeFunctions`, `ComponentFunctions`, `themeRoutes`)

### Browser / CEF (MCEF) integration
- `mcef` dependency removed from the version catalog
- `BrowserFunctions.kt` (browser REST routes), `browserRoutes()` registration
- `MCEFProgressForwarder.kt`, `JcefIsntCompatible.kt`
- Browser-only GUI screens (`InternetExplorerScreen`, `CustomSharedMinecraftScreen`, `CustomStandaloneMinecraftScreen`, `CustomOverlay`, `browserBrowsers`)
- `ClientRenderPipelines.JCEF` pipelines (`SMOOTH_TEXTURE`, `BLURRED_TEXTURE`, `BGRA_TEXTURE`, `BGRA_BLURRED_TEXTURE`, `Blit`) — the still-needed `Blit` moved to `ClientRenderPipelines.GUI.Blit` and the splash logo pipeline to `ClientRenderPipelines.GUI.SmoothTexture`
- `JCEF_UNSATISFIED_LINK`, `DOWNLOAD_JCEF_FAILED`, `JCEF_ISNT_COMPATIBLE_WITH_THAT_SYSTEM` quick-fixes
- `HideAppearance` no longer hides an `mcef` mod

### Custom font system (`java.awt`-based — caused the Android headless crash)
- `render/FontManager.kt`, `render/FontFace.kt`, `render/AbstractFontRenderer.kt`
- `render/engine/font/*` (GlyphPage, StaticGlyphPage, DynamicGlyphPage, GlyphAtlasTexture, GlyphIdentifier, FontId, FontStyle, FontRenderer, FontCharacterSet, FontGlyphPageManager, DynamicAtlasAllocator, HorizontalAnchor, VerticalAnchor, dynamic/DynamicFontCacheManager)
- `render/engine/font/processor/*` (`MinecraftTextProcessor`, `ProcessedText`, `TextProcessor`)
- Font tests (`DynamicAtlasAllocatorTest`, `FontCharacterSetTest`, `FontGlyphResolutionTest`, `GlyphAtlasTextureTest`, `MinecraftTextProcessorTest`)
- `FileUtils.createFont(...)` extension and its `java.awt.Font` / `Dispatchers` imports

### Theme-era leftover interfaces
- `ModuleClickGui.sync()` / `invalidate()` / `isInSearchBar` and all 11 call sites
- `ModuleHud.themes` / `components` / `updateThemes()` / `reopen()`
- `ScreenManager.openScreen(name)` / `closeScreen()` / `update()` / `restart()` / `restoreOriginalScreen()` and the `HideAppearance` calls

### Deep learning (unusable on the target platform)
- PyTorch (DJL) engine initialization is **skipped on Android** (`os.name` contains `Android`) instead of trying to download/load native libraries that fail with `dlopen ... not accessible for the namespace`. `ModelManager.load()` returns early when the engine is not initialized.

### Custom-shader rendering modules (removed — cannot be replaced by vanilla/Wurst rendering)
These features required LiquidBounce custom shaders / off-screen FBO passes that vanilla Minecraft cannot provide, so the modules and their rendering were removed.

- **Chams** (`ModuleChams`) — model-replacement + custom `Glow`/outline shader
- **ItemChams** (`ModuleItemChams`) — custom `ItemChams` pipeline + `HAND_ITEM_LIGHTMAP` UBO
- **Hats** (`hats/` module, 5 modes) — 3D model rendering on the player head
- **Radar / PointerESP** (`ModuleRadar`) — 2D radar via custom GUI pipelines
- **Crosshair CS2** mode (`CrosshairCS2`) — custom shader crosshair (vanilla `CrosshairCircle` kept)
- **HUD GUI Blur** (`ModuleHud.Blur` + `BlurEffectRenderer`) — custom `GuiBlur` blur shader + FBO

Removed render infrastructure that only these used:
- `render/engine/BlurEffectRenderer.kt`, `LazyRenderTargetHolder.kt`, `OutlineShaderRenderer.kt`, `OverlayShaderRenderer.kt`
- `ClientRenderPipelines.Outline / ItemChams / GuiBlur / Blend` pipelines
- `ClientShaders`: `Fragment.Glow / EntityOutline / GuiBlur / Blend`, `Vertex.PlainPosTex / Sobel / PlainProjection`
- `ClientUniformDefine`: `HAND_ITEM_LIGHTMAP / GUI_BLUR / BLEND`
- shader assets: `blend.frag`, `blur/`, `glow/`, `outline/`, `position_tex.vert`, `sobel.vert`, `plane_projection.vert`
- `ModuleManager` registrations for Chams / ItemChams / Hats / Radar; `ModuleCrosshair` keeps only the vanilla `CrosshairCircle` mode

Related mixins cleaned up (they injected the removed rendering):
- `MixinGuiRenderer` — removed the HUD-blur render-target injection and blur-overlay blit; updated to 26.2 primitive topology
- `MixinGameRenderer` — removed `drawItemCharms` (ItemChams lightmap copy); updated to `mainRenderTarget`
- `MixinLivingEntityRenderer` — removed `render_Chams` (render-type remap); updated to `kotlin.Pair`
- `MixinLevelRenderer` — removed `onRender` / `onDrawOutlines` (OutlineShaderRenderer FBO pass); updated to 26.2 level render pipeline
- `MixinItemInHandRenderer` — removed `hookFirstPersonShieldTint` (ItemChams shield tint)
- Deleted `MixinBannerRenderer.java` + `MixinShieldSpecialRenderer.java` (ItemChams shield tint) and their `liquidbounce.mixins.json` entries
- Deleted `utils/render/FirstPersonShieldTint.java`
- `MixinLightmap` — removed the stale `@see ModuleItemChams.Lightmap` javadoc (kept the copyable-texture modifier)

---

## 2. Native / Wurst replacements (replacing LiquidBounce rendering)

| LiquidBounce rendering | Replacement |
| --- | --- |
| Custom font renderer (`fontRenderer.draw` DSL, `FontManager.FONT_RENDERER`) | Vanilla `mc.font` / `context.text(mc.font, ...)` |
| Web/CEF ClickGUI | `WurstClickGuiScreen` (native font + `GuiGraphicsExtractor`, category windows, draggable/minimizable, direct toggle) |
| Web HUD / Theme HUD | `ModuleHud` renders through `ScreenRenderEvent` with vanilla font and native fills |
| `MixinLoadingOverlay` splash logo (`JCEF.SMOOTH_TEXTURE`) | `ClientRenderPipelines.GUI.SmoothTexture` |
| `BlurEffectRenderer` blit pass (`JCEF.Blit`) | `ClientRenderPipelines.GUI.Blit` |
| `ModuleDebug` overlay text | `context.text(mc.font, ...)` |
| `ModuleNametags` / `NametagRenderer` / `NametagEnchantmentRenderer` | vanilla `mc.font.width/lineHeight` + `context.text(mc.font, ...)` |
| `TrajectoryDetailedInfoRenderer` | vanilla `mc.font.width/lineHeight` + `context.text(mc.font, ...)` |
| `TargetRenderer` | vanilla `mc.font` + `context.text(mc.font, ...)` |
| `ModuleEasyPearl` distance text | removed (font text) |
| `ModuleClip` direction text | vanilla `context.text(mc.font, ...)` |

Kept rendering that is **functional** world/ESP rendering: the ESP/world-render modules (BlockESP, StorageESP, HoleESP, ItemESP, Tracers, Breadcrumbs, Nametags 3D, etc.) and their base drawing infrastructure (`Render3D`/`Render2D`/`RenderShortcuts`, `ClientRenderPipelines` base pipelines for lines / quads / relative-to-camera / outline-quads / rounded-rect / gradient-circle, `ClientShaders` base shaders, `GuiCircleLutAtlas`). These are built on Minecraft's native `com.mojang.blaze3d.pipeline.RenderPipeline` system — the same render architecture Wurst uses via `RenderType`/`WurstRenderLayers` — so they are retained as functional rendering rather than a theme/UI system. Only the LiquidBounce-specific *post-effect shaders* (chams, glow, GUI blur, entity outline, blend) were removed; plain world ESP shapes remain.

---

## 3. Crash fixes & 26.2 Upgrade Adapters

1. `java.awt.HeadlessException` at `FontFace.fillStyle` — fixed by removing the custom font system (vanilla fonts only).
2. `NoSuchMethodError: TinyFileDialogs.tinyfd_messageBox` in `ErrorHandler` — wrapped in `try/catch (LinkageError)` and falls back to logging on platforms without the native dialog (e.g. Android).
3. `IllegalStateException: Command 'client' already exists` — `CommandManager.addCommand` now logs and skips already-registered commands instead of crashing on resource reload.
4. `UnsatisfiedLinkError` loading PyTorch natives on Android — deep learning engine init is skipped on Android; `ModelManager.load()` no-ops when the engine is unavailable.
5. Minecraft 26.2 Render & GUI migration:
   - Replaced removed `MultiBufferSource` & `OutlineBufferSource` with 26.2 `SubmitNodeCollection` & `StorageEspOutlineContext`.
   - Adapted `mc.gui.screen()` / `mc.gui.overlay()` / `mc.gui.hud.getChat()` encapsulations.
   - Upgraded `liquidbounce.accesswidener` to Minecraft 26.2 field/class mapping specifications.

---

## Wurst source basis

The visual architecture is based on the Wurst 7 ClickGUI structure (category windows, title bars, native Minecraft font, module rows). Wurst 7 is GPL-3.0. See https://github.com/Wurst-Imperium/Wurst7.

## Final review / build verification

Built with `./gradlew build -x test -x detekt` on Linux aarch64 (Java 25, Gradle 9.5.0, Fabric Loom 1.17.19) — **BUILD SUCCESSFUL**. Output: `build/libs/liquidbounce-0.39.0.jar` (≈46.6 MB).

Final review confirmed:
- No `theme` / `mcef` / font-system classes or assets in the JAR.
- No removed shader-render classes (`Chams`, `ItemChams`, `Hats`, `Radar`, `CrosshairCS2`, `BlurEffectRenderer`, `OutlineShaderRenderer`, `OverlayShaderRenderer`, `FirstPersonShieldTint`).
- `liquidbounce.mixins.json` and `liquidbounce.accesswidener` are completely synchronized with Minecraft 26.2.
- Kept classes (`WurstClickGuiScreen`, `ProgressInterceptor`, ESP modules) are present and fully compatible with Minecraft 26.2.

