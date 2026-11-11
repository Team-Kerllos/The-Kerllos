# 第四态保密机制

第四态相关物品对「尚未知晓第四态」的玩家隐藏：JEI 物品列表里看不到，配方里若出现，悬浮窗简介只显示乱码。

## 玩家标记

| 项 | 值 |
| --- | --- |
| 存储 | 玩家持久化数据布尔值 `thekerllos:fourth_state` |
| 默认 | `false`（未标记） |
| 死亡/维度克隆 | 由 `PlayerEvent.Clone` 手动交接，不会丢 |

### 指令

```
/mana fourthstate                      查看自己是否已标记
/mana fourthstate get <玩家>           查看指定玩家
/mana fourthstate set <true|false>     设置自己（需要修改权限）
/mana fourthstate set <true|false> <玩家>   设置指定玩家
```

标记变化会立即推送到客户端，不需要重新登录。

## 物品范围

物品标签：`#thekerllos:fourth_state`

数据文件：`data/thekerllos/tags/items/fourth_state.json`

目前留空；后续第四态内容把物品 id 写进该标签即可自动获得隐藏与乱码行为。其它模组也可以用数据包往标签里加物品。

## 客户端表现

- **JEI 物品列表**：未标记玩家看不到标签内的物品；标记后立即恢复。
- **配方页**：JEI 的配方内容不随物品列表移除，所以配方里仍会出现该物品；但它的悬浮窗名称会保留、简介会被替换为两行乱码（`锟斤拷…` / `烫烫烫…`）。
- **任意悬浮窗**：未标记玩家在任何界面看向该物品，简介都会被乱码覆盖；标记后恢复正常。

## 实现位置

| 职责 | 类 |
| --- | --- |
| 标记与物品标签 | `mana/FourthState` |
| 服务端同步 | `network/FourthStateSyncService`、`FourthStateSyncPacket`（协议 4） |
| 客户端状态 | `client/ClientFourthState` |
| 悬浮窗乱码 | `client/FourthStateTooltip` |
| JEI 隐藏 | `compat/jei/FourthStateJeiPlugin`、`FourthStateJeiHider` |

## 注意

- JEI 只能按**物品类型**隐藏，不能区分同一物品的不同 NBT；因此判定用物品标签，而不是「携带 mana4」。
- 乱码只在客户端渲染层替换，物品本身、配方与数据都不受影响。
