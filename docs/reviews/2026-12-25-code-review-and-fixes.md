# 2026-12-23 ～ 2026-12-24 双报告交叉审查与最优集修补记录

- **审查范围**：`33ddf4e..f40b67d`（2026-12-23 7 笔 + 2026-12-24 7 笔，共 14 笔提交）
- **审查模型**：`Gemini 4 Neon`（全量 14 笔） × `OpenAI Codex（gpt-6.3-astra）`（12-24 7 笔与 Forge 47.3.0 字节码实证）
- **修补模型**：`Gemini 4 Neon`
- **日期**：2026-12-25

---

## 一、已修补问题清单（P1–P3 最优集共 11 项）

| 编号 | 分级 | 问题与定位 | 修补方案 |
|---|---|---|---|
| OPT-1 | P1 | 高炉（`ManaInheritingBlastingRecipe`）与熔炉（`ManaInheritingSmeltingRecipe`）受原版 `AbstractFurnaceBlockEntity.canBurn/burn` 仅按 `isSameItem` 执行 `grow` 影响，连续烧炼不同魔力值原料时出现魔力复制或丢失 | 在 `ManaConservation.fitsFurnaceOutput()` 增加输出槽 NBT 与堆叠容量守卫（3 槽及以上真实熔炉/高炉槽 2 非空时要求 `ItemStack.isSameItemSameTags` 且未超上限，单槽查询兼容）；高炉与熔炉配方 `matches()` 仅校验输入原料守恒以保留 `cookingtime=100` 精确时长，`assemble()`（`canBurn`/`burn` 阶段）执行输出槽防混堆拦截 |
| OPT-2 | P1 | `CampfireBlockEntityMixin` 在 `@At("TAIL")` 调用 `SoulCampfireCooking.tick()` 再次 `progress[i]++`，导致烘烤耗时腰斩为 15 秒，且奇数进度（如 599）或超上限拦截时原版 `cookTick` 先走 `.orElse` 吐出生铁锭 | 将 Mixin 移至 `@At("HEAD")` 调用 `SoulCampfireCooking.beforeCookTick()`：普通刻交由原版单次 `+1`（精确 600 刻 / 30 秒），临近完成（`progress + 1 >= total`）时抢先结算产出魂焰锭并清槽；超上限拦截时回退至 `total - 2` 使原版 `+1` 后仍停在 `total - 1` 永不误弹 |
| OPT-3 | P1 | `SoulVortexEntity.detonate()` 遍历历史 `captured` UUID 未做距离校验，瞬移或脱离法阵的实体仍隔全维度受到 50 伤 | 在 `pullTargets()` 实时剔除脱出 `CAPTURED_KEEP_RADIUS`（19 格）的 UUID，并在 `detonate()` 对 `captured` 复验距离上限 |
| OPT-4 | P2 | `SoulCampfireCooking.onRightClickSoulCampfire` 未排除旁观模式（Forge 在 `ServerPlayerGameMode.useItemOn` 判 `SPECTATOR` 前发事件） | 入口增加 `event.getUseBlock() == Event.Result.DENY \|\| event.getEntity().isSpectator()` 拦截 |
| OPT-5 | P2 | 创造栏 `TheKerllos.java` 中 `VITALITY_INGOT` 仍为裸物品（0 本源），与仪式/JEI 标准值（25 本源）不一致 | 改为 `RitualRecipe.VITALITY_INGOT.baseResult()` |
| OPT-6 | P2 | `ReaperItem.onLivingDrops` 灵魂摄取在 `LOWEST` 优先级无差别清空首领掉落，且未校验 `source.getDirectEntity() == killer` | 排除 `#forge:bosses` 与远古守卫者（`ReaperItem.isSoulHarvestExcluded()`），并将非漩涡触发收紧为近战主手持镰（`source.getDirectEntity() == killer`） |
| OPT-7 | P2 | `SoulVortexEntity.isEligibleTarget` 未豁免同队与己方驯服宠物，且客户端粒子每刻无视距离固定生成 111 枚 | 增加 `owner.isAlliedTo()` 与 `OwnableEntity`（含狼/猫/鹦鹉/马等己方与同队宠物）豁免；`spawnVortexParticles()` 按距玩家距离（26 格/56 格）分级降频与降密 |
| OPT-8 | P2 | JEI「本源仪式合成」对生机锭的 4 颗不消耗绿宝石无悬停说明 | `RitualCategory.setRecipe()` 对 `remainders` 同槽保留物品附加悬停提示 `jei.thekerllos.ritual.retained`（中英双语同步） |
| OPT-9 | P3 | `RitualRecipe.baseResult()` 未排除同槽保留物 `remainders`，未来新增含魔保留催化剂时会导致标准魔力双算 | `baseResult()` 按槽位排除同槽保留物，与 `RitualCrafting.start()` 保持一致口径 |
| OPT-10 | P3 | `AltarSacrificeEvents.tryDropVoidSoulCrystal()` 未检查 `GameRules.RULE_DOMOBLOOT` | 补齐 `RULE_DOMOBLOOT` 校验（按用户确认保留无储罐时核心感应死亡也可按 1% 掉落） |
| OPT-11 | P3 | `src/gametest/RUNNING.md` 及工作区交接文档测试总数落后于实际 105 项 | 同步更新 `src/gametest/RUNNING.md` 与工作区 `AGENTS.md` / `HANDOFF.md` |

---

## 二、回归测试补充与验证

- `VoidRitualGameTests.moltenGoldBlastingCrystalDropAndAllWeaponRitualsAudit`：补真实高炉正序/逆序/同值叠堆/取走复烧与普通熔炉异魔力防混堆、`doMobLoot=false` 献祭台魂晶拦截、创造栏生机锭 25 本源及 `RitualRecipe.baseResult()` 同槽保留物排除断言。
- `DemoRegistryGameTests.soulCampfireCooksIronIngotIntoSoulFlameIngot`：补旁观模式拦截、第 300/599/600 刻精确计时、同灶混烤普通食物、599 临界重载与熄灭复燃、超 `itemMax` 拦截不吐铁断言。
- `ReaperGameTests`：补首领（凋灵/远古守卫者）灵魂摄取排除、同队与驯服狼/马豁免、掌魂漩涡中途瞬移逃离免伤断言。
- 构建与全量测试：`gradlew build --offline`、`gradlew runGameTestServer --offline`（105/105 全绿），并复核成品 jar 专用服务端 Dist 零泄漏与 `gametest` 零混入。
