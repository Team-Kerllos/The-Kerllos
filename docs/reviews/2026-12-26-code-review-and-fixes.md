# 2026-12-25 蚀刻台 M1/M2 与萤红结晶砂轮代码审查与修补记录

- **审查范围**：`4e11175..002b4c8`（2026-12-25 共 5 笔提交：三相/四相蚀刻台统一更名与双无色流沙魔力槽、蚀刻台 M1 闭环与引力法杖绑储罐、蚀刻台 M2 通用 18 刻印池与 `STAGE α/β/γ/ε`、萤红结晶砂轮与洗净重铸）
- **审查与修补模型**：`Gemini 4 Neon`
- **日期**：2026-12-26

---

## 一、已修补问题清单（1 P0 / 5 P1 / 5 P2 / 3 P3，共 14 项）

| 编号 | 分级 | 问题与定位 | 修补方案 |
|---|---|---|---|
| P0-1 | P0 | `EtchingTableGuiBridge.ACTIVE_BARS` 使用非线程安全 `WeakHashMap` 且服务端/客户端共用，单人共享 JVM 打开蚀刻台时与渲染线程 `updateBarFrame()` 并发读写引发 `ConcurrentModificationException` | 移除静态 `ACTIVE_BARS`，将左右 `ManaBarView` 仅在客户端（`isRemote`）挂在 `BoundUIHolder` 实例上，`VoidRitualTableScreenEvents` 传入当前 `menu` 驱动流沙帧 |
| P1-1 | P1 | `EtchingRuntimeEvents.onLivingHurt()` 在全伤害事件中反向减 `damageValue` / 额外 `hurtAndBreak`，导致「坚固框架」借技能/横扫免费修满武器、「脆裂纹/锋芒琉璃」被多段技能瞬间打爆武器 | 移除 `onLivingHurt` 耐久逻辑，新增 `ItemStackEtchingDurabilityMixin` 拦截真实 `ItemStack.hurt()` 调用 `EtchingRuntimeEvents.adjustDurabilityDamage()`，确保仅在真实耗耐久时按概率减免（不回修）或追加损耗 |
| P1-2 | P1 | 四款旧重铸台（`source/void/construct/four_phase_reforging_table`）及 `reforging_table` 方块实体删改后未注册 `MissingMappingsEvent` 重映射，旧存档丢方块与物品 | 在 `TheKerllos.ServerEvents.onMissingMappings()` 补齐 `BLOCK`、`ITEM`、`BLOCK_ENTITY_TYPE` 全量重映射至 `THREE_PHASE_ETCHING_TABLE` / `FOUR_PHASE_ETCHING_TABLE` / `ETCHING_TABLE_BE` |
| P1-3 | P1 | `RedglowGrindstoneLogic` 存在三处缺陷：合并魔力超上限回落丢弃副件魔力；允许空耗两件满耐久无附魔武器且静默抹除副件刻印；含诅咒附魔书被降级成带 `Enchantments` 的普通书并丢魔力 | 超上限直接返回 `Outcome.EMPTY`；拦截满耐久白板合并与双蚀刻合并，单侧蚀刻保留其刻印基底；有诅咒的附魔书保持为 `Items.ENCHANTED_BOOK`（`StoredEnchantments`）并保留 `thekerllos:mana` 与自定义名 |
| P1-4 | P1 | 萤红结晶砂轮本源仪式成品携带 2050 点本源，但无方块实体持久化，放置挖回即清零 | 为 `RedglowCrystalGrindstoneBlock` 增加无 tick 开销的轻量 `GrindstoneEntity`（`REDGLOW_CRYSTAL_GRINDSTONE_BE`）在 `setPlacedBy`/`getCloneItemStack` 持久化 `ItemMana`，并在 `loot_tables/blocks/redglow_crystal_grindstone.json` 通过 `copy_nbt` 完整还原 |
| P1-5 | P1 | `EtchingTableBlock.detonateMismatch()` 引爆前清空全部 3 槽直接蒸发中槽武器；非本源抽魔分支未豁免含液 `VOID_MANA_TANK_ITEM` 导致销毁储罐 | 引爆前缓存中槽与右槽物品并在 `level.explode()` 冲击波结束后安全弹出；非本源抽魔分支对齐 `SourceCarrier.drainOne()` 豁免含液虚无储罐销毁 |
| P2-1 | P2 | `EtchingTableBlock.TableEntity` 直接暴露原始 `ItemStackHandler`，漏斗可抽走中槽武器并向任意槽位交互 | 以 `automationHandler` 包装 `ITEM_HANDLER` 能力：仅允许向 `SLOT_LEFT` 插入、禁止外部自动提取 |
| P2-2 | P2 | `EtchingRuntimeEvents.onLivingDeath()`（胜利汲取）未校全局 `playerMax()` 四系总和上限 | 参照 `VoidSoulCrystalItem` 补 `ManaStorage.playerMax() - ManaStorage.totalExcept(...)` 截断并应用攻击源过滤 |
| P2-3 | P2 | `RedglowCrystalGrindstoneGuiBridge` 违规标注 `@Mod.EventBusSubscriber` 破坏 LDLib2 类隔离；砂轮输出槽客户端 `onTake()` 重算旧输入导致幽灵产物闪烁 | 将容器关闭返还监听迁入 `RedglowCrystalGrindstoneBlock.GrindstoneEvents` 按 `ModList.get().isLoaded("ldlib2")` 转发；客户端 `onTake()` 先清空输出槽等待服务端同步 |
| P2-4 | P2 | `EtchingData.generateValidPolarityLayout()` 25% 纯棋盘分支不含相邻 `+ +` 对，且负格数超过负面池容量（6 条）时同盘刷出重复刻印 ID | 统一基于砖墙模板变换并硬校验 `hasAdjacentPair(POSITIVE)` 与 `pos<=8, neg<=6, tradeoff<=4`，同时保证 3/4 格必含正负、至少一对相邻 `++` 且同盘 16 格刻印互不重复 |
| P2-5 | P2 | `EtchingRuntimeEvents.onLivingHurt()` 未过滤荆棘/火焰/摔落/虚空等非武器与自伤来源 | 新增 `isApplicableAttackSource()` 过滤环境/反伤/无视无敌伤害，受击增伤排除虚空与自伤 |
| P3-1 | P3 | `GravityStaffItem.useOn()` 未选罐且蚀刻台未绑定时客户端仍播放空挥手 | 未选罐且台未绑定时双端直接返回 `InteractionResult.PASS` |
| P3-2 | P3 | `EtchingTableBlock.TableEntity.sendUpdate()` 手动遍历全维度玩家列表发包 | 统一改为 `serverLevel.getChunkSource().blockChanged(worldPosition)` |
| P3-3 | P3 | `HANDOFF.md` 与 `src/gametest/RUNNING.md` 落后于蚀刻台与萤红结晶砂轮进展 | 同步更新两份文档与项目记忆库 |

---

## 二、回归测试与验证结果

- 在 `DemoRegistryGameTests.checkEtchingTableM1Mechanics` 中补充全套回归断言：异种爆炸中槽武器救援、漏斗自动化提取拦截、未绑定法杖返回 `PASS`、含液虚无储罐豁免销毁、40 盘随机棋盘相邻 `++` 与 16 格零重复断言、萤红结晶砂轮满耐久拦截/超上限拦截/带诅咒附魔书保魔与 `StoredEnchantments`、放置与战利品表挖回完整还原 2050 本源、以及 `ItemStackEtchingDurabilityMixin` 真实 `hurt` 减免且永不倒修断言。
- 构建与全量测试：`gradlew build --offline`、`gradlew runGameTestServer --offline`（105/105 全绿），成品 jar 专用服务端 Dist 隔离 0 泄漏、`gametest` 0 混入、`zh_cn`/`en_us` 342 条对称。
