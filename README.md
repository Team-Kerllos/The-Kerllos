<p align="center">
  <img src="docs/assets/banner.png" alt="The Kerllos" width="100%" />
</p>

# The Kerllos

## 简介

Minecraft世界，蕴含着一种不为人知的魔力，其名为凯尔洛斯。  
而你，则循着那位平衡者的“光辉道路”，探索凯尔洛斯的奥秘......  
遵从世界的规则？还是为了目的不择手段？亦或是解构，重构一切？  
决定权在你的手里。

一个由Team Kerllos开发的 Minecraft **1.20.1 Forge** 魔法与科技模组（`modid: thekerllos`）。

## 当前版本

- **版本**：`0.1.0`（Beta）
- **支持平台**：Minecraft **1.20.1** · Forge **47.3.0+** · Java **17**

> 当前为 Beta 公开测试版本，核心玩法已完善。

## 安装前置

### 必需前置

| 模组 | Mod ID | 要求版本 | 说明 |
| --- | --- | --- | --- |
| Minecraft Forge | `forge` | `>= 47.3.0`（1.20.1） | 加载器 |
| Kotlin for Forge | `kotlinforforge` | `>= 4.11.0` | LDLib2 运行时必需依赖 |
| LDLib2（LowDragLib2） | `ldlib2` | `[2.2, 2.3)` | 模组GUI与多方块结构预览依赖库 |
| Lodestone | `lodestone` | `[1.20.1-1.6.4, 1.20.1-1.7)` | 模组粒子系统依赖库 |

### 可选推荐（内置联动）

| 模组 |
| --- |
| **Patchouli（帕秋莉手册）** |
| **JEI（Just Enough Items）** |
| **Curios API** |
| **Jade** |

## Beta 0.1.0 已知说明

- 本源、虚无、衍构三大主线与蚀刻系统初步均已完成开发。
- 少数高阶/占位/彩蛋内容（如古植之心、瓶装闪电、霜晶锭、四相蚀刻台与普通猪咪）敬请期待后续开发。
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

- 原创代码、程序数据与文档采用 [MIT](LICENSE)，原创美术资产采用 [CC BY-NC-SA 4.0](CC-BY-NC-SA-4.0.txt)，Logo 与品牌标识保留所有权利。第三方内容沿用原协议，既有授权继续有效。
- [完整条款与署名范例](LICENSING.md)第四条另行允许百科收录、视频与直播正常收益、免费整合包分发等社区使用。发行包内见 `META-INF/licenses/`。
- 仓库内迁入自 **Pigmee Craft（AE2 Lightning Tech Reborn）** 的普通猪咪部件（`pigmee/` 与对应资源）继续遵循上游 **GNU LGPL-3.0**，不受 MIT 许可覆盖；完整声明与许可原文归档于 [third_party/pigmee-craft/LICENSE.txt](third_party/pigmee-craft/LICENSE.txt)。
- 外部强制前置（LDLib2 / Kotlin for Forge / Lodestone）与可选联动（Patchouli / JEI / Curios / Jade）均由用户独立安装，本仓库与分发 JAR **不修改、不打包、不分发**其任何代码或素材；详见 [第三方声明与许可边界](THIRD_PARTY_NOTICES.md)。

本地工具记忆、构建产物、IDE 配置、本地审阅笔记与游戏运行目录均不得提交到仓库。
