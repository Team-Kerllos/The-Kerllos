# 第三方声明与许可边界

原创代码、程序数据与文档采用 [MIT](LICENSE)，原创美术资产采用 [CC BY-NC-SA 4.0](CC-BY-NC-SA-4.0.txt)，Logo 与品牌标识保留所有权利。第三方内容沿用原协议，既有授权继续有效。 授权边界、署名、社区传播特别授权及历史版本见 [版权与许可声明](LICENSING.md)。发行包内许可文件均位于 `META-INF/licenses/`。

## 一、许可证边界说明

- **原创美术**：Team Kerllos、AndrewNovKerllos 及对应作者，来源为 [The Kerllos](https://github.com/Team-Kerllos/The-Kerllos)。原创贴图、视觉模型、界面与美术源文件按 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) 授权。例外见下文。
- **品牌（LicenseRef-TheKerllos-Brand）**：`docs/assets/logo.png`、`docs/assets/banner.png`、`src/main/resources/logo.png`（包内 `logo.png`）适用 LICENSING.md 第五条。
- **历史贡献**：Weave 名下提交的本源镶晶炼药锅模型与贴图（含 `redglow_cauldron_*`）、荧红悬浊液及桶贴图（`redglow_suspension_*`）等既有贡献保留原 MIT 授权。其他已通过 MIT 公开的资产及品牌图形同样保留既有授权。
- **迁入部件（GNU LGPL-3.0）**：普通猪咪（`pigmee_fumo`）相关代码（`io.github.andrewnovkerllos.thekerllos.pigmee` 与 `client.pigmee`）及对应模型、贴图、战利品表沿用上游 **GNU LGPL-3.0**，并随 JAR 打包完整许可文本 `META-INF/licenses/pigmee-craft-LICENSE.txt`。
- **外部独立前置（未修改、未打包、未分发）**：LDLib2（LGPL-3.0）、Kotlin for Forge（LGPL）与 Lodestone（GPLv3）均由玩家或整合包独立安装，本项目仅在运行时通过公开接口联动，不包含其任何源码或二进制文件；本项目原创代码在 MIT 许可下与上述 LGPL-3.0 / GPLv3 外部依赖兼容组合使用。

## 二、构建基础与平台组件

- **Minecraft Forge MDK**：随 MDK 分发的 Forge 许可证原文与致谢原文归档于 [third_party/forge/LICENSE.txt](third_party/forge/LICENSE.txt) 和 [third_party/forge/CREDITS.txt](third_party/forge/CREDITS.txt)。对 Forge 的普通依赖不会使模组原创代码受 Forge LGPL 约束。
- **Gradle Wrapper**：`gradlew`、`gradlew.bat` 与 `gradle/wrapper/gradle-wrapper.jar` 来自 Gradle 发行版。Gradle 的许可信息见 <https://gradle.org/licensing/>；wrapper 脚本自带 Apache License 2.0 版权头。根目录的 MIT 许可不会改变 Gradle 的授权。
- **Minecraft 与 Mojang 映射**：Minecraft 以构建/运行依赖的形式下载，本仓库不分发其内容。相关条款见 <https://www.minecraft.net/en-us/eula> 与 <https://github.com/MinecraftForge/MCPConfig/blob/master/Mojang.md>。请勿在未核对相应条款前将 Forge/Minecraft/MCP 源码或素材直接复制进模组发布物。

## 三、外部运行时前置与可选联动

### 强制前置依赖（`mods.toml` 中 `mandatory = true`）

- **LDLib2（LowDragLib2）**：`modId = "ldlib2"`，要求 `[2.2, 2.3)`，作者 KilaBash，仓库 [Amotassic/LDLib2](https://github.com/Amotassic/LDLib2) / [weiliangyan/LDLib2-1.20.1-Forge](https://github.com/weiliangyan/LDLib2-1.20.1-Forge)，以 **LGPL-3.0** 发布。用于本源/虚无仪式台、蚀刻台、萤红结晶砂轮、衍构解离机、衍构装配台 GUI 与多方块 JEI 3D 预览。本项目不修改、不打包、不分发 LDLib2 的任何文件；所有面板贴图与界面逻辑均为本项目原创。
- **Kotlin for Forge**：`modId = "kotlinforforge"`，要求 `[4.11.0, )`，作者 thedarkcolour，以 **LGPL** 发布。作为 LDLib2 的运行时前置，并在 `mods.toml` 中显式声明为必需依赖；本项目不打包、不分发其任何文件。
- **Lodestone**：`modId = "lodestone"`，要求 `[1.20.1-1.6.4, 1.20.1-1.7)`，作者 Lodestar 团队，以 **GPLv3** 发布。用于多方块顶部法阵、献祭法阵旋涡、衍构装配阵光场等粒子与渲染特效。本项目仅声明外部前置并在运行时调用公开 API，不修改、不打包、不分发 Lodestone 的任何文件。

### 可选联动（均不打包、不分发）

- **Patchouli（帕秋莉手册）**：`modId = "patchouli"`，作者 Vazkii，以 **CC BY-NC-SA 3.0** 发布。**不作为模组依赖声明**，未安装不影响加载与游玩；安装后可右键打开游戏内《凯尔洛斯魔导典》（`thekerllos:kerllos_grimoire`），书页正文与双态封面贴图均为本项目原创。
- **Just Enough Items（JEI）**：`modId = "jei"`，作者 mezz，以 **MIT License** 发布。可选联动，提供魔力吸收、本源魔力生产、荧红悬浊液/结晶、灵魂献祭、营火摄魂、仪式合成、衍构解离/融合/装配及四套多方块 3D 预览查询。
- **Curios API**：`modId = "curios"`，作者 C4，以 **LGPL-3.0-or-later** 发布。纯数据包可选联动，注册凯尔洛斯饰品槽以穿戴本源魔力透镜。
- **Jade**：`modId = "jade"`，作者 Snownee，以 **CC BY-NC-SA 4.0** 发布。可选联动，提供富集池、献祭台、基座、埋核虚无沙与衍构置物台的方块状态提示。

## 四、仓库内引用的第三方素材与迁入代码

### Iron-Elden-Ring-Particle-library（MIT License）

以下粒子与法阵贴图取材或改编自 [shuimo0413/Iron-Elden-Ring-Particle-library](https://github.com/shuimo0413/Iron-Elden-Ring-Particle-library)（MIT License，Copyright (c) 2026 shuimo0413，许可原文归档于 [third_party/iron-elden-ring-particle-library/LICENSE.txt](third_party/iron-elden-ring-particle-library/LICENSE.txt) 并随 JAR 打包至 `META-INF/licenses/iron-elden-ring-particle-library-LICENSE.txt`）：

- **古植之心领域法阵贴图**：`src/main/resources/assets/thekerllos/textures/effect/domain_sigil.png` 取自 `images/sigil_octagram.png`。
- **本源吸收粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/source_absorption_particle.png` 修改自 `images/glintstone_spark.png`（按 `#22E2A2` 重映射色阶，保留 alpha）。
- **虚无吸收粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/void_absorption_particle.png` 修改自 `images/glintstone_spark.png`（按 `#000080` 重映射色阶，保留 alpha）。
- **荧红结晶粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/redglow_crystallization_particle.png` 沿用 `images/glintstone_spark.png` 轮廓与透明度，重映射为 `#831019` / `#DE262B` / `#FF5C4D` / `#FFE0C1`。
- **古植之心领域侧壁粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/domain_wall_particle.png` 沿用 `images/glintstone_spark.png` 轮廓与透明度，重映射为植翠绿 `#168024` / `#30DA48` / `#84F692` / `#ECFFEE`。
- **虚无献祭法阵顶部旋涡粒子基准贴图**：`src/main/resources/assets/thekerllos/textures/particle/void_circle_spiral_particle.png` 修改自 `images/carian_spiral.png`（提取相对亮度归一化为灰度基准贴图，运行时由 Lodestone 动态着色）。
- **虚无仪式阵顶部法阵粒子基准贴图**：`src/main/resources/assets/thekerllos/textures/particle/void_ritual_array_sigil_particle.png` 修改自 `images/sigil_void.png`（归一化为灰度基准贴图，运行时按虚无色动态着色）。
- **本源仪式阵顶部旋涡粒子基准贴图**：`src/main/resources/assets/thekerllos/textures/particle/source_ritual_array_vortex_particle.png` 修改自 `images/sigil_spiral.png`（归一化为灰度基准贴图，运行时按本源色动态着色）。
- **湮灭持续与爆裂粒子**：`src/main/resources/assets/thekerllos/textures/particle/carian_spark.png` 修改自 `images/carian_spark.png`（保留轮廓与透明度，重映射为虚无深靛蓝外缘与亮紫核心）。
- **湮灭脚下旋涡**：`src/main/resources/assets/thekerllos/textures/particle/annihilation_ground.png` 修改自 `images/nebula_cloud_core.png`（保留透明通道与形状，按亮度映射为虚无色）。

### 普通猪咪（Pigmee Craft / AE2 Lightning Tech Reborn，GNU LGPL-3.0）

- **来源**：源自从 **AE2 闪电科技（AE2 Lightning Tech / AE2-Lightning-Tech-Reborn，`b5b6f286`）** 独立拆分出的模组 **猪咪工艺（Pigmee Craft，v1.2.2，1.20.1 Forge）**，发布页 <https://www.curseforge.com/minecraft/mc-mods/pigmee-craft>，Issue Tracker <https://github.com/AE2-Lightning-Tech-Reborn/Pigmee-Craft/issues>。
- **原作者署名**：MOAKIEE、CystrySU、gjmhmm8、_leng、TedXenon、MHanHanBing（其中普通猪咪基础几何模型与原版贴图由 **TedXenon** 制作）。
- **迁入范围**：普通猪咪（`pigmee_fumo`）的模型、贴图、方块状态、战利品表、文案及摆放、原地旋转、头盔槽穿戴和头顶旋转功能。相关代码位于 `io.github.andrewnovkerllos.thekerllos.pigmee` 和 `client.pigmee`。
- **许可条款**：上述迁入与改编的素材及代码沿用上游 **GNU Lesser General Public License version 3（GNU LGPL 3.0）** 许可，不受本仓库根目录 MIT 许可覆盖；完整 LGPL-3.0 许可原文归档于 [third_party/pigmee-craft/LICENSE.txt](third_party/pigmee-craft/LICENSE.txt) 并随分发 JAR 打包至 `META-INF/licenses/pigmee-craft-LICENSE.txt`。

- **修改记录**：凯尔洛斯开发组于 2026-12-30 迁入并适配猪咪的注册、渲染与交互，2026-12-31 精简为普通猪咪。2027-01-01 补充许可文本、分发声明与重建说明。上述改编部分按 LGPL-3.0-only 分发。[上游美术授权说明](https://github.com/AE2-Lightning-Tech-Reborn/Pigmee-Craft/blob/alpha/THIRD_PARTY_NOTICES.md)。
- **随附文本**：GNU GPL 第 3 版见 `third_party/pigmee-craft/GPL-3.0.txt`，包内为 `META-INF/licenses/GPL-3.0.txt`。两份许可同时适用的具体范围见上文，用户可修改猪咪、重新组合构建并为调试修改进行逆向工程。
- **对应源码**：从[发行页](https://github.com/Team-Kerllos/The-Kerllos/releases/tag/v0.1.0-beta)免费下载 `thekerllos-0.1.0-source.zip`。重建步骤见源码 `docs/pigmee-rebuild.md` 或包内 `META-INF/licenses/pigmee-rebuild.md`。

### 其他模型来源说明

- **虚无仪式台模型**：`blockbench/虚无仪式台.bbmodel` 与对应方块模型参考原版附魔台（Minecraft）的基础几何比例改造，六面贴图（含顶面五角星符文与深蓝金边桌布）均为本项目自绘；Minecraft 原版资源条款见上文 Minecraft 条目。

未来引入的每一个第三方库、代码片段、音效、图片或贴图，均须在分发前在此记录其来源与适用许可。
