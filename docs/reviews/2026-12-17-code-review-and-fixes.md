# 2026-12-16 / 12-17 双报告交叉审查与最优集修补记录

审查范围为上次归档（2026-12-15）之后的 **2026-12-16 至 2026-12-17** 全部未审查提交（`8f83910..259b815`，共 21 次增量提交，含 12-16 新增 3 条与 12-17 新增 18 条；所有提交署名均合规）。由 **Antigravity（Gemini 4 Neon）** 与 **DSH Weave（DeepSeek V4.1 Flash）** 各自独立只读审查后交叉核验取最优集，经用户确认两项行为决策后，由 **Gemini 4 Neon** 执行全部代码/资源修补、回归测试补充与离线全量验证。

## 1. 最优集修补明细

| 编号 | 级别 | 来源 | 项目 | 处理与验证 |
|---|---|---|---|---|
| **OPT-1** | P1 | Gemini 4 Neon | 副手持物阻断仪式台潜行取物 | 在 `DemoCraftingBlock` 新增独立命名的 `RitualTableEvents` 监听 `PlayerInteractEvent.RightClickBlock`：主手为空且台面已有待取产物时对主手放行 `Event.Result.ALLOW`，避免副手持盾牌/火把/引力法杖时原版跳过 `Block.use()`，且不劫持主手持引力法杖启动仪式。 |
| **OPT-2** | P1 | Gemini 4 Neon | `doTileDrops=false` 下静默吞没仪式物品 | 在 `DemoCraftingBlockEntity` 抽出 `spawnUnconditionalDrop`，替换 `DemoCraftingBlock.onRemove`、`DemoCraftingBlockEntity.dropRitualContents` 与 `RitualCrafting.finishRemainders` 中的 `Block.popResource`，与 `dropPendingLegacyDrops` 一致显式生成 `ItemEntity`，避免取消退料、拆台产物与溢出副产物被静默销毁。 |
| **OPT-3** | P1 | Gemini 4 Neon | 富集池绕过 `{mana1: 0}` 显式归零守卫 | `SourceEnrichmentBasinBlockEntity.convertFixedSourceFeed` 针对 `SourceCarrier.inherentSource > 0` 的物品（如本源结晶）统一拦截非空 `thekerllos:mana` 标签，与 `SourceCarrier.available`、`ManaConservation.addItemMana` 语义严格一致，杜绝显式归零本源结晶凭空产魔 25 mB。 |
| **OPT-4** | P2（用户决策） | DeepSeek V4.1 Flash × Gemini 4 Neon | 虚无仪式中途取消尝试退回柱顶储罐 | `RitualCrafting.start` 记录实际扣除的 `{tankPos -> amount}` 并随 `DemoCraftingBlockEntity` 写入 `"DrainedTanks"` NBT 持久化；中途拆换基座取消或直接拆台时调用 `RitualCrafting.refundTanks` 尽量退回原储罐（储罐缺失或已满时安全跳过），法杖 5 mB 启动费不退；同步更新 `docs/ritual-crafting.md`。 |
| **OPT-5** | P2 | Gemini 4 Neon | 仪式启动失败提示双语本地化 | 将 `RitualCrafting.start` 全部 9 处硬编码中文提示迁为 `message.thekerllos.ritual.*` 译文键并 1:1 补齐 `zh_cn.json` / `en_us.json`。 |
| **OPT-6** | P2 | Gemini 4 Neon | 充能萤红粉四侧受阻暂停扣费 | `SourceEnrichmentBasinBlockEntity.tryChargeRedglow` 改为扣费前先查 `findOutlet(0.45d)`，四侧全堵死时暂缓扣费、有空位再 `spawnAt`，与冰霜钢锭、本源树苗和含附魔建筑块保持一致。 |
| **OPT-7** | P2 | Gemini 4 Neon | 仪式阵客户端特效 `onLevelUnload` 误判 | `SourceRitualArrayClientEffects` 与 `VoidRitualArrayClientEffects` 的 `onLevelUnload` 改为比较 `event.getLevel() == activeLevel`（与 `DomainParticles` 一致），避免切维度时旧世界引用清理滞后。 |
| **OPT-8** | P2（用户决策） | DeepSeek V4.1 Flash × Gemini 4 Neon | JEI 仪式页魔力文案与文档基线同步 | 按用户要求保持 JEI 仪式页极简布局不变，仅将魔力消耗文案统一改为 `消耗魔力:%s`（英文 `Mana Cost:%s`）；移除 `docs/mana-conservation.md` 中的已失效历史哈希引用；同步更新 `src/gametest/RUNNING.md`、`AGENTS.md` 与 `HANDOFF.md` 至 155 项测试基线。 |
| **OPT-9** | P3 | Gemini 4 Neon × DeepSeek V4.1 Flash | 引力法杖 NBT 清理、储罐实扣兜底与粒子档位 | `RitualCrafting.start` 扣空法杖且其余三项为 0 时调用 `ManaConservation.clearManaTag` 避免残留 `{mana1: 0}`；`GravityStaffItem.finishUsingItem` 校验虚无储罐 `drain` 实际返回值；`RitualBeams.tick/burst` 尊重 `ParticleStatus.MINIMAL`。 |

## 2. 经实证核验排除的误报与保留设计

- **排除（误报）— DSH P1-1「魔力配方统计未消耗空槽可复制魔力」**：经 `javap -p -c` 反编译 Forge 1.20.1 映射 jar 实证，`ShapedRecipe.matches` 遍历整个合成格宽×高并对图案外/空格执行 `Ingredient.EMPTY` 校验（只匹配空栈），`ShapelessRecipe.matches` 强断言全部非空槽数等于 `ingredients.size()`。在空白格多放任何物品均会被 `super.matches` 直接拦截，不存在复制漏洞。
- **排除（误报）— DSH 子代理「`ChunkHolder.blockChanged` 永不同步 BE」**：DSH 主代理与我方均经字节码核验确认 `ChunkHolder.broadcastChanges` 下一 tick 会调用 `broadcastBlockEntityIfNeeded → getUpdatePacket()`，两类仪式方块实体均已覆写 `getUpdatePacket()`，客户端正常同步。
- **保留设计 — JEI 虚无仪式页不绘制 22px 箭头**：虚无 7×7 菱形最右格右缘位于 `x=139`，输出槽底框左缘位于 `x=149`，仅剩 10px 间距，强行绘制 22px 箭头会导致槽位重叠；维持 `if (source)` 仅在空间充裕的本源页绘制箭头。
- **在制改动隔离**：审查与修补全程未触碰工作区中尚未提交的 12 个炼药锅/物品材质在制文件（`blockbench/本源镶晶炼药锅.bbmodel`、8 张 `redglow_cauldron_*.png`、`heart_of_ancient_plants.png`、`kerllos_badge.png`、`frost_sword.png`），提交时仅暂存本次修补文件。

## 3. 回归验证与署名

- 新增 3 项服务端 GameTest（`VoidRitualGameTests.canceledVoidRitualRefundsTanksAndPreservesDrops`、`DemoRegistryGameTests.ritualTableOffhandBypassAndNoTileDropSafety`、`ManaConservationGameTests.zeroedSourceCrystalRejectedAndBlockedRedglowPauses`），并扩展 `LanguageResourceGameTests` 校验全部 9 条 `message.thekerllos.ritual.*` 译文键与 `消耗魔力:%s`。
- [GameTest 清单](../../src/gametest/RUNNING.md)由 152 项增至 **155 项**，`gradlew build --offline` 与 `gradlew runGameTestServer --offline` 全部通过（`All 155 required tests passed :)`）。
- 本次审查由 **Antigravity（Gemini 4 Neon）** 与 **DSH Weave（DeepSeek V4.1 Flash）** 完成；交叉核验、最优集修补与回归验证由 **Gemini 4 Neon** 完成。
