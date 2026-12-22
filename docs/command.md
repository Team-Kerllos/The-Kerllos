# 指令

本文档记录 The Kerllos 目前提供的全部指令及其用法。新增指令时请在本文件追加对应章节。

## 指令一览

| 指令 | 用途 | 需要的权限 |
| --- | --- | --- |
| `/mana` | 读取与调整玩家、物品的魔力值，管理天赋方向 | 查看默认 0，修改默认 2 |

目前只有 `/mana` 一条指令。

---

# /mana

`/mana` 读写魔力值。魔力值系统给每个玩家和每件物品各保存四个变量，界面与指令里统一称「魔力值」。

## 四个变量

| 标识符 | 中文名 | 说明 |
| --- | --- | --- |
| `mana1` | 本源之力 | 借世界已有资源、遵守魔力意愿的一派 |
| `mana2` | 虚无之力 | 从无至有、破坏规则的一派 |
| `mana3` | 衍构之力 | 拆解重组、以科技自动化收集的一派 |
| `mana4` | 第四态之力 | 制衡者消逝后的异常状态 |

数值都是非负整数。玩家的四项总和受配置上限约束（默认 20000）；物品默认没有总和上限。

## 权限

| 操作 | 需要的权限等级 | 配置项 |
| --- | --- | --- |
| 查看 | 默认 0 | `viewPermissionLevel` |
| 修改 | 默认 2 | `modifyPermissionLevel` |

权限等级 0 表示任何人可用，2 等同于 OP，4 为最高。

## 配置文件

首次启动后生成 `config/thekerllos.toml`：

```toml
# 修改数值所需的权限等级（0-4）。
modifyPermissionLevel = 2

# 查看数值所需的权限等级（0-4）。
viewPermissionLevel = 0

# 玩家单个变量允许的最小值。
playerMin = 0

# 玩家四项之「总和」上限。
playerMax = 20000

# 物品单个变量允许的最小值。
itemMin = 0

# 物品四项之「总和」上限；负数表示无上限。
itemMax = -1

# 装备魔力消耗与自然恢复配置（详见 docs/equipment-mana.md）
equipmentManaCostEnabled = true
equipmentManaCostMultiplier = 1.0
talentAffinityDiscount = 0.2
itemManaCostHalfSaturation = 1000
itemManaCostMaxDiscount = 0.3
manaRecoveryBase = 1
manaRecoveryPercent = 0.0025
```

改动后重启服务端生效。`/mana rules` 会直接打印当前生效的上下限。

## 玩家指令

```
/mana                                          查看自己的四项魔力值与总和
/mana get <玩家>                               查看指定玩家
/mana set <属性> <值> [玩家]                    把某一项直接设为指定值
/mana add <属性> <值> [玩家]                    增加
/mana sub <属性> <值> [玩家]                    减少（不会低于最低值）
/mana setall <mana1> <mana2> <mana3> <mana4> [玩家]   一次性设定四项
/mana reset <玩家>                             当前值与上限一起归零
/mana rules                                    打印当前配置的上下限与权限等级
```

未写 `[玩家]` 时目标是自己。

示例：

```
/mana
/mana set mana1 320
/mana add mana3 40
/mana sub mana2 10
/mana setall 300 200 100 0
/mana get Steve
```

## 上限指令

每项魔力有独立基础上限（`maxmana1-4`），可再叠加穿戴型增容装备的固定上限（四项总和不超过 `playerMax`，溢出直接抹除）。当前值永远不超过有效上限；调低上限或脱下增容装备会同步裁剪当前值。

```
/mana max                                查看自己的四项上限
/mana max get <玩家>                      查看指定玩家
/mana max set <属性> <值> [玩家]           把某一项上限直接设为指定值
/mana max add <属性> <值> [玩家]           提高上限
/mana max sub <属性> <值> [玩家]           降低上限（会裁剪当前值）
/mana max setall <mana1> <mana2> <mana3> <mana4> [玩家]   一次性设定四项上限
```

四项上限合计同样受玩家总和上限约束。原初徽章重铸写入的就是上限池，天赋跟随最高上限。

```
/mana max
/mana max set mana1 500
/mana max setall 100 40 60 0
```

## 恢复指令

```
/mana recover                     查看自己的自然恢复间隔（tick）
/mana recover <玩家>              查看指定玩家的自然恢复间隔
/mana recover set <tick> [玩家]   设置恢复间隔（1~72000，默认 20 = 每秒 1 次）
```

每次触发时，有效上限大于 0 的各属性分别恢复「基础保底（默认 1）+ 该系有效上限的 0.25%」，不超过各自有效上限与总上限。

```
/mana recover
/mana recover set 5
```

## 魔力扣除器（测试物品）

`thekerllos:mana_deducter` 是测试用物品：普通右键从四项魔力值各扣 10 点，潜行右键各扣 1 点；扣不动时提示「四项魔力值都已到最低，无法继续扣除」。用来肉眼观察 HUD 的差值区、验证每秒 1 点的自然恢复。物品模型暂时借用原版剪刀，不参与任何合成。

## 物品指令

物品的魔力值存在物品自身的 NBT 里，随物品一起移动、掉落和存档。

```
/mana item                                    查看主手物品
/mana item get [槽位]
/mana item set <属性> <值> [槽位]
/mana item add <属性> <值> [槽位]
/mana item sub <属性> <值> [槽位]
/mana item reset [槽位]
```

槽位写法：

| 写法 | 含义 |
| --- | --- |
| `mainhand`（默认） | 主手 |
| `offhand` | 副手 |
| `hotbar.1` ~ `hotbar.9` | 快捷栏第 1~9 格 |
| `container.0` ~ `container.26` | 背包格子 |

示例：

```
/mana item set mana1 120
/mana item add mana4 30 offhand
/mana item reset hotbar.3
```

## 转移指令

在玩家与物品之间搬运同一种魔力值，受来源余额和目标容量限制。数量指整次转移的总点数。同一堆内每件物品的魔力值一致，因此总量向下取为堆数的整数倍。比如一堆 2 件请求转移 5 点时，实际转移 4 点，每件变化 2 点。

```
/mana transfer to_item   <属性> <数量> [槽位]    玩家 → 物品
/mana transfer to_player <属性> <数量> [槽位]    物品 → 玩家
```

示例：

```
/mana transfer to_item mana1 50
/mana transfer to_player mana3 20 offhand
```

## 天赋指令

天赋来自原初徽章：使用后三项魔力上限被覆写为互不相等、每项保底 100、总和恰为 1000 的一组值，最高的一项决定天赋方向。

天赋存取值：

| 值 | 含义 |
| --- | --- |
| 0 | 未确定 |
| 1 | 本源 |
| 2 | 虚无 |
| 3 | 衍构 |

```
/mana talent <1|2|3> [玩家]    直接设定天赋方向
/mana talent reset <玩家>      天赋归零
```

`/mana talent reset` 同时会让原初徽章重新可用——徽章每个存档只能生效一次。

示例：

```
/mana talent 2
/mana talent 1 Steve
/mana talent reset Steve
```

## 第四态指令

第四态是保密机制：只有被标记「知晓」的玩家能看到第四态内容（JEI 物品列表与悬浮窗简介）。标记存于玩家持久化数据，死亡重生后自动交接。

```
/mana fourthstate                        查看自己的第四态标记
/mana fourthstate get <玩家>             查看指定玩家
/mana fourthstate set <true|false> [玩家]   设置标记（需要修改权限）
```

机制细节见 `docs/fourth-state.md`。

```
/mana fourthstate
/mana fourthstate set true
/mana fourthstate set true Steve
```

## 物品悬浮窗

带魔力值的物品在悬浮窗底部会显示加粗彩字，**只列出物品实际含有的属性**（值为 0 的属性不显示）；全部为 0 时不出现任何行：

```
本源之力:225      （玉绿）
虚无之力:11       （海军蓝）
衍构之力:40       （红）
第四态之力:7      （白）
```

## 返回值说明

- 修改成功会回显改动前后的数值与当前总和，例如 `Steve 本源之力：210 → 340（总 430 / 1000）`
- 超过总和上限会被拒绝，并提示还剩多少额度，例如 `无法执行：总和会超过上限 1000（其余三项已占 300，最多还能给 700）`
- 未知属性会提示可用标识符：`未知属性：mana5（可用 mana1 / mana2 / mana3 / mana4）`
- 目标槽位为空会提示 `该槽位没有物品：<槽位>`
