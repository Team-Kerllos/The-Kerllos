# 荧红悬浊液

荧红悬浊液（`thekerllos:redglow_suspension`）是一种材料流体，由水中转化得到。

## 注册信息

| 项 | 值 |
| --- | --- |
| 流体 id | `thekerllos:redglow_suspension` |
| 中文名 | 荧红悬浊液 |
| 流体方块 | `thekerllos:redglow_suspension`（无物品形态，只能自然生成或指令放置） |
| 炼药锅 | `thekerllos:redglow_suspension_cauldron`（由装水的原版炼药锅转化，空桶可舀出一桶悬浊液） |
| 桶 | `thekerllos:redglow_suspension_bucket`（右键舀取 / 倒出） |
| 贴图 | `textures/block/redglow_suspension_still|flow`（32 帧动画，渲染不额外染色） |
| 主题色 | `0xFFF2D078`（供 UI 取用） |

## 来源：炼药锅中的转化

把**粘液球**与**充能萤红混合粉**同时丢到**装着水的原版炼药锅**附近，锅里的水会直接转化为荧红悬浊液（方块：`thekerllos:redglow_suspension_cauldron`，保持原有水位 level 1~3）：

- 每 10 tick 检查一次世界中加载的物品；
- 两种物品相距不超过 **2 格**，且转化目标为物品周围 **±2 格**内最近的水炼药锅；
- 转化消耗**各 1 个**物品，把该水炼药锅替换为荧红悬浊液炼药锅（水位不变）；
- 每次检查最多处理所有可配对的组；
- **往野外水域丢物品不会有任何反应**（环境投水制作已取消）。

荧红悬浊液炼药锅可以用**空桶**右键舀出一桶荧红悬浊液，锅变回空炼药锅。

## 桶

`thekerllos:redglow_suspension_bucket` 是标准原版桶行为：右键水源方块舀取，右键可放置的方块倒出；倒空后变回空桶。
