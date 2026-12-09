# 第三方声明

仓库根目录的 [MIT 许可证](LICENSE) 仅覆盖本项目的原创内容，**不涵盖** Minecraft、Minecraft Forge、Gradle 或其他第三方拥有的代码、数据或素材。

- **Minecraft Forge MDK**：随 MDK 分发的 Forge 许可证原文与致谢原文归档于 [third_party/forge/LICENSE.txt](third_party/forge/LICENSE.txt) 和 [third_party/forge/CREDITS.txt](third_party/forge/CREDITS.txt)。这些声明针对 Forge 及其包含的第三方内容；对 Forge 的普通依赖不会使模组的原创代码受 Forge LGPL 约束。
- **Gradle Wrapper**：`gradlew`、`gradlew.bat` 与 `gradle/wrapper/gradle-wrapper.jar` 来自 Gradle 发行版。Gradle 的许可信息见 <https://gradle.org/licensing/>；wrapper 脚本自带 Apache License 2.0 版权头。根目录的 MIT 许可不会改变 Gradle 的授权。
- **Minecraft 与 Mojang 映射**：Minecraft 以构建/运行依赖的形式下载，本仓库不分发其内容。相关条款见 <https://www.minecraft.net/en-us/eula> 与 <https://github.com/MinecraftForge/MCPConfig/blob/master/Mojang.md>。Forge MDK 声明中也说明了 MCP 数据的再分发限制；在未核对相应许可之前，请勿把 Forge/Minecraft/MCP 的源码或素材复制进模组发布物。
- **古植之心领域法阵贴图**：`src/main/resources/assets/thekerllos/textures/effect/domain_sigil.png` 取自 [shuimo0413/Iron-Elden-Ring-Particle-library](https://github.com/shuimo0413/Iron-Elden-Ring-Particle-library) 的 `images/sigil_octagram.png`，该库以 MIT License 发布（Copyright (c) 2026 shuimo0413，许可原文归档于 [third_party/iron-elden-ring-particle-library/LICENSE.txt](third_party/iron-elden-ring-particle-library/LICENSE.txt)）。
- **本源吸收粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/source_absorption_particle.png` 修改自 [shuimo0413/Iron-Elden-Ring-Particle-library](https://github.com/shuimo0413/Iron-Elden-Ring-Particle-library) 的 `images/glintstone_spark.png`，该库以 MIT License 发布（Copyright (c) 2026 shuimo0413，许可原文归档于 [third_party/iron-elden-ring-particle-library/LICENSE.txt](third_party/iron-elden-ring-particle-library/LICENSE.txt)）。修改内容为按本源主题色 `#22E2A2` 重映射色阶（原图四档色 → `#117151` / `#22E2A2` / `#82F0CC` / `#EEFFF8`），alpha 保留。
- **虚无吸收粒子贴图**：`src/main/resources/assets/thekerllos/textures/particle/void_absorption_particle.png` 修改自 [shuimo0413/Iron-Elden-Ring-Particle-library](https://github.com/shuimo0413/Iron-Elden-Ring-Particle-library) 的 `images/glintstone_spark.png`，该库以 MIT License 发布（Copyright (c) 2026 shuimo0413，许可原文归档于 [third_party/iron-elden-ring-particle-library/LICENSE.txt](third_party/iron-elden-ring-particle-library/LICENSE.txt)）。修改内容为按虚无主题色 `#000080` 重映射色阶（原图四档色 → `#000080` / `#2430B2` / `#6C7EE0` / `#DAE2FF`），alpha 保留。
- **LDLib2**：本模组的**强制前置依赖**（`modId = "ldlib2"`，`[2.2,2.3)`），用于虚无仪式台 GUI 与多方块 JEI 3D 预览，来源 [weiliangyan/LDLib2-1.20.1-Forge](https://github.com/weiliangyan/LDLib2-1.20.1-Forge)，以 **LGPL-3.0** 发布。本项目不修改、不打包、不分发 LDLib2 的任何代码；玩家运行时需独立安装 LDLib2 与其依赖 Kotlin for Forge。仪式台的代码与 GUI 贴图（176×222 `demo_panel.png`）均为本项目原创。
- **Lodestone（Lodestar）**：本模组的**强制前置依赖**（`modId = "lodestone"`，`[1.20.1-1.6.4,)`），由 Lodestar 团队开发，以 **GPLv3** 发布。本项目仅在运行时声明前置并在开发期调用其公开 API，不修改、不打包、不分发 Lodestone 的任何代码；玩家运行时需独立安装 Lodestone。
- **虚无仪式台模型**：`blockbench/虚无仪式台.bbmodel` 与对应 Java 模型以原版附魔台（Minecraft）的几何为底改造，六面贴图（含顶面五角星符文、深蓝桌布金边）为本项目自绘；该几何改造仅作占位演示，Minecraft 原版资源条款见上一条 Minecraft 条目。

未来引入的每一个第三方库、代码片段、音效、图片或贴图，请在分发前在此记录其来源与适用许可。
