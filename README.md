<div align="center">

# LiquidBounce WurstTheme

基于 [LiquidBounce 0.38.0](https://github.com/CCBlueX/LiquidBounce) 的定制分支 · 原生 Wurst 风格 GUI

</div>

LiquidBounce WurstTheme 是一个以 **Wurst 7 风格原生 ClickGUI / HUD** 为核心的 LiquidBounce 分支。它移除了原版的 Web 主题系统、CEF/MCEF 浏览器集成与自定义 `java.awt` 字体系统，改用 Minecraft 原版渲染管线（vanilla font + `GuiGraphicsExtractor`），使客户端 UI 更轻量、更贴近原版观感。

> 详细的技术改动清单请参阅 [NATIVE_WURST_GUI.md](./NATIVE_WURST_GUI.md)。

---

## ✨ 特性

- 🖱️ **原生 Wurst 风格 ClickGUI**：类别窗口、拖拽 / 最小化、直接点击开关模块
- ⚙️ **原生参数面板**：右键模块打开，右键参数行可恢复默认值
- 🔤 **原版字体渲染**：全部 GUI / HUD 使用 Minecraft 原版字体，不再依赖 `java.awt`
- 🚀 **移除 Web / CEF 依赖**：不再需要浏览器内核（MCEF）与 Node.js 前端构建链
- 📱 **Android 友好**：跳过深度学习（DJL / PyTorch）原生库初始化，避免启动崩溃
- 🧹 **精简代码库**：移除需要自定义着色器的模块（Chams、ItemChams、Hats、Radar、Crosshair CS2、HUD 模糊等）

---

## 🎮 操作

| 按键 / 操作 | 功能 |
| --- | --- |
| `Right Shift`（默认） | 打开 / 关闭 ClickGUI |
| 左键点击模块 | 开关模块 |
| 右键点击模块 | 打开模块参数面板 |
| 右键点击参数行 | 将参数恢复为默认值 |
| 拖拽窗口标题栏 | 移动窗口 |

ClickGUI 的打开按键可在模块设置中修改。

---

## 🛠️ 环境要求

- **JDK 21+**
- **Minecraft**：`1.21.11` ～ `<26.2`（见 `gradle.properties`）
- 无需 Node.js（本分支已移除 Web 主题前端）

## 🚀 构建与运行

```bash
# 生成反混淆源码（可选，便于开发）
./gradlew genSources

# 启动客户端
./gradlew runClient

# 构建发布包
./gradlew build
```

构建产物位于 `build/libs/` 目录。

---

## 🧩 与原版 LiquidBounce 的差异

| 原版 LiquidBounce | 本分支 |
| --- | --- |
| Web / CEF ClickGUI | 原生 `WurstClickGuiScreen` |
| 自定义字体渲染（`java.awt`） | Minecraft 原版字体 |
| Web / Theme HUD | 原生渲染的 HUD |
| Chams / ItemChams / Hats / Radar 等 | 已移除（依赖自定义着色器，原版管线无法替代） |
| Node.js 前端构建链（src-theme） | 已移除 |

完整改动清单见 [NATIVE_WURST_GUI.md](./NATIVE_WURST_GUI.md)。

---

## 🔗 相关链接

- 上游项目：[CCBlueX/LiquidBounce](https://github.com/CCBlueX/LiquidBounce)
- 本仓库：[zgfrdz/LiquidBounce-WurstTheme](https://github.com/zgfrdz/LiquidBounce-WurstTheme)

## ⚖️ 许可证

本项目基于 [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.en.html) 发布。

- ✅ 允许：使用、分享、修改
- ⚠️ 若使用本项目（含部分）代码：必须开源你的衍生作品，并同样以 GPL 许可发布

---

*本分支基于 GPL-3.0 的开源项目 LiquidBounce 修改而来。*
