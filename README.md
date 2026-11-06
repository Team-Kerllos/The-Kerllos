# The Kerllos

一个由 AndrewNovKerllos 开发的 Minecraft Forge 1.20.1 模组。

## 项目状态

模组仍在开发中，目前包含冰之刃（蓄力发射冰弹）与古植之心（领域效果、农作物催熟）两件物品，并已加入凯尔洛斯创造栏。暂未发布正式版本。

## 玩法内容

- **冰之刃**：铁级剑，普攻附带冻结与缓慢；右键蓄力 0.8 秒召唤 4 颗环绕冰弹，蓄满后发射，再以每 2 tick 一发的间隔连射 10 发。冰弹命中后消失，将目标冻结进度固定为 140 并维持 3 秒，再次命中刷新时长，结束后恢复原版自然解冻；连射仅属于本次施法，不保存到物品 NBT。
- **古植之心**：右键展开半径 20 格的圆形领域，释放瞬间为自己与范围内非敌对生物施加生命恢复 V，为敌对生物施加中毒 II，均持续 15 秒，不附加凋零。已加载范围内的未成熟作物立即成熟。领域粒子高 15 格、持续 15 秒，由客户端本地生成；冷却 15 秒。

## 开发

版本、开发环境配置与目录结构见 [开发指南](DEVELOPMENT.md)。

## 许可与第三方声明

模组的原创代码与文档采用 [MIT 许可证](LICENSE)，© 2026 AndrewNovKerllos。构建出的 jar 内附带一份许可文本（`META-INF/licenses/thekerllos-LICENSE.txt`），Forge 元数据同样标注 `MIT`。任何复制或实质性引用，都必须保留 MIT 版权与许可声明。

[第三方声明](THIRD_PARTY_NOTICES.md)单独保留了 [Forge MDK 许可证](third_party/forge/LICENSE.txt)与 [Forge 致谢](third_party/forge/CREDITS.txt)，并说明了 Gradle Wrapper 与 Minecraft 依赖的归属。它们不会使模组原创代码变为 LGPL，也不会把 Forge、Minecraft、MCP 数据或他人作品重新按 MIT 授权。未来引入第三方代码或素材时，请先核实其条款并保留所有必需的署名。

本地工具记忆、构建产物、IDE 配置与游戏运行目录均不得提交到仓库。
