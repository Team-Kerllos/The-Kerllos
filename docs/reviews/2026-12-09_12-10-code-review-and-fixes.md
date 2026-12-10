# 2026-12-09 ～ 12-10 代码审查、缺陷修补留痕与实机检查清单

- **归档日期**：2026-12-11
- **审查提交范围**：2026-12-09 21:03 ～ 2026-12-10 23:27 共 18 个提交（`e384f64` ～ `d7a81a2`，覆盖本源结晶与富集池堆肥/结晶固定投料、本源木烧炼与避免烧木炭、LDLib2 + Lodestone 升级为强制前置、虚无献祭台物理魔力脉冲 `VoidManaBurstEntity` 与 9×9×9 储罐检索、可选多方块「虚无献祭法阵」3×2×3 + JEI 3D 预览 + 1.5 倍死亡半径 + Lodestone 顶部立体旋涡特效）
- **审查模型**：**Gemini 4 Neon**（主会话字节码/源码实证复核 + `dsh-code-reviewer` 子智能体） × **Weave（DeepSeek V4.1 Flash）**（独立交叉审查，见工作区 `REVIEW_2026-12-10.md`）
- **修补模型**：**Gemini 4 Neon**

---

## 一、双报告交叉核验与全部修补明细

### 1. 已修补的 P0 ～ P3 缺陷

| 级别 | 缺陷描述 | 涉及文件 | 修补方案 |
| --- | --- | --- | --- |
| **P0 高** | 工作区根目录残留反编译 Mojang 源码目录 `net/minecraft/client/particle/{ParticleEngine,ParticleRenderType}.java`；`.gitignore` 未屏蔽 `net/`、本地参考素材、审核/交接工作区文档，存在误提交版权源码与过程文件风险 | `.gitignore`（已删除未入库目录 `net/`） | 彻底删除工作区残留 `net/` 目录；在 `.gitignore` 追加忽略 `/net/`、`/参考素材/`、`/AGENTS.md`、`/COMPATIBILITY_GUIDE.md`、`/PYTHON_MATERIALS.md`、`/HANDOFF.md`、`/REVIEW_*.md`、`/docs/ars-nouveau-magic-reference.md`、`/build-verify-build.log`、`/.dsh-pcl-launcher/` |
| **P1 中高** | `VoidManaBurstEntity.tickServer` 命中储罐后忽略 `result.tank.fill(...)` 返回值并直接播汇聚粒子与 `discard()`；刷怪塔同刻多死亡时多发脉冲会同时射向同一座临满储罐，或单发遇到仅剩不足 50 mB 空间的储罐时溢出魔力静默蒸发 | `AltarSacrificeEvents.java`、`VoidManaBurstEntity.java`、`AltarSacrificeGameTests.java` | 1) `AltarSacrificeEvents.resolveTarget` 统计献祭台周边在途 `VoidManaBurstEntity` 的目标魔力量，选罐时按 `当前存量 + 在途魔力 < 1000` 判定，同刻多死亡自动分流至其他空罐；<br>2) `VoidManaBurstEntity.tickServer` 检查 `filled = result.tank.fill(...)`，仅当 `filled > 0` 时在盖顶播放吸收粒子并扣减 `manaAmount`；若仍有余量，通过 `resolveRedirectTarget` 从盖顶改道飞向同范围内另一座无阻挡空罐（携带 `ignoredTankPos` 防二次擦碰原罐）；无备选罐时播放消散粒子再 `discard()` |
| **P1 中高** | `VoidManaBurstEntity` 跨未加载区块边界（9×9×9 跨区块时）在 `case UNLOADED` 直接 `discard()`，瞬时吞掉 50 mB 魔力；此外缺省速度手动 NBT 加载无兜底 | `VoidManaBurstEntity.java`、`AltarSacrificeGameTests.java` | `case UNLOADED` 改为原地暂停等待区块恢复（不推进位移、不吞魔，仍受 `MAX_LIFETIME_TICKS = 80` 兜底防泄漏）；`readAdditionalSaveData` 增加防御性零速度兜底，若加载后速度近零且 `targetTankPos != null` 则自动按目标重算速度 |
| **P1 中高** | `AltarSacrificeEvents.resolveTarget` 的锁定储罐快路径不复检 `hasClearPath`，玩家在已锁定储罐路径上建墙后会永久对着墙发射并撞碎，即使同范围内已有其他无阻挡储罐 | `AltarSacrificeEvents.java`、`AltarSacrificeGameTests.java` | 锁定储罐快路径先校验 `hasClearPath`；若被阻挡则转入候选扫描，存在无阻挡储罐时立即切换锁定并同步客户端；若范围内所有可用储罐均被阻挡则保留原锁定储罐以维持撞墙物理反馈 |
| **P2 中** | 虚无献祭法阵顶部旋涡粒子性能与客户端选项问题：`isFormed()` 走 `check()` 多做 4 次基座查询；每刻每座法阵重复 14 格校验并新建 `guardActor`；在场约 40 颗粒子每 4 刻各自再跑 14 格区块查表（>150 次/刻）；粒子全部 `.enableForcedSpawn()` 绕过距离裁剪与 `ParticleStatus.MINIMAL` | `VoidSacrificeCircleMultiblock.java`、`VoidSacrificeAltarBlockEntity.java`、`VoidSacrificeCircleClientEffects.java` | `isFormed()` 改为仅校验 10 块必选条目；成型状态缓存在 `VoidSacrificeAltarBlockEntity` 中并按 5 刻节流刷新；`guardActor` 改为 O(1) 读取 `altar.isRemoved() || !altar.wasClientCircleFormed()`（零区块查询，且仅在当刻生成粒子时创建）；增加 64 格相机距离裁剪与 `ParticleStatus.MINIMAL` 跳过 / `DECREASED` 减半微粒 |
| **P2 中** | `VoidSacrificeCircleClientEffects` 中 `VOID_TRANSLUCENT_NO_CULL` 与 `VOID_ADDITIVE_NO_CULL` 均为自定义 `ParticleRenderType`（不在 `ParticleEngine.RENDER_ORDER` 内），Forge 按随机 `System.identityHashCode` 排序导致每次启动半透明底盘与加色发光层绘制顺序不确定 | `VoidSacrificeCircleClientEffects.java` | 移除 `VOID_TRANSLUCENT_NO_CULL`，主水平半透明旋涡改用原版 `ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT`（固定排在所有自定义加色类型之前），并以 `±0.004` 错开生成 `UP_NORMAL` / `DOWN_NORMAL`（反向旋转）双面对贴，保证上下皆可见、无 z-fighting 且绘制顺序 100% 确定 |
| **P2 中** | `AltarSacrificeEvents.resolveTarget` 每次回退扫描执行 9×9×9 = 729 次 `BlockPos.betweenClosed` 逐格查表（无储罐时每 10 刻全扫一次） | `AltarSacrificeEvents.java` | 改为仅遍历覆盖 9×9×9 搜索盒的已加载区块（最多 2×2 个区块）的 `chunk.getBlockEntities().values()`，与 `onLivingDeath` 保持同一 O(区块BE数) 复杂度 |
| **P2 中** | `en_us.json` 缺失 3 个 `zh_cn.json` 新增本地化键：`entity.thekerllos.void_mana_burst`、`jei.thekerllos.void_sacrifice_circle`、`message.thekerllos.void_sacrifice_circle.incomplete` | `en_us.json`、`AltarSacrificeGameTests.java` | 补齐 3 个英文翻译键并增加回归测试锁死 |
| **P2 中** | `VoidSacrificeCircleMultiblock.ingredients()` 在移除 JEI 可选提示文案后仍将 4 座可选仪式基座列为必需 `INPUT` 材料，与 `VoidRitualArrayMultiblock` 按最低成型需求展示的口径不一致 | `VoidSacrificeCircleMultiblock.java`、`VoidSacrificeCircleCategory.java`、`AltarSacrificeGameTests.java` | `ingredients()` 调整为仅列出 3 项必选成型材料（5 磨制虚无黑曜石、4 埋核虚无沙、1 虚无献祭台），3D 预览仍完整展示 14 块（含 4 座可选基座），并加测试锁死 |
| **P2 中** | `mods.toml` 中 Lodestone 版本范围 `[1.20.1-1.6.4,)` 缺少上限且依赖注释混用英文 `Mandatory:` | `mods.toml` | 收紧为 `[1.20.1-1.6.4,1.20.1-1.7)` 并将两处前置注释统一为中文「必需依赖」 |
| **P2 低** | `BasinGameTests.compostableAndSourceCrystalFeedsAndLogExcluded` 15 刻延迟后严格断言 `amount == 55`，若恰逢主世界 1200 刻被动 `+1 mB` 触发会偶发片状失败（~1.25%）；`convertCompostable` 公开入口缺少内部 `!hasAnyMana` 守卫，`ICE_SHARD`/`SOURCE_CRYSTAL` 路径未优先检查自带魔力 NBT | `SourceEnrichmentBasinBlockEntity.java`、`BasinGameTests.java` | 将 `!hasAnyMana` 守卫下沉至 `convertFixedSourceFeed` 统一保护冰碎片/本源结晶/堆肥三类固定投料；`serverTick` 中冰碎片与本源结晶先走 `convertDrop`；测试断言放宽为 `55 || 56` 并新增直接调用拒绝带魔力物品回归断言 |
| **P3 低** | `VoidAbsorptionOptions.Deserializer.fromNetwork` 直接读 `scale` 浮点数缺少 `readableBytes()` 防御；`VoidSacrificeAltarBlockEntity.syncToClients()` 同时调 `sendBlockUpdated` 与全维度遍历手发 `ClientboundBlockEntityDataPacket`（双发包），`setHeld` 未防 `null` / 防外部修改 | `VoidAbsorptionOptions.java`、`VoidSacrificeAltarBlockEntity.java`、`AltarSacrificeGameTests.java` | `fromNetwork` 按 `buffer.readableBytes() >= Float.BYTES` 回退 `DEFAULT_SCALE`；`syncToClients()` 对齐 `VoidManaTankBlockEntity`/`SourceEnrichmentBasinBlockEntity` 仅走 `sendBlockUpdated` 经 `ChunkHolder` 单次广播给追踪区块的玩家；`setHeld` 防 `null` 并防御性 `.copy()` |
| **P3 文档** | `src/gametest/RUNNING.md` 测试计数与类分布停留在 100；`docs/void-ritual-array.md` 与 `docs/void-machines.md` 仍写 LDLib2 为可选及旧脉冲落点；`docs/enrichment-system.md` 第 21/88 行未同步固定投料与 `source_crystal` | `RUNNING.md`、`void-ritual-array.md`、`void-machines.md`、`enrichment-system.md` | 全部同步至 111 项测试、强制前置 LDLib2+Lodestone、脉冲改道/防死锁新机制与完整原料清单 |

---

### 2. 交叉实证中排除的误报（保持现状，未误改）

1. **脉冲 `Motion` 读档未持久化（排除，仅补防御性兜底）**：`javap -c` 反编译原版 `Entity.saveWithoutId` 与 `Entity.load` 证实，原版实体基类已自动保存和恢复 `"Motion"`（只要 `|v| ≤ 10.0`，本脉冲 `SPEED = 0.30` 完全满足）。仅在 `readAdditionalSaveData` 追加缺省零速度兜底以兼容 `/summon` 手动生成。
2. **本源压力板/按钮缺可燃性、木板衍生品缺燃料时间（排除）**：`javap -c` 核实原版 `FireBlock` 并不为橡木压力板/按钮注册可燃性；`AbstractFurnaceBlockEntity.getFuel()` 直接按 `ItemTags.PLANKS`/`WOODEN_STAIRS`/`WOODEN_SLABS`/`WOODEN_FENCES`/`FENCE_GATES`/`WOODEN_PRESSURE_PLATES`/`WOODEN_BUTTONS`/`SAPLINGS` 注入燃烧时间，已由 `SourceTreeGameTests` 实测锁死。
3. **熔炉烧炼配方 `result: { item, count }` 产出 4 / 2 个本源结晶（排除）**：`javap -c` 核实 Forge 47.3.0 `SimpleCookingSerializer.fromJson` 支持 `JsonObject` 并由 `AbstractFurnaceBlockEntity.burn` 按 `grow(count)` 正确累加。
4. **`logs_that_burn` 迁至 `logs` 避木炭（确认无副作用）**：本源木头/原木既不再烧出木炭，又保留了全部木质标签与燃料/营火兼容性。
5. **专用服务器 Dist 隔离（实证通过）**：`javap -v` 全量扫描本轮 9 个非 `client/` 类常量池，客户端类引用为 0；`VoidManaBurstEntity` 注册了 `NoopRenderer::new`，`LodestoneWorldParticleType` 为双端安全类型。

### 3. 公开发布前合规备忘（不阻塞当前私有开发）

- 本模组当前为 **Private 仓库 + MIT 许可（0.0.1 未发布）**，已将 **LDLib2（LGPL-3.0）** 与 **Lodestone（GPL-3.0）** 设为必需前置依赖（均由用户自行安装外部 JAR，本仓库不打包其源码或二进制）。
- **公开发布首个 Release 前须完成**：确认本模组对 Lodestone（GPL-3.0）的直接编译期强链接（如 `VoidSacrificeCircleClientEffects`、`LodestoneWorldParticleType`）的许可证兼容策略——要么以 GPL-3.0 兼容许可发布本模组（或将 Lodestone 渲染模块隔离为独立可选集成层），并在发布前同步更新 `LICENSE` 与 `THIRD_PARTY_NOTICES.md`。

---

## 二、自动验证结果（交付基线）

- **离线构建**：`gradlew build --offline` 通过，JAR 隔离检查无任何 `gametest` / `ability_arena` / `tree_arena` / `small_arena` / `tiny.nbt` 残留。
- **全量 GameTest**：`gradlew compileGametestJava runGameTestServer --offline` 全部通过，日志确认 **`All 111 required tests passed :)`**（在 108 项基线上新增 3 项回归测试并加固 1 项片状断言）。
- **测试实例安装**：已确认游戏关闭、备份旧包为 `.old-HHMM` 并覆盖至测试实例 `mods/thekerllos-0.0.1.jar`，SHA256 核对一致。

---

## 三、开游戏实机检查项目（逐项勾选）

### 1. 虚无献祭法阵（3×2×3）与 Lodestone 顶部旋涡（重点）
- [ ] **结构搭建与调试工具**：放一座虚无献祭台并在台面放上「虚无反应核心」，用「多方块调试工具」潜行右键献祭台 → 一键补齐 14 块结构（底层 5 磨制虚无黑曜石 `axis=y` + 4 埋核虚无沙、四角 4 座仪式基座），且台面上的反应核心原样保留。
- [ ] **可选基座与空气格**：拆掉 1～4 座四角仪式基座 → 顶部旋涡仍持续存在、法阵依然成型；在底层上方四边空气格填入任意杂方块 → 不影响成型。
- [ ] **Lodestone 顶部旋涡渲染（开/关光影 Oculus 均测）**：
  - 结构顶面上方 6 格处出现半径约 3 格的虚无深蓝（`#000080` → `#5E6FC9`）多层立体旋涡与环绕星点；
  - 从**上方俯视**与**下方仰视**主水平旋涡均清晰可见、无闪烁/破面，加色发光层始终叠加在半透明底盘之上；
  - 走到 **64 格以外** → 不再继续生成远距粒子；把视频设置「粒子效果」切到 **最少（Minimal）** → 顶部旋涡停止生成；切回「全部」恢复；
  - 破坏任意一块必选方块（如底层磨制虚无黑曜石或埋核虚无沙）→ 5 刻（约 0.25 秒）内顶部在场旋涡粒子全部干净消失。
- [ ] **1.5 倍死亡半径**：在距成型法阵 6～7 格处击杀生物 → 正常触发献祭脉冲；在 8 格外击杀 → 不触发。

### 2. 虚无献祭台物理魔力脉冲（重点：本轮核心修复）
- [ ] **直线传输与视觉落点**：台面放反应核心、9×9×9 范围内放虚无储罐，击杀生物 → 脉冲从台面悬浮核心沿直线飞向储罐盖顶，抵达后盖顶喷出汇聚粒子并 +50 mB；未触发献祭时平时汇聚粒子只在已锁定储罐盖顶生成，连线中间无杂粒子。
- [ ] **被墙阻挡自动换罐（本轮 P1 修复）**：锁定 Tank A 后在连线路径上砌石头阻挡，同时在 9×9 内放另一座无阻挡的 Tank B → 再次献祭（或等 10 刻刷新）应自动改锁并射向 Tank B，不再对着墙死锁。
- [ ] **仅有一座罐且被挡**：拆掉 Tank B 仅留被墙挡住的 Tank A → 脉冲仍发射并在石墙表面炸散消散、Tank A 不涨魔（保持物理撞墙反馈）。
- [ ] **同刻多死亡分流 & 临满储罐余量改道（本轮 P1 修复）**：
  - 放两座储罐，把 Tank A 灌到 950 mB、Tank B 为空，用群攻武器或指令同时击杀 2 只以上生物 → Tank A 补满 1000 mB，多余脉冲自动分流至 Tank B，不吞魔；
  - 把 Tank A 灌到 980 mB（剩 20 mB）、Tank B 为空，击杀 1 只生物 → 脉冲命中 Tank A 补满 1000 mB 后，可见剩余 30 mB 脉冲从 Tank A 盖顶改道飞向 Tank B，Tank B 涨至 30 mB。

### 3. JEI 3D 预览与英文语言切换
- [ ] **JEI 两个 3D 预览页**：分别对「虚无仪式台」和「虚无献祭台」按 U 查看用途 → 「虚无仪式阵」与「虚无献祭法阵」3D 预览页均正常打开，可拖拽旋转、滚轮缩放、逐层切换；「虚无献祭法阵」3D 场景显示 14 块，底部材料栏只列 **3 种必选材料**（5 磨制虚无黑曜石、4 埋核虚无沙、1 虚无献祭台）。
- [ ] **英文语言核对**：临时切换游戏语言为 English (US) → 检查 JEI 标题 `Void Sacrifice Circle`、实体名 `Void Mana Burst` 及法阵缺失提示无裸键名。

### 4. 本源结晶与富集池固定投料
- [ ] **烧炼本源结晶**：熔炉烧炼 1 个本源原木 → 产出 **4 个本源结晶**（不再产出木炭）；烧炼 1 个本源木头 → 产出 **2 个本源结晶**；去皮原木/木头同样生效。
- [ ] **富集池投料与防误吞**：
  - 投入本源结晶 → 每件 +25 mB 本源魔力；投入小麦种子/本源树叶等堆肥物 → 每件 +5 mB；投入本源原木/木板 → 不产魔、留在池中；
  - 用 `/mana` 给小麦种子或本源结晶注入虚无魔力（`mana2`）后丢进本源富集池 → 不被按 5 mB / 25 mB 误消耗。
