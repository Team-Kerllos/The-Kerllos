# 异构蜜脾（Isomeric Honeycomb）

异构蜜脾（`thekerllos:isomeric_honeycomb`）是来自自然生成蜂巢的特殊素材物品。

## 注册信息

| 项 | 值 |
| --- | --- |
| 物品 ID | `thekerllos:isomeric_honeycomb` |
| 中文名 | 异构蜜脾 |
| 英文名 | Isomeric Honeycomb |
| 战利品修改器 | `thekerllos:isomeric_honeycomb`（挂载于 `minecraft:blocks/bee_nest`） |

## 掉落规则

- **仅限自然生成的蜂巢（`minecraft:bee_nest`）**：人造蜂箱（`minecraft:beehive`）不掉落；玩家或实体经放置事件放下的蜂巢会在方块实体持久化数据写入 `thekerllos:player_placed = true`，破坏时不掉落。
- **结算时机**：通过 Forge 全局战利品修改器（`IGlobalLootModifier`）在蜂巢实际被移除并生成战利品时触发。要求原蜂巢方块实体已移除，且与掉落位置及世界一致。仅用 `/loot mine` 查询仍在原位的蜂巢或缺失方块实体时，不会发放蜜脾或消耗保底；若破坏被其他模组事件取消、工具 `onBlockStartBreak` 拦截、或世界关闭了 `doTileDrops`，均不会掉出异构蜜脾，也不会消耗首次保底。
- **不掉落且不消耗保底的情况**：创造模式破坏、精准采集（Silk Touch）破坏、放置过的蜂巢、人造蜂箱、关闭 `doTileDrops`。
- **真实玩家首次保底**：每名真实玩家首次合格破坏自然蜂巢必定掉落 **1 个**异构蜜脾，并在玩家持久化数据写入 `thekerllos:isomeric_honeycomb_first_claimed = true`（随死亡重生与跨维克隆保留，不可通过死亡重置）；此后每次合格破坏有 **25%** 概率掉落 1 个。
- **自动化破坏（`FakePlayer`）**：允许机械破坏器等 `FakePlayer` 破坏自然蜂巢并直接按 **25%** 概率掉落，但**跳过首次必掉保底**（且不写入保底标记）。
