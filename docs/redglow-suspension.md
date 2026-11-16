# 荧红悬浊液

荧红悬浊液（`thekerllos:redglow_suspension`）是一种材料流体，由水中转化得到。

## 注册信息

| 项 | 值 |
| --- | --- |
| 流体 id | `thekerllos:redglow_suspension` |
| 中文名 | 荧红悬浊液 |
| 流体方块 | `thekerllos:redglow_suspension`（无物品形态，只能自然生成或指令放置） |
| 桶 | `thekerllos:redglow_suspension_bucket`（右键舀取 / 倒出） |
| 贴图 | `textures/block/redglow_suspension_still|flow`（32 帧动画，渲染不额外染色） |
| 主题色 | `0xFFF2D078`（供 UI 取用） |

## 来源：水的中和转化

把**粘液球**与**充能萤红混合粉**同时丢进水里，水方块会直接转化为荧红悬浊液：

- 每 10 tick 检查一次世界中加载的物品；
- 两种物品必须都**在水中**（或紧贴水面）且相距不超过 **2 格**；
- 转化消耗**各 1 个**物品，并把附近最近的一格**水源**替换为荧红悬浊液；
- 每次检查最多转化 1 组；一叠物品会逐件转化。

## 桶

`thekerllos:redglow_suspension_bucket` 是标准原版桶行为：右键水源方块舀取，右键可放置的方块倒出；倒空后变回空桶。
