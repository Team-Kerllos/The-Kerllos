# 2026-12-13 三方交叉代码审查（最优集）、缺陷修补留痕与实机检查清单

- **归档日期**：2026-12-14
- **审查提交范围**：2026-12-13 全天共 **12 个提交**（`3dee244..003bac0`：`842e77d`、`820f33c`、`4e98c00`、`5c74545`、`0ea6fb7`、`99e4311`、`f274c01`、`ce48514`、`7545ce6`、`00b8f18`、`a2765a1`、`003bac0`），覆盖虚无献祭法阵光影修复、异构蜜脾与自然蜂巢掉落、荧红结晶块材质/连锁结晶/粒子音效/采掘回收、虚无仪式阵顶部旋转法阵特效、古植之心地面符文旋转与上升换色侧壁粒子
- **三方独立审查模型**：
  - **OpenAI Codex（GPT-6 原审 / gpt-6.2-sol 重新出具）**（工作区 `REVIEW_2026-12-13_Codex.md`）
  - **Weave（DeepSeek V4.1 Flash）**（工作区 `REVIEW_2026-12-13.md`）
  - **Gemini 4 Neon**（Google Antigravity，工作区 `REVIEW_2026-12-13_agy.md` + 字节码/数值/像素交叉终审）
- **修补与交付模型**：**Gemini 4 Neon**

---

## 一、三方交叉核验最优集与全部修补明细

### 1. 已修补的 P1 ～ P3 真实缺陷（12 项）

| 级别 | 命中来源 | 缺陷描述 | 涉及文件 | 修补方案 |
| --- | --- | --- | --- | --- |
| **P1-1** | Codex + DSH + AGY | 异构蜜脾在 `BlockEvent.BreakEvent(LOWEST)` 内直接写保底标记并发放掉落物：若同优先级后续监听器取消破坏、工具 `ItemStack.onBlockStartBreak`（`ServerPlayerGameMode.destroyBlock` 偏移 92）返回 `true` 中止移除，或关闭 `doTileDrops`，均会导致未破块误发/白吞保底；另需明确 `FakePlayer` 自动化策略 | `TheKerllos.java`、`IsomericHoneycombDrops.java`、`global_loot_modifiers.json`、`isomeric_honeycomb.json`、`ItemAbilityGameTests.java` | 迁移掉落判定至 Forge `IGlobalLootModifier`（挂载于 `minecraft:blocks/bee_nest`，仅在偏移 215 `removeBlock` 成功后随战利品表执行），并在结算前显式检查 `GameRules.RULE_DOBLOCKDROPS`；真实玩家保留首次保底 + 后续 25% 与死亡克隆保留，自动化 `FakePlayer` 跳过首次保底直接按 25% 概率掉落；升级测试为真实 `ServerPlayer.gameMode.destroyBlock` + `ForgeHooks.onPlaceItemIntoWorld` 全链路覆盖全部 10 种场景 |
| **P1-2** | DSH + AGY | 古植之心侧壁半透明粒子预算过高：`ALL` 档 `budget=360`、`perDomain=144` × 寿命 `30–48` 刻（均寿 39），单领域稳态 ~5,616 颗、3 领域可达 ~14,040 颗（占满原版全局 `PARTICLE_SHEET_TRANSLUCENT` 16,384 上限的 86%），`MINIMAL` 档仍强驻 ~546 颗 | `DomainParticles.java` | `ALL` 档调整为 `budget=180` / `perDomain=56`、`DECREASED` 档 `80 / 32`、`MINIMAL` 档 `16 / 4`，并微调微粒尺寸（`0.21..0.34`）以维持植翠幕墙丰盈观感同时避免挤占全局半透明粒子池与光影掉帧 |
| **P1-3** | DSH（Codex 同核） | 23:40 补署名重写了 27 条历史提交并 force-push，导致工作区 `AGENTS.md` / `HANDOFF.md` 中旧哈希（`31a5351`、`6a8115d`、`bec520f`、`27e93d8`）全部失效 | 工作区 `AGENTS.md`、`HANDOFF.md`（不入库） | 同步工作区交接文档至新历史哈希（以 `git log` 为准）；提醒人工复核 9 条补署 `Gemini 4 Hydrogen` 的历史提交 |
| **P2-1** | Codex | `REDGLOW_CRYSTALLIZATION` 复用 7 参 `AbsorbParticle` 构造器触发原版随机初速度 + `dy+=0.1`，在 35 刻短寿命下 5 万次模拟仅 15.8% 粒子能进入 `<0.12` 汇聚范围（79.8% 首刻反而远离目标）；另缺少缺 sprite 告警日志 | `SourceAbsorptionParticles.java` | 仅为 `REDGLOW_CRYSTALLIZATION` 清零初速度（保留 `SOURCE_ABSORPTION` 与 `VOID_ABSORPTION` 原有弧线观感），汇聚率提升至 100.0%；同步补齐缺 sprite 一次性 `LOGGER.warn` |
| **P2-2** | DSH + AGY | `RedglowSuspensionBlock` 标记 `CRYSTALLIZING=true` 时附带无视觉变化的 `Block.UPDATE_CLIENTS` 造成双倍发包与流体网格重烘焙；大面积源头池波阵面同刻逐格发 12 粒子 + 1 声熄灭音造成爆音与网络包风暴 | `RedglowSuspensionBlock.java` | 标记 `CRYSTALLIZING=true` 改为 `Block.UPDATE_INVISIBLE \| Block.UPDATE_KNOWN_SHAPE` 消除无效客户端同步；增加单刻音效上限（4 次/刻）与粒子分层抽样上限（前 8 格 12 颗、第 9–24 格 4 颗），保留 8 刻逐格转化节奏 |
| **P2-3** | AGY | `redglow_crystal_block.json` 重复硬编码 `match_tool: #minecraft:pickaxes` 且缺 `explosion_decay`（全仓唯一特例），导致未打该标签的第三方模组镐/复合工具/钻头虽可镐速挖掘却零掉落 | `redglow_crystal_block.json`、`FluidGameTests.java` | 移除重复的 `#minecraft:pickaxes` 条件、补齐 `minecraft:explosion_decay`，与全仓其余 `requiresCorrectToolForDrops()` 方块一致；`FluidGameTests` 改走真实 `canHarvestBlock` / `isCorrectToolForDrops` 并新增第三方可镐挖工具回归断言 |
| **P2-4** | Codex + AGY | 两套顶部虚无法阵：① `ACTIVE_*` 64 项上限在 64 格距离裁剪之前登记，65 座同类结构时远处不可见法阵可挤掉近处主平面；② 视锥体裁剪盒 `bound = BASE_RADIUS + 0.6` 小于旋转方形角点（仪式阵 `5.1 < 6.65`）易在边缘斜视闪隐；③ 3 处客户端渲染类 `onLevelUnload` 误判 `Minecraft.getInstance().level` 可能残留旧 `ClientLevel` 强引用 | `VoidSacrificeCircleClientEffects.java`、`VoidRitualArrayClientEffects.java`、`DomainSigilRenderer.java` | ① 距离裁剪提前到 `ACTIVE_*` 登记之前（超 64 格直接移除不占位）；② 两处视锥体裁剪半径扩为 `BASE_RADIUS * 1.48d + 0.5d`；③ 3 处 `onLevelUnload` 统一比对 `activeLevel` / `currentLevel` |
| **P2-5** | AGY | `VoidRitualArrayMultiblock.isFormed` 直接调 `check()`，客户端每 5 刻固定扫满 118 格并分配 `CheckResult` | `VoidRitualArrayMultiblock.java`、`DemoRegistryGameTests.java` | 实现无分配短路版 `isFormed`：102 块必选通过后，16 个柱顶位命中第 1 座储罐即返回 `true`；补齐 0 罐/末位单罐与 `check()` 一致性断言 |
| **P2-6** | Codex + DSH + AGY | `domain_wall_particle.png` 与 `source_absorption_particle.png` Alpha 100% 一致（源自 `glintstone_spark.png` MIT），但漏记于 `THIRD_PARTY_NOTICES.md`；Lodestone 版本范围未同步上限 | `THIRD_PARTY_NOTICES.md` | 补录 `domain_wall_particle.png` 衍生说明（MIT），并同步 Lodestone 范围为 `[1.20.1-1.6.4,1.20.1-1.7)` |
| **P2-口径** | DSH | `REDGLOW_CRYSTAL_BLOCK` 世界光照为 0（仅模型金砂自发光），需确认设计口径并写明 | `docs/redglow-suspension.md`、`FluidGameTests.java` | 经用户确认保持世界光照为 `0`（与本源原木/树叶一致），已在文档写明并加 `getLightEmission == 0` 断言锁死 |
| **P3-1** | Codex | 两套顶部法阵使用 `now % 72000L` 计算旋转相位，每 1 小时在献祭主层产生 81.1°、仪式主层产生 36.5° 跳变 | `VoidSacrificeCircleClientEffects.java`、`VoidRitualArrayClientEffects.java` | 改为双精度时间并按各角速度独立 `Math.IEEEremainder(..., 2π)` 取模，彻底消除长时相位跳变 |
| **P3-2** | AGY + DSH | `src/gametest/RUNNING.md` L68 `DemoRegistryGameTests (6)` 描述漏写第 6 项测试；异构蜜脾缺少 `docs/` 玩法文档 | `src/gametest/RUNNING.md`、`docs/isomeric-honeycomb.md` | 补齐 `RUNNING.md` 描述并新增 `docs/isomeric-honeycomb.md` |

---

### 2. 对 Codex 6 项复核对象的回执结论

- **P1-01（确认 → 已修）**：`javap -c ServerPlayerGameMode.destroyBlock` 证实偏移 22/92/215 顺序，已迁至 `IGlobalLootModifier` 根治。
- **P2-02（确认 → 已修）**：`javap -c Block.dropResources` 证实 `getDrops` 先于 `RULE_DOBLOCKDROPS`，已在修改器入口显式守卫。
- **P2-03（确认 → 已修）**：独立 5 万次模拟复现 `15.8%` vs `100.0%`，已仅为 `REDGLOW_CRYSTALLIZATION` 清零初速度。
- **P2-04（确认 → 已修）**：已将 64 格距离筛选提前至 `ACTIVE_*` 登记之前。
- **P3-05（确认 → 已修）**：复算精确匹配 `81.1° / 36.5°`，已改双精度分相位取 `2π` 模。
- **P3-06（确认 → 已修）**：三方共同命中，已补录 `THIRD_PARTY_NOTICES.md`。

---

### 3. 经实证剔除的误报与负收益建议（保持现状，未误改）

1. **剔除 DSH P2-1（法阵 `finally` 漏恢复 `blend/shader` 污染后续阶段）**：`javap -p -c` 反编译 `LevelRenderer.renderChunkLayer`（偏移 789–793）与 `RenderStateShard.TRANSLUCENT_TRANSPARENCY` 实证，`AFTER_TRANSLUCENT_BLOCKS` 运行在 `RenderType.translucent()` 之内且退出后立刻调用 `clearRenderState()`（自动 `disableBlend` + `defaultBlendFunc`），我们设置的 `blendFuncSeparate` 与 `TRANSLUCENT_TRANSPARENCY` 字节级一致；提前 `disableBlend()` 反而会破坏同阶段后续监听器。
2. **剔除 DSH P2-2（在 `onRenderStage` 每帧复检 `isFormed` 消除 5 tick 延迟）**：中心方块被破坏时 `isRemoved()` 0 刻生效；外围方块 5 刻（0.25 秒）缓存是有意性能优化，放入 `onRenderStage` 会在 120 FPS 下造成 14,160 次/秒区块查表倒退。
3. **剔除 DSH P2-6（跨未加载区块恢复连锁）**：`docs/redglow-suspension.md` 已明文限定「连锁只处理已加载区块」，属有意性能边界。
4. **剔除 DSH P2-7 中「回改 `2026-12-12-full-review-fixes.md` 的 115→121」**：历史归档快照应保持当日基线，不事后篡改。
5. **三方共识排除的 5 项非问题**：`redglow_suspension.json` 子集属性匹配（实机日志 0 警告）、`redglow_crystal_block` 14 像素零 Z-Fighting、`DemoCraftingBlockEntity` 专用服 Dist 隔离安全、`EntityPlaceEvent` 无放置刷蜜脾、`redglow_suspension` 无无限水。

---

## 二、自动验证结果（交付基线）

- **离线构建与测试隔离**：`gradlew build --offline` 通过，JAR 测试隔离检查无 `gametest` / 模板残留，且 JAR 内 `THIRD_PARTY_NOTICES.md` 已含 `domain_wall_particle.png` 新条目。
- **全量 GameTest**：`gradlew compileGametestJava runGameTestServer --offline` 全部通过，日志确认 **`All 121 required tests passed :)`**（其中 `ItemAbilityGameTests` 异构蜜脾测试已升级为真实 `destroyBlock`/`BlockItem.place` 10 场景全链路验证，`FluidGameTests` 补齐光照与第三方工具断言，`DemoRegistryGameTests` 补齐 `isFormed` 短路校验）。
- **测试实例安装**：确认游戏已关闭，旧包已备份为 `.old-HHMM`，新包已覆盖至测试实例 `mods/thekerllos-0.0.1.jar` 且 SHA256 核对一致。

---

## 三、开游戏实机检查清单（逐项勾选）

### 1. 荧红悬浊液连锁结晶与荧红结晶块
- [ ] **触发与 8 刻逐格连锁**：用冰、浮冰、蓝冰、岩浆块接触荧红悬浊液源头 → 每 8 刻逐格扩散，触发块保留；**红色结晶粒子明显向方块中心汇聚**（不再四散飘飞）；构造 10+ 格连片源头池测试 → 熄灭音效清脆不爆音、无卡顿。
- [ ] **外观与光照**：荧红结晶块在暗处金砂呈视觉自发光，但周围方块光照亮度保持 0（不照亮环境），各面无 Z-Fighting 闪烁。
- [ ] **采掘回收**：木镐/铁镐挖掘速度与紫水晶块一致，普通镐掉 2–3 个萤红混合粉，时运 III 可出更多（上限 12），精准采集掉结晶块自身；空手/铁铲挖不掉落；第三方模组镐/钻头（若有）可正常掉粉。

### 2. 异构蜜脾（自然蜂巢掉落）
- [ ] **真实玩家首次保底**：在生存模式用普通工具/空手首次破坏自然生成蜂巢 → 必定掉 1 个「异构蜜脾」；之后继续破坏自然蜂巢呈约 25% 概率掉落；死亡重生后不会重新触发首保。
- [ ] **排除项**：人造蜂箱、精准采集、创造模式、玩家自己放下的蜂巢、关闭 `/gamerule doTileDrops false` 时破坏自然蜂巢 → 均不掉异构蜜脾且不消耗首次保底。
- [ ] **自动化测试（可选）**：用机械破坏器/部署器（FakePlayer）破坏自然蜂巢 → 按 25% 概率掉落且无首次必掉。

### 3. 虚无仪式阵 / 虚无献祭法阵顶部特效 & 古植之心领域
- [ ] **顶部法阵渲染与边缘视锥体**：在 9×7×9 虚无仪式阵（半径 4.5）与 3×2×3 虚无献祭法阵（半径 3.0）下抬头斜视，缓慢转动视角让法阵贴近屏幕边缘 → 四角完全离开画面前不提前闪隐；开/关 Oculus + Complementary 核对无频闪且透明度一致；切维（下界/主世界）往返正常渲染无残留。
- [ ] **古植之心领域**：右键施放 1–3 个领域，检查地面八角符文顺时针旋转与上升植翠侧壁微粒方向一致；观察 ALL / DECREASED / MINIMAL 三档粒子密度、帧率及附近富集池/献祭台粒子是否正常显示不被挤掉。
