# 2026-12-08 代码审查、缺陷修补留痕与明日实机检查清单

- **归档日期**：2026-12-09
- **审查提交范围**：2026-12-08 全天 18 个提交（`c488fbb`、`7917b6a` 及 `07e2470` ～ `37f08ef`，覆盖虚无仪式阵、虚无沙抗爆与活塞防刷核、虚无黑曜石灵魂转化配方、本源树 1×1 / 2×2 自定义世界生成、本源树叶扩展连通支撑、本源木质全套衍生方块及 GameTest 提速）
- **审查模型**：**Gemini 4 Neon**（主会话字节码/像素/模拟实证复核） × **Weave（DeepSeek V4.1 Flash）**（独立交叉审查）
- **修补模型**：**Gemini 4 Neon**（凌晨批 `7917b6a` + 晚场批本轮提交）

---

## 一、双报告交叉核验与全部修补明细

### 1. 已修补的高 / 中危缺陷

| 级别 | 缺陷描述 | 涉及文件 | 修补方案 |
| --- | --- | --- | --- |
| **P0 高** | 虚无仪式台 17→9 槽位迁移映射错误：旧 7×7 菱形行序的中央 3×3 实为 `{3,4,5,7,8,9,11,12,13}`，旧外圈 8 槽为 `{0,1,2,6,10,14,15,16}`；早场 `7917b6a` 误留 `0..8`、弹 `9..16` | `DemoCraftingBlockEntity.java`、`DemoRegistryGameTests.java` | 引入 `LEGACY_CENTER_TO_NEW = {3,4,5,7,8,9,11,12,13}` 精确迁移旧中心物品到新 `0..8` 槽，旧外圈 8 槽转入 `pendingLegacyDrops`；保留 `onLoad()` + `server.execute` 延迟弹出机制（避免磁盘加载时 `level == null` 失效）及 `saveAdditional`/`onRemove` 双重兜底；补齐热加载与真实磁盘加载双路径映射测试 |
| **P1 中高** | 2×2 巨树上翘分枝与侧面原木树根忽略 `placeLog` 返回值，遇建筑墙体/实体方块阻挡后越墙生成悬空断枝、空中叶团与浮空树根；弯肘上折格朝向偏水平 | `SourceTreeTrunkPlacer.java`、`SourceTreeGameTests.java` | `placeAxisLog` 改为返回 `boolean`，分枝延伸任一步失败立即截断并仅在对应弯折处/上翘枝顶放置成功时添加 `FoliageAttachment`；弯肘上折格改为 `Direction.Axis.Y`；侧根遇阻立即 `break`；新增四面围墙+底格石块阻挡回归测试 |
| **P1 中高** | 本源木质全套（原木/木头/去皮/木板/楼梯/台阶/栅栏/栅栏门）与本源树叶缺少 Forge 世界内火焰可燃性注册；树叶与树苗缺少堆肥桶注册 | `TheKerllos.java`、`StrippablePillarBlock.java`、`SourceLeavesBlock.java`、`SourceTreeGameTests.java` | 按原版橡木/树叶参数覆写 `getFlammability` 与 `getFireSpreadSpeed`（原木/木头 `5,5`、木板类 `20,5`、树叶 `60,30`）；在 `FMLCommonSetupEvent` 的 `enqueueWork` 中向 `ComposterBlock.COMPOSTABLES` 注册 `source_leaves` 与 `source_sapling`（`0.3F`）；补齐可燃性、堆肥与熔炉燃料回归测试 |
| **P1 中** | `SourceLeavesBlock` BFS 将空气格也计入 `MAX_VISITED_NODES = 512` 配额，且每次 `randomTick` 分配多个 `BlockPos`/集合对象 | `SourceLeavesBlock.java` | 改用 fastutil `LongArrayFIFOQueue` + `LongOpenHashSet` 与单一 `MutableBlockPos`，`MAX_EXPANDED_LEAVES = 512` 仅计入实际展开的本源树叶节点；**不回写 `distance=6`** 以免破坏原版衰减 |
| **P1 中** | 本源树 GameTest 越出模板边界（1×1/2×2 树高 18～28 格而模板仅 7/9 格高）、巨树 6 种子扫描触发 8.6s tick backlog、5 项树/木质测试混在 `BasinGameTests`、`DemoRegistryGameTests` `diskPos` 擦边 | `generate_template.py`、`tree_arena.nbt`、`BasinGameTests.java`、`SourceTreeGameTests.java`、`DemoRegistryGameTests.java` | 新增 `tree_arena`（32×32×32）；拆分 6 项测试至独立 `SourceTreeGameTests`（巨树精简为 3 种子、严格自包含扫描、`timeoutTicks = 120`）；`diskPos` 内移至 `(11, 3, 9)` 避免擦边 |
| **P2 文档** | `RUNNING.md` 测试计数滞后、`docs/source-tree.md` 净空与侧根/木质说明不完整、`docs/void-machines.md` 缺灵魂转化说明 | `RUNNING.md`、`docs/source-tree.md`、`docs/void-machines.md` | 全线更新至 100 项测试与四档模板说明，补全木质生态与灵魂转化文档 |

### 2. 交叉实证中排除的误报与危险建议（保持现状，未误改）

1. **原木/去皮原木双层模型 Z-Fighting（排除）**：Python 像素 alpha 实测确认 `source_log/north.png` 与 `stripped_source_log/north.png` 在全部 12 个自发光结晶像素处 `base_opaque_at_crystal = 0`，底图已精确透明镂空，零共面重叠。
2. **本源木质熔炉燃料缺失（排除）**：`javap` 反编译 `AbstractFurnaceBlockEntity.getFuel()` 证实，原版燃料表直接按 `ItemTags.LOGS/PLANKS/WOODEN_*/FENCE_GATES/SAPLINGS` 注入，本模组已配全标签，原生全系可用作燃料（已加 `ForgeHooks.getBurnTime` 断言锁死）。
3. **树叶 BFS 成功后回写 `distance = 6`（驳回危险建议）**：原版 `LeavesBlock.updateShape → tick → updateDistance` 会在 1 tick 后刷回 `distance = 7` 并引发整片树冠雪崩式区块更新；屏蔽刷新则会造成砍树后永不枯萎，故严禁回写 `distance`。
4. **灵魂转化配方转化槽外物品（排除）**：父类 `ShapedRecipe.matches()` 强制配方区域外所有格子必须为空，不可能存在槽外灵魂沙/土；`ResultSlot.onTake` 字节码实证无刷物。
5. **2×2 破碎巨树误枯萎（排除）**：200 颗极端种子（`R=9, L=11, intact=false` + 3 格下垂叶）模拟实测 `trees_with_fail = 0`，优化空气格不占配额后余量更充裕。

---

## 二、自动验证结果（交付基线）

- **离线构建**：`gradlew build --offline` 通过，JAR 隔离检查无任何 `gametest` / `ability_arena` / `tree_arena` 残留。
- **全量 GameTest**：`gradlew compileGametestJava runGameTestServer --offline` 全部通过，日志确认 **`All 100 required tests passed :)`**。
- **测试实例安装**：已关闭游戏备份旧包并覆盖至测试实例 `mods/thekerllos-0.0.1.jar`，SHA256 核对一致。

---

## 三、明日开游戏实机检查项目（逐项勾选）

### 1. 本源树 1×1 与 2×2 生长与防穿墙（重点）
- [ ] **1×1 本源树**：在草方块上种 1 棵「本源树苗」并用骨粉催熟 → 树干高直 6–10 格（无顶端十字/X 状内撑）、脚下仍为草方块未变泥土、水晶簇树冠带 1–3 格下垂叶、树叶整体柔和自发光、静置数分钟不误枯萎。
- [ ] **2×2 本源巨树**：摆 2×2「本源树苗」用骨粉催熟多棵 → 树干高 9–15 格、底侧有 3–5 处 1–3 格高原木树根、4 格脚下仍为草方块；中上端可见水平伸出并末端上翘的分枝与小叶团，弯肘过渡处原木纹理自然（Y 轴），主干与枝顶无露骨。
- [ ] **分枝与侧根遇阻防穿墙（本轮核心修复）**：在 2×2 本源树苗周围紧贴地面放几块石头挡住侧根，并在距树干 3 格外砌一面石墙 → 催熟后检查：**墙体另一侧无穿墙悬空原木断枝、无空中孤立叶团，被石头压住的侧根位无浮空原木**。
- [ ] **砍树自然枯萎**：将一棵孤立 2×2 本源巨树的全部原木（含侧根与分枝）砍光 → 观察整片树冠（含最外圈下垂叶）正常自然枯萎并随机掉落本源树苗与木棍。

### 2. 本源木质全套、去皮、可燃、堆肥与燃料（重点）
- [ ] **外观与材质**：放置本源原木/木头/去皮原木/去皮木头（三轴放置），远近切换与光影下（若开光影）观察自发光本源结晶无闪烁/破面；检查木板、楼梯、台阶（含双层）、栅栏、栅栏门、压力板、按钮模型与连接正常。
- [ ] **斧头去皮**：用斧头右键「本源原木」→ 变为「去皮本源原木」并保持原朝向；右键「本源木头」→ 变为「去皮本源木头」并保持原朝向。
- [ ] **工作台配方**：验证 9 项本源木质工作台配方（原木→4 木板、4 原木→3 木头、4 去皮原木→3 去皮木头、楼梯/台阶/栅栏/栅栏门/压力板/按钮）均能正常合成且产出数量对齐原版。
- [ ] **火焰可燃性与蔓延（本轮修复）**：用打火石点燃本源原木、本源木板、本源栅栏与本源树叶 → 均能被火焰引燃、蔓延并烧毁（与原版橡木手感一致）。
- [ ] **熔炉燃料与烧木炭**：将本源原木放入熔炉烧炼栏 → 可烧成木炭；将本源原木、木板、台阶、树苗放入燃料栏 → 均可正常点火燃烧。
- [ ] **堆肥桶（本轮修复）**：手持「本源树叶」与「本源树苗」右键堆肥桶 → 均能正常投入并按 30% 概率抬升堆肥层数。
- [ ] **树叶采集**：剪刀与精准采集挖掘本源树叶掉落树叶自身；空手/普通工具挖掘概率掉本源树苗和木棍，不掉树叶块。

### 3. 虚无黑曜石灵魂转化与埋核虚无沙抗爆
- [ ] **灵魂转化合成**：工作台四角放灵魂沙或灵魂土（测试纯灵魂沙、纯灵魂土、混放以及堆叠 >1 连续合成）、四边青金石、中心黑曜石 → 合成出「虚无黑曜石」，对应角落的灵魂沙原地变为沙子、灵魂土变为泥土（堆叠 >1 时返还进背包或掉落在脚下），无刷物。
- [ ] **虚无黑曜石建筑配方**：验证虚无黑曜石楼梯、台阶、墙可在工作台正常合成。
- [ ] **埋核虚无沙抗爆与活塞防刷核**：在纯虚无沙与埋核虚无沙旁分别引爆 TNT → 纯虚无沙被炸毁，**埋核虚无沙完好无损（1200.0 抗爆）**；用活塞推拉埋核虚无沙不额外掉核心。

### 4. 虚无仪式阵、仪式台 GUI 与旧档迁移（如有旧 17 槽备份）
- [ ] **旧 17 槽存档升级（本轮 P0 修复，若有旧备份）**：载入旧 17 槽仪式台存档 → 旧中央 3×3 的 9 件物品原位无错位保留在新九宫格内，旧外圈 8 格物品全部自动弹出掉落且无丢失，日志有 `migrated legacy outer/overflow item` 记录。
- [ ] **调试工具与仪式阵**：潜行右键仪式台一键补齐多方块时，已存魔力的储罐与已放物品的基座均原样保留；拆剩 1 座储罐仍可开 GUI，拆至 0 座提示缺失；JEI 3D 预览旋转中心对齐、底部储罐显示数量 1。
