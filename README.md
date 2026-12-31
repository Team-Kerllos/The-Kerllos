# The Kerllos

一个由 AndrewNovKerllos 开发的 Minecraft **1.20.1 Forge** 魔力与蚀刻模组（`modid: thekerllos`）。

## 当前版本

- **版本**：`0.1.0`（Beta）
- **支持平台**：Minecraft **1.20.1** · Forge **47.3.0+** · Java **17**

> 当前为 Beta 公开测试版本，核心玩法与三系蚀刻闭环已实装并通过 135 项服务端 GameTest 回归，少数高阶路线与未开放内容将在后续版本持续完善。

## 核心内容概览

- **四系魔力与天赋体系**：围绕本源、虚无、衍构三系（及对外保密的第四态）构建玩家魔力池与全链路物品魔力守恒；开局发放**原初徽章**判定天赋，配套 `/mana` 完整指令、极简四系流沙 HUD 与可穿戴的**本源魔力透镜**。
- **本源路线**：种植 1×1 / 2×2 **本源树**并采收**源质果**、烧炼**本源结晶**；通过**本源富集池**转化本源建筑、**镀源金锭 / 同辉锭**、**潮汐结晶**与**本源镶晶炼药锅 / 荧红悬浊液**；搭建 11×9×11 **本源仪式阵**进行本源仪式合成。
- **虚无路线**：通过**虚无献祭台**、3×2×3 **虚无献祭法阵**与物理魔力脉冲收集虚无魔力并举行**灵魂献祭**获取**虚无沙**；搭建 17×7×17 **虚无仪式阵**合成虚无装备与**无序之星**。
- **衍构路线**：使用**衍构解离机**解离红石元件并融合**衍构结晶**，结合**萤红混合粉线**、**衍构魔力储罐 / 单元**与**衍构接口**实现自动魔力储运，搭建 15×13×15 **衍构装配阵**。
- **特色武器与主动技能**：实装冰之刃、潮汐之誓、昼夜轮生、风栖弦、古植之心、虚无之刃、逆命之弩、篡位者、收割者及勇敢果实、屑派等特色道具，接入分系耗魔、同系天赋减耗与流光魔力悬浮窗。
- **蚀刻台与洗净重铸**：**三相 / 四相蚀刻台**支持 4×4 连通棋盘五档通用刻印、**无序结晶**刷新计费及**聚魔水晶** 9×9 独占扩容；配合**萤红结晶砂轮**与**瓶装源质果汁**可无损洗净刻印并重置蚀刻机会。
- **游戏内手册与便捷搭阵**：新档自动发放**《凯尔洛斯魔导典》**（亦可由 1 颗本源结晶合成），安装可选模组帕秋莉手册（Patchouli）即可右键翻阅全套图鉴；主手持**引力法杖**右键多方块主控方块支持按背包材料自动分层搭阵。

## 安装前置

### 必需前置（缺一不可）

| 模组 | Mod ID | 要求版本 | 说明 |
| --- | --- | --- | --- |
| Minecraft Forge | `forge` | `>= 47.3.0`（1.20.1） | 加载器 |
| Kotlin for Forge | `kotlinforforge` | `>= 4.11.0` | LDLib2 运行时必需依赖 |
| LDLib2（LowDragLib2） | `ldlib2` | `[2.2, 2.3)` | 仪式台/蚀刻台/解离机/装配台/砂轮 GUI 与多方块 JEI 3D 预览 |
| Lodestone | `lodestone` | `[1.20.1-1.6.4, 1.20.1-1.7)` | 多方块法阵、旋涡与光场渲染特效 |

### 可选推荐（均不作为强制依赖，未安装不影响启动）

| 模组 | 作用 |
| --- | --- |
| **Patchouli（帕秋莉手册）** | 右键打开游戏内《凯尔洛斯魔导典》（不作依赖声明，未装时可正常游玩） |
| **JEI（Just Enough Items）** | 查询魔力吸收、本源魔力生产、荧红流程、灵魂献祭、营火摄魂、仪式/装配配方与四套多方块 3D 分层预览 |
| **Curios API** | 启用凯尔洛斯专属饰品槽以穿戴本源魔力透镜 |
| **Jade** | 查看富集池、献祭台、基座、埋核虚无沙与衍构置物台实时状态 |

## Beta 0.1.0 已知说明

- 本源、虚无、衍构三大主线与蚀刻系统扩容闭环（含蚀刻基座与三相蚀刻台正式衍构装配配方）均已在生存模式下完整打通。
- 少数高阶/占位/彩蛋内容（如古植之心、瓶装闪电、霜晶锭、四相蚀刻台与普通猪咪）目前暂未接入生存获取配方，可在创造栏体验或等待后续更新。
- 问题反馈与建议请提交至 [GitHub Issues](https://github.com/Team-Kerllos/The-Kerllos/issues)。

## 文档与开发

- 开发环境、前置安装与回归测试见 [开发指南](DEVELOPMENT.md)。
- 详细机制文档集中在 `docs/` 目录：
  - [当前生存发展流程](docs/survival-progression.md) · [指令手册](docs/command.md) · [原初徽章](docs/primal-badge.md)
  - [富集系统](docs/enrichment-system.md) · [荧红悬浊液](docs/redglow-suspension.md) · [本源树与源质果](docs/source-tree.md) · [异构蜜脾](docs/isomeric-honeycomb.md)
  - [虚无机器与灵魂献祭](docs/void-machines.md) · [虚无与本源仪式阵](docs/void-ritual-array.md) · [仪式合成](docs/ritual-crafting.md)
  - [衍构解离与储运](docs/dissociator.md) · [衍构装配阵](docs/construct-assembly.md) · [蚀刻系统](docs/etching-system.md)
  - [装备魔力消耗与上限](docs/equipment-mana.md) · [魔力守恒](docs/mana-conservation.md) · [第四态保密机制](docs/fourth-state.md) · [悬浮窗开发指南](docs/item-tooltip.md)

## 许可与第三方声明

- 本项目的原创代码、资源与文档采用 [MIT 许可证](LICENSE)（© 2026 AndrewNovKerllos）。构建出的发布 JAR 内自动附带 `META-INF/licenses/thekerllos-LICENSE.txt` 及全部必需的第三方许可原文。
- 仓库内迁入自 **Pigmee Craft（AE2 Lightning Tech Reborn）** 的普通猪咪部件（`pigmee/` 与对应资源）继续遵循上游 **GNU LGPL-3.0**，不受 MIT 许可覆盖；完整声明与许可原文归档于 [third_party/pigmee-craft/LICENSE.txt](third_party/pigmee-craft/LICENSE.txt)。
- 外部强制前置（LDLib2 / Kotlin for Forge / Lodestone）与可选联动（Patchouli / JEI / Curios / Jade）均由用户独立安装，本仓库与分发 JAR **不修改、不打包、不分发**其任何代码或素材；详见 [第三方声明与许可边界](THIRD_PARTY_NOTICES.md)。

本地工具记忆、构建产物、IDE 配置、本地审阅笔记与游戏运行目录均不得提交到仓库。
