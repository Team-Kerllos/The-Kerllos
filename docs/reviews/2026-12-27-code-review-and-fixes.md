# 2026-12-27 蚀刻台 M3.1～M3.7、无序系列、聚魔水晶与衍构线 M3.8 代码审查与修补记录

- **审查范围**：`cd001ed..b44e5ae`（2026-12-26 ～ 2026-12-27 共 11 笔提交：蚀刻台 M3.1～M3.4 九武器通用刻印与五档数值、M3.5 无序系列与荧红结晶块、M3.6 聚魔水晶与蚀刻基座、M3.7 无序结晶分级计费与源质果/果汁洗净返瓶、M3.8.1～M3.8.3 衍构解离机/闪长合金/衍构储罐与单元及站罐充能；修补基于 `02f5abc` 之后合并落地）
- **审查与修补模型**：`Gemini 4 Neon`
- **日期**：2026-12-27

---

## 一、已修补问题清单（1 P0 / 3 P1 / 6 P2 / 5 P3，共 15 项）

| 编号 | 分级 | 问题与定位 | 修补方案 |
|---|---|---|---|
| P0-1 | P0 | `CastStats.launch()` 在负弹射物速度净值 `<= -100%` 时调用 `shot.discard()`，调用方（`TidalOathItem`、`FateCrossbowItem`、`BladeAbilityManager`、`UsurperItem`）未判 `isRemoved()` 导致投掷「潮汐之誓」永久吞毁成品武器、逆命之弩发射瞬间误判射失反噬 | 将 `CastStats.launch()` 弹射物初速度倍率保底设为 `Math.max(0.1D, 1.0D + pct("velocity"))`，不再提前 `discard()` 实体，彻底消除吞武器与误判射失 |
| P1-1 | P1 | `DomainParticles.valid()` 与 `DomainSigilRenderer.valid()` 仍硬编码旧上限 `duration <= 300`、`radius <= 20` 及 `expandTicks <= duration`，给古植之心蚀刻任意增半径/增时长或短时长刻印均使客户端静默丢包、领域视觉完全隐形 | 放宽两处客户端接收器安全上限至 `duration <= 6000`、`radius <= 128`，并在 `DomainExpansionManager.ActiveDomain.packet()` 中将 `expandTicks` 夹紧至 `Math.min(EXPAND_TICKS, Math.max(1, duration))` |
| P1-2 | P1 | `EtchingTableBlock.TableEntity.isLeftSlotFuel()` 放行携带单系 `mana3` 的衍构魔力储罐与单元，`tickLeftSlotFuel()` 抽干后执行 `left.shrink(1)` 永久销毁容器；抽干虚无魔力储罐后残留 `{mana2: 0}` 脏 NBT 破坏堆叠 | 在 `isLeftSlotFuel()` 显式排除 `CONSTRUCTION_TANK_ITEM` 与 `CONSTRUCTION_CELL`；非本源分支统一保留全部储魔容器，抽干归零后调用 `clearZeroedManaTag()` 清理冗余 `thekerllos:mana` 标签 |
| P1-3 | P1 | 无序珍珠 5 秒强制回溯存在下线重登取消绕过、垂直高抛双珠覆写回溯原点、躺床回溯未退出睡眠、`LivingDeathEvent` 优先级过高、未校验旁观模式与缺少 `EntityTeleportEvent` 钩子等漏洞 | `DisorderPearlRecallManager` 新增 `PersistentData` 跨下线/重登持久化与剩余刻数恢复（接入 `TheKerllos.ServerEvents.onLogin/onLogout`）；`schedule()` 保留最早初始原点防双珠覆写；回溯前补 `stopSleeping()`；`onLivingDeath` 改为 `EventPriority.LOWEST`；离线兜底仅限 `FakePlayer`；`ThrownDisorderPearl.onHit()` 补 `!player.isSpectator()` 与 `EntityTeleportEvent` |
| P2-1 | P2 | `CastStats.paid()` 回流（`refund`）无实扣封顶且未校验单系有效上限与全局 `playerMax`，四阶段武器叠超 100% 时可无限刷魔并永久突破 20000 总上限 | 将回流量封顶于实扣 `paid`，写入目标同步夹紧至 `Math.min(effectiveCapacityOf, Math.max(0, playerMax - totalExcept))` 并调用 `ManaSyncService.sendIfChanged()` |
| P2-2 | P2 | `ranks_v5.json` 法护 Ⅳ（`absorb = 22`）在 `CastStats.paid()` 整除 4 换算 `ABSORPTION` 等级时仅给 20 点护盾，且缺少负 amplifier 保护 | 按 `Math.max(0, (absorb + 3) / 4 - 1)` 计算等级并在施加效果后将新增护盾量精确钳制为 `Math.max(before, absorb)`，杜绝少给护盾与等级下溢 |
| P2-3 | P2 | `SoulVortexEntity` 未在 `addAdditionalSaveData` / `readAdditionalSaveData` 中持久化同步字段 `EXTENT`，区块重载或读档后掌魂漩涡刻印半径复位为 15 格 | 在 NBT 中保存并恢复 `Extent`（校验有限且非负，旧档缺键时从已持久化的 `CastStats` 重算） |
| P2-4 | P2 | 含魔蚀刻台挖起再放回时 `BlockItem.updateCustomBlockEntityTag()` 后未发送客户端更新包，光球与聚魔水晶粒子连线停留在空台态 | 在 `EtchingTableBlock.TableEntity.serverTick()` 消费 `pendingLoadReconcile` 后无条件调用 `table.sendUpdate()` |
| P2-5 | P2 | `EtchingTableGuiBridge` 对未解锁第四态返回 `-1` 导致 `ManaBarView.buildTooltipLine()` 先命中 `attr == null` 分支，`???` 乱码提示成为不可达死代码 | 保持服务端线缆脱敏不发送 `MANA4` ID，将 `buildTooltipLine()` 改为先判 `current <= 0` 显示空槽，再对 `attr == null || (attr == MANA4 && !fourthKnown)` 显示混淆乱码提示 |
| P2-6 | P2 | `recipes/source_fruit_juice.json` 使用原版 `minecraft:crafting_shapeless`，为全库唯一未接入魔力守恒的配方 | 将 `"type"` 改为 `"thekerllos:mana_inheriting_shapeless"` |
| P3-1 | P3 | `EtchingTableBlock.TableEntity.tickLeftSlotFuel()` 在 `while` 循环内逐件调用 `injectMana()`，投入整组结晶时单刻触发多达 64 次块事件包与 128 次标脏 | 在循环内累加 `totalDrained`，循环结束后一次性调用 `injectMana()`，并拆分 `addTableManaQuiet()` 消除重复标脏与重复发包 |
| P3-2 | P3 | `EtchingTargets.ETCHABLE_TARGETS` 标签扩展与 `InscriptionPool.FLAGS` 硬编码 9 武器白名单脱节，外部/新增可蚀刻物品陷入「可放入中槽但永不出盘」 | `InscriptionPool.forItem()` 对通过 `EtchingTargets.isEtchable()` 但未列于 `FLAGS` 的物品按基类推断兜底能力并开放 `*` 通用池 |
| P3-3 | P3 | `EtchingTableGuiBridge` 确认预览的同名合并过滤未区分数值版本，且 `InscriptionPool.PATTERNS` 仅缓存最新版模板 | `InscriptionPool` 增设按 `version + ":" + id` 索引的 `VERSIONED_PATTERNS`，`InscriptionRanks.Group` 增加 `version()` 并在预览与描述格式化中按 `(version, base)` 精确匹配 |
| P3-4 | P3 | `KerllosBladeItem.hurtEnemy()` 施加的近战缓慢仍为固定常量 `SLOWNESS_DURATION_TICKS`，漏接 `status` 刻印 | 改为 `CastStats.of(stack).ticks("status", SLOWNESS_DURATION_TICKS)` |
| P3-5 | P3 | 聚魔水晶 Ctrl+中键复制带 `BlockEntityTag.LinkedTable` 可能带入旧链接坐标；空衍构魔力储罐 `saveAdditional()` 无条件写入空 `MaterialMana` 造成挖起残留空 `thekerllos:mana` 标签 | `ManaGatheringCrystalBlock.setPlacedBy()` 清理残留 `linkedTable` 并重算链接；`ConstructionTankBlock.Tank.saveAdditional()` 仅在 `ManaStorage.total(mana) > 0L` 时写入 `MaterialMana` |

---

## 二、回归测试与验证结果

- 在 `DemoRegistryGameTests` 补充回归断言：极端负弹射物速度保底 10% 不销毁、回流实扣与全局 `playerMax` 双封顶、法护 Ⅳ 精确 22 点伤害吸收、`SoulVortexEntity` 读档保留 `Extent`、`source_fruit_juice` 接入 `ManaInheritingShapelessRecipe`、衍构储罐/单元拒入蚀刻台左槽及虚无储罐抽干清理零值 NBT。
- 在 `M35CrystalGameTests` 补充回归断言：无序珍珠高抛双珠二次 `schedule()` 保留最早初始原点，以及下线挂起、重登恢复待回溯任务。
- 构建与全量测试：`gradlew build --offline` 成功、`gradlew compileGametestJava runGameTestServer --offline` **118 / 118 全绿**（`All 118 required tests passed :)`）；成品 jar 检查 `gametest|ability_arena` **0 混入**，全部修改的非客户端类 `javap -v` 检查 **0 处** `net/minecraft/client/` 物理端泄露，`zh_cn.json` / `en_us.json` 均 369 键对称。
