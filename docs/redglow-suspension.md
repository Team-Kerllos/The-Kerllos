# 荧红悬浊液

荧红悬浊液（`thekerllos:redglow_suspension`）是一种材料流体，由「本源镶晶炼药锅」内的投水反应得到。

## 注册信息

| 项 | 值 |
| --- | --- |
| 流体 id | `thekerllos:redglow_suspension` |
| 中文名 | 荧红悬浊液 |
| 流体方块 | `thekerllos:redglow_suspension`（无物品形态，只能自然生成或指令放置） |
| 炼药锅 | `thekerllos:redglow_suspension_cauldron` 本源镶晶炼药锅（可存放任意流体，桶/管道可装可倒） |
| 桶 | `thekerllos:redglow_suspension_bucket`（右键舀取 / 倒出） |
| 贴图 | `textures/block/redglow_suspension_still|flow`（32 帧动画，渲染不额外染色） |
| 主题色 | `0xFFF2D078`（供 UI 取用） |

## 来源：本源镶晶炼药锅内的投水反应

把**粘液球**与**充能萤红混合粉**同时丢到**装着水的本源镶晶炼药锅**附近，锅里的水会变成**等量的荧红悬浊液**（锅及水位档位不变）：

- 每 10 tick 检查一次世界中加载的物品；
- 两种物品相距不超过 **2 格**，且反应目标为物品周围 **±2 格**内的本源镶晶炼药锅；
- 锅内必须是**水**（任意量）时才会反应；转换后保持原液量（mB 不变）；
- 转化消耗**各 1 个**物品，每次检查处理所有可配对的组；
- **野外水域与普通原版水炼药锅都不会反应**。

## 本源镶晶炼药锅

`thekerllos:redglow_suspension_cauldron` 是通用流体容器：

- 容量 **1000 mB**（对应原版炼药锅 3 档水位，满锅 = 3 瓶）；
- **可存放任意流体**（水、荧红悬浊液、四种魔力流体等），经 Forge 流体能力从任意面暴露；
- 内部液面渲染与原版炼药锅一致：三档水位高度（level 1/2/3），纹理取流体自身的 still 贴图并叠加流体 tint；
- 桶、流体容器、管道都可以装/倒；比较器按液量输出 1~15 信号。

## 桶

`thekerllos:redglow_suspension_bucket` 是标准原版桶行为：右键水源方块舀取，右键可放置的方块倒出；倒空后变回空桶。
