# 物品能力 GameTest 回归测试

此目录只属于 `gametest` sourceSet。普通 `runClient`、`runServer`、`runData` 的 mod sources 只有 `main`；仅 `runGameTestServer` 加载测试类和结构。发布 `jar` 不包含测试类、测试观察器或测试结构。

## 运行

在仓库根目录使用 JDK 17：

```powershell
$env:JAVA_HOME = 'D:\'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat compileGametestJava runGameTestServer --offline
```

依赖未缓存时移除 `--offline`。独立工作目录为 `run-gametest/`；其世界、日志与生成文件不应提交。首次运行如服务器要求接受 EULA，应由开发者自行阅读并确认。

预期：执行全部 135 个 `thekerllos` 命名空间测试（装配阵使用独立批次，断言与覆盖范围完整），全部通过，GameTestServer 自动退出，Gradle 成功结束。日志位于 `run-gametest/logs/latest.log`。仅编译成功不能代替 GameTest 通过。判定以日志中的 `All N required tests passed` 行为准（服务端崩溃不会传播退出码）。`runGameTestServer` 启动前会自动清理 `run-gametest/world/entities` 与 `playerdata`（保留已生成的区块缓存以避免重复生成出生点），并保持异步写盘与关闭版本检查。连续本地迭代时可追加 `--daemon -x downloadAssets -x extractNatives` 复用 Gradle 进程并跳过已缓存资源校验（交付或装 jar 前执行 `.\gradlew.bat --stop` 关闭残留 daemon）。

构建发布包后可检查测试隔离：

```powershell
D:\bin\jar.exe tf build\libs\<实际发布jar文件名>.jar |
    Select-String 'gametest|ability_arena'
```

预期无输出。不要把 `src/gametest` 添加到 `sourceSets.main` 或 common run 的 sources。

## 覆盖与预期

灵魂献祭测试覆盖虚无黑曜石底座和 JEI 材料、核心与结构门禁、取消死亡、半径和灵魂类型过滤、四座基座批量转化以及魔力守恒。

| 测试 | 实际动作与断言 |
| --- | --- |
| `voidBladeConsumesOnlyMarksWithinTenBlocks` | 检查近战标记、右键瞬发与冷却期内拦截、20 格球形边界、冷却、湮灭的周期扣血（每 1.5 秒 20%）和无视抗性与吸收生命的到期伤害。 |
| `annihilationLevelAndRemoval` | 检查湮灭 II 自然结束的 20% 最大生命值伤害，提前解除时无到期伤害。 |
| `iceBoltDisappearsOnBlockImpact` | 向石墙发射真实冰弹，由 ServerLevel 推进碰撞，三 tick 后必须销毁。 |
| `iceBoltDisappearsOnEntityImpact` | 向无 AI 的猪发射真实冰弹，必须伤害目标、开始完全冻结并销毁冰弹。 |
| `switchingHotbarCancelsAllOrbiters` | 连续三轮通过 Item.use 蓄力，再走实际切槽包处理路径；共生成12个环绕弹，最终全部销毁，不手调 releaseUsing。 |
| `changingSelectedStackIsCaughtByServerTick` | 直接变更selected绕过停止回调，真实服务器tick仍须回收四个环绕弹，且等待超过蓄力时长后不能产生后续发射。 |
| `fullChargeLaunchesFourAndTenFollowups` | Item.use 后推进原生玩家 tick，原始四弹必须发射而非被取消；发射后切槽仍完成10发连射；实际实体生成事件总计14弹，后续各相隔2服务器 tick。 |
| `iceBoltFreezeHolds140ForSixtyTicksThenThaws` | 真实冰弹碰撞猪后，于同次 ServerTick END LOWEST 开始观测60 tick 有效窗口内始终140，窗口后自然解冻，不改变普攻语义。 |
| `heartMaturesCropsAndAppliesOnlyIntendedEffects` | 一次使用使圆内新小麦成熟；圆外角落作物不变、生物不获恢复；本人及猪恢复V 60 tick，苦力怕中毒II与凋零II均60 tick，冷却生效；25 tick 后脉冲再次刷新效果。 |
| `domainPacketRoundTripsIncludingCancellation` | 实际编码解码活动包和 duration=0 取消包，核实 UUID、维度、负数/小数坐标、64位开始时间、时长、半径、高度、扩张时间和完全消费字节；ByteBuf 在 finally 释放。 |
| `heartWitherDamagesPoisonImmuneZombifiedPiglin` | 对真实僵尸猪灵施法，保留其原版中毒免疫，但凋零II为300 tick，45 tick后确实扣血；用圆外同种生物、无AI/无重力/遮阴环境排除其他伤害。 |
| `everyRegisteredItemHasChineseAndEnglishNames` | 读取实际main资源中的zh_cn/en_us JSON，遍历全部ITEMS注册检查真实getDescriptionId均有非空翻译；冰剑键必须为ice_blade，中文值必须为冰之刃，旧kerllos_blade键不得残留。 |
| `curseSmokePacketRoundTripsIncludingRemoval` | 实际编码解码烟雾活动包及expiresAt=0移除包，验证目标UUID、实体ID、维度与64位截止时间；完全消费字节，finally释放ByteBuf。 |

古植之心领域持续 300 tick，每 20 tick 脉冲一次 60 tick 效果；首次脉冲在 use 内同步施加，测试在 use 返回后、原版扣减前检查。选择苦力怕验证中毒，因为原版亡灵免疫中毒；测试不要求突破原版效果免疫。

全部 135 个测试按类分组（上表示例已计入对应类）：

| 测试类 | 覆盖 |
| --- | --- |
| `AssemblyGameTests`（5） | 顶盖可选、全量接口替换、八核输入输出与亮灭、置物台整组存取与存档、实际装配阵模板、外围映射、配方拒绝、完整空角、八核预留与撤销、法杖启动费、基座分堆及重载续作、三相台结算、设备拆放守恒。 |
| `DissociatorGameTests`（12） | 连续解离和融合动画、爬墙与分支流光、环路优先级及异系拒收、爬墙分流、断路与整网限速、装配建材与切石机换堆守恒、手持单元与储罐转移、 粗胚、高炉、衍构核心满晶校验、四方向接口、59 组解离原料、辊口伤害、储罐与单元合成及站罐充能、储魔边界、余晶融合、真实漏斗、菜单快捷移动及拆机掉落。 |
| `FateCrossbowGameTests`（2） | 三把武器富集池黑名单、弩附魔限制、逆命之弩主动技能 A 双持优先级、副手触发、装填门槛、无锁定强化、穿透击杀单次返还、非生物命中、落点雾团、潜行普通装填、装填与低血量保护、穿盾穿敌与墙体阻挡、凋零、当前生命献祭、击杀、未击杀和射失结算。 |
| `WindPerchGameTests`（2） | 风栖弦移速周期与换手清理、单箭重力减半、白名单与半径、排除原版三叉戟与潮汐之誓、齐射和火球加速度、冷却、十二枚上限与到期消散。 |
| `TidalOathGameTests`（4） | 海绵催化、远古守卫者掉落、潮汐之誓仪式空位与无序外围、供魔余量和 1550 本源显示、六向发射时生成包与速度包同步后的浪面朝向、浪顶斜穿与越顶对照、潮汐之誓断续计时、属性和换手清理、零层和满层伤害、水中前冲、十格宽七格高浪面与发射方向、水平高度锁定、反弹与灭火、冷却遮罩进度、冷却期间投掷、创造法杖重置权限与范围、隐藏忠诚回收和海洋之心掉落。 |
| `ItemAbilityGameTests`（14） | 篡位者施法、标记升级与权法压制、 虚无之刃伤害、攻速、耐久与剑标签、 引力法杖合成、本源充能与取消、虚无储罐锁定和扣费、创造引力法杖创造权限与补满储罐、 本源富集池配方与错位反例、萤红混合粉配方和错位反例、本源建筑配方与镐掘标签、掉落和石英柱三轴放置、本源魔力透镜十字配方与错位检查、 冰弹碰撞与冻结、切槽取消、蓄满连射、古植之心领域与毒免疫穿刺、蓝冰掉冰碎片、剪刀掉魔力秘叶与时运上限、自然蜂巢掉异构蜜脾（真实 `destroyBlock`/`BlockItem.place` 全链路、`onBlockStartBreak` 拦截、`BreakEvent` 取消、`doTileDrops=false` 保护、模拟战利品查询保护、25% 概率边界、真实玩家首保与 `FakePlayer` 25% 自动化概率）、虚无反应核心/献祭台/储罐配方注册。 |
| `DomainPacketGameTests`（1） | 古植之心领域包与诅咒烟雾包往返编解码、取消/移除语义及领域侧壁粒子注册。 |
| `LanguageResourceGameTests`（1） | 遍历全部注册物品核对 `zh_cn`/`en_us` 非空翻译、冰之刃键名约束、JEI 本源和虚无仪式魔力文案及全部 9 条仪式失败提示双语键。 |
| `ManaGameTests`（1） | 悬浮窗四色与文案、重铸滚动互异且和为200、天赋id映射、天赋持久化、充能粉光泽无附魔、重铸覆写不叠加、玩家池总和上限、物品池默认无上限、配置边界合理性。 |
| `BuildPlacementGameTests`（3） | 余砖切石与重载、台阶合并、自动选料、建造权限、实体占位、埋核拒写与创造搭建回滚。 |
| `MultiblockAutoBuildGameTests`（2） | 创造杖装配阵预检和搭建，普通杖生存及创造取料。 |
| `GrimoireGameTests`（1） | 魔导典注册与帕秋莉绑定、首次进档发放（含重登/重生/旧档不补发）、单本源结晶守恒合成、富集黑名单及魔力扣除器注销校验。 |
| `PigmeeGameTests`（1） | 猪咪放置、旋转及佩戴。 |
| `ReaperGameTests`（2） | 收割者、虚无魂晶与掌魂漩涡。 |
| `M35CrystalGameTests`（2） | 无序结晶掉落与配方、聚魔水晶和无序珍珠传送回溯。 |
| `EtchingCrystalGameTests`（2） | 置物台范围和容量、独占供魔与光束颜色。 |
| `BasinGameTests`（8） | 绿宝石色与本源结晶色切换（灌注、抽空、旧存档与外观切换保留方块数据）、产物出料受阻、补满与撤催化剂保护、JEI 原料与催化槽及第三方堆肥排除、碰撞/含水/朝向、置物持久化、500mB 魔力罐、掉落物转流体、富集黑名单、冰碎片10mB/本源结晶25mB/堆肥物品5mB 固定投料与带魔力物品防误吞、本源木质系列排除、铁锭催化合金、本源结晶催化石英柱→本源石英柱、石砖→本源镶晶石砖、錾制石砖→本源錾制石砖（单个20mB）、萤红粉红石火把充能（每件固定500本源）、充能产物在后续池扫描中存活、炼药锅+水桶→镶晶炼药锅+空桶（500mB）、本源树苗三选一配方及原料与产物保护、491mB 时部分填充（物品保留余量）、置物组件保留、损坏NBT容错、破坏时掉落、池满中断不复制魔力、副手不阻断潜行取物。 |
| `SourceTreeGameTests`（7） | 源质果自然挂果、分龄掉落、再生和水瓶配方、 本源原木三轴/标签/掉落与移除 `logs_that_burn` 避木炭、本源树叶衰减/可燃/堆肥/剪刀与丝触、1×1 与 2×2 本源树自包含树形生成与砍树自然枯萎、2×2 分枝与侧根遇阻截断防穿墙悬空、密集叶片 17 步支撑、本源木质全套去皮/可燃/燃料/标签/双层台阶掉落与 9 项工作台配方、原木/木头烧炼产出本源结晶（4/2）与燃料验证。 |
| `TalentGameTests`（1） | 上限池清零清天赋、零天赋no-op、重铸改写上限并补满当前值。 |
| `ManaRecoveryGameTests`（1） | 每属性恢复（保底 1 + 0.25% 上限）至上限、降上限裁剪当前值、恢复间隔默认20tick、脏NBT容错，以及源质果/虚无魂晶/衍构魔力单元（空魔力禁食、每次衰减100且不毁物）10 秒三倍恢复加速与瓶装源质果汁饮用立回 10% 本源并返还玻璃瓶。 |
| `FluidGameTests`（6） | 结晶特效按区域分配及跨刻重置、四种魔力流体注册完整、魔力流体方块可放置、荧红悬浊液注册与桶、四种相邻方块触发结晶、荧红结晶块世界光照为 0/挖掘速度及普通镐/第三方可镐挖工具/时运/精准采集掉落、连锁按时序逐格传播及流动液体和斜角隔断、手动放置的结晶不触发连锁、镶晶炼药锅流体与碰撞、投水转化的位置与液量约束、创造模式副手舀桶、重载后再登记。 |
| `ConfigAndTransferGameTests`（1） | 配置min>max审计、transfer双向搬运与下限钳制（走真实命令调度器）。 |
| `PlayerCloneGameTests`（1） | 原初徽章首次登录发放，存档重登、旧档和死亡重生不补发。 死亡重生克隆后四把钥匙（魔力/上限/天赋/恢复速率）全部保留：事件单元路径 + 真实 PlayerList.respawn 生产路径。 |
| `CrumbPieGameTests`（1） | 屑派食用、效果、切片与高惩罚铁砧修补。 |
| `EquipmentManaGameTests`（3） | 装备耗魔、保底余额、天赋减耗、同步包往返、上限与恢复、创造模式正常扣魔。 |
| `DayNightCycleGameTests`（3） | 日月积层、过量吸血、扣费与禁止重开、剑气间隔、薄墙、六格射程及非零角度同步。 |
| `EquipmentGameTests`（1） | 无 Curios 时右键透镜不消耗、不抛异常；直接穿戴尝试返回 NO_CURIOS。 |
| `FourthStateGameTests`（1） | 玩家标记默认未标记并可在克隆时交接、空标签不匹配普通物品、同步包往返、客户端状态清空时通知监听者（换服重新隐藏）。 |
| `VoidTankGameTests`（1） | 1000mB 只收虚无魔力与液面映射、碰撞贴合模型、损坏NBT消毒（非法流体名/超容量/外来流体）。 |
| `AltarSacrificeGameTests`（13） | 献祭台死亡注魔与 9×9×9 边界、物理魔力脉冲阻挡/近端储罐截获/被挡锁定罐自动切无阻挡罐、两台共享储罐的在途统计、栅栏越格阻挡、同刻多死亡分流与部分溢出改道不吞魔、碰撞箱贴合模型、虚无仪式基座碰撞箱与放取/破坏掉落、虚无黑曜石系列建筑方块与统一挖掘硬度/钻石镐需求、虚无沙埋核/取核/坠落/破坏返还与抗爆 1200.0/活塞防刷核、虚无黑曜石灵魂转化合成与建筑配方、虚无献祭法阵 3×2×3 成型/0~4 可选基座/1.5 倍死亡半径/Lodestone 顶部旋涡生命周期、JEI 必选材料口径、`en_us` 补齐键及旧网络包/零速度 NBT 兜底。 |
| `IceBoltDamageGameTests`（2） | 同 tick 落下的两发冰弹各造成 1 点伤害（穿过受击冷却）与伤害来源验证。 |
| `TankPersistenceGameTests`（1） | 破坏满罐魔力保留在掉落物、重新放置原样恢复、空罐物品无悬浮窗数据、使用交互仍只接受虚无魔力、损坏NBT存量报告为0、爆炸战利品表带 copy_nbt 保留魔力。 |
| `SourceAbsorptionParticleGameTests`（1） | 本源与虚无吸收粒子参数 writeToString/fromCommand 往返及非有限坐标消毒。 |
| `VoidRitualGameTests`（5） | 逆命之弩布局与满罐费用、熔金高炉与武器仪式配方核验、虚无之刃正式配方、无序外围与中央错料校验、储罐 750 mB 和法杖 5 mB 独立扣费、材料魔力继承；测试注入的无序配方、跨储罐扣费、法杖清净归零与重载后副产物落位；中途拆换基座或 `doTileDrops=false` 下拆台取消时经 NBT 持久化退还已扣柱顶储罐虚无魔力并无损掉出核心原料。 |
| `ManaConservationGameTests`（5） | 勇敢果实合成、悬浮窗、食用效果、催熟边界、次数重载与分瓣，富集池全套产物基础本源与原料魔力继承/池沿防自吸/多属性吸收保护及 JEI 展示、镶晶炼药锅放置重载挖回 NBT 完整保留、本源建筑固有本源（20/20/10）载体抽取与楼梯/台阶整除及拦截、本源仪式台和基座九宫格与继承、虚无黑曜石砖 2×2、本源魔力透镜/灵魂转化/无序木板/熔炉烧炼的魔力继承与不可整除拦截、引力法杖归零切换限制与荧红悬浊液超额/混属性严格拦截、显式归零本源结晶防回落 25 mB 刷魔与充能萤红粉四侧受阻暂停扣费。 |
| `TemperingGameTests`（1） | 金锭满池转化、日月累计、露天判定、进度存取和完成后的魔力守恒。 |
| `DemoRegistryGameTests`（17） | 蚀刻台选格与报价、刻印叠加、萤红结晶砂轮修复与洗净返瓶及三态（地板/贴墙/吸顶）放置与旋转碰撞箱校验、昼夜轮生外围换位、数量校验与 3150 本源显示、四款重铸台放置、镂空碰撞与同款掉落、混合供魔与材料逐属性守恒、溢出拒绝、基座保留锁定与拆换取消、副手持物放行潜行取回成品与 `doTileDrops=false` 拆台无损掉落、本源冰之刃仪式、四枚冰霜钢锭的消耗与魔力继承、错位与缺料、重复启动、进度重载和取回，本源仪式阵 246 块严格校验（16 座必选基座/十字 12 座只读映射/四角 4 座不映射/拐角楼梯等价朝向/未成阵拒开 GUI）、本源/虚无仪式阵与虚无献祭法阵的创造引力法杖三套统一无破坏空间校验与客户端预检、本源台旧 21→9 槽热加载与真实磁盘加载无损迁移、本源基座放取，仪式台注册与交互、工作台附魔台改虚无黑曜石合成配方与错位/混用反例、破坏掉落内容、NBT Size 钳制与 reviveCaps、虚无仪式阵 218 块严格校验（含 202 必选、底层 16 处拐角楼梯等价朝向、可选储罐、短路 `isFormed` 校验、JEI 最低储罐数、创造引力法杖保留已有储罐魔力与基座物品）、旧 17→9 槽精确映射热加载与真实磁盘加载无损迁移、虚无仪式阵顶部 Lodestone 法阵粒子注册与生命周期。 |

## 环境与测试方法

- 测试按场景选用六档自带模板及装配阵实际结构模板（均关闭类名前缀）：`thekerllos:tiny`（1×2×1，用于纯逻辑/注册/配方/网络包/NBT/标签与无外溢单方块测试）、`thekerllos:compact_arena`（5×6×5，用于单方块机器/掉落物/炼药锅/近距冰弹与局部交互测试）、`thekerllos:medium_arena`（9×7×9，用于献祭台脉冲/结晶连锁/双表隔离测试）、`thekerllos:small_arena`（17×9×15，用于 17×7×17 虚无仪式阵、9×9 祭坛边界与 7.5 格扩展半径测试）、`thekerllos:tree_arena`（32×32×32，用于 1×1 与 2×2 本源树自包含生长测试）与 `thekerllos:ability_arena`（48×7×48，仅用于 20 格半径古植之心领域测试）。同时关闭测试端 DEBUG/REGISTRIES 冗余日志，在短生命周期 JVM 上使用 C1 编译层与 ParallelGC，且每次启动前自动清理残留实体与玩家数据（保留 `region` 区块缓存）。
- Forge 47.3.0 mapped/universal JAR 中未发现可直接依赖的 `data/forge/structures/empty.nbt`，因此提交标准 gzip NBT 模板。`generate_template.py` 可用 Python 3 标准库确定性重建；**运行测试不需要 Python**。
- 测试 FakePlayer 不加入玩家列表或世界实体列表。其 `tick()` 为空且没有真实网络连接，因此正常蓄满测试每服务器 tick 调用一次原生 `ServerPlayer.doTick()` 推进蓄力，避免自动 tick 加手动 tick 的双重推进。真实猪、冰弹仍由 ServerLevel 推进。
- FakePlayerNetHandler 的 `handleSetCarriedItem()` 是空实现。切槽测试临时构造原生 `ServerGamePacketListenerImpl` 处理实际切槽包，然后在 finally 还原 FakePlayer handler；同时断言实际栏位变化和使用停止，不能用 FakePlayer 的空回调冒充切槽。另有不经回调的 tick 兜底测试。
- 测试专用观察器只记录实体生成及冻结值，不调用生产服务器 tick 处理器、不访问私有状态。冻结在 END LOWEST 采样，因为原版 aiStep 会先减2，生产管理器在 END 恢复140；其他阶段可能暂时看到138。
- GameTestHelper、注解、FakePlayer、切槽包处理与冻结计时所需 API 均按 Minecraft 1.20.1 / Forge 47.3.0 核实。

## 局限

这些是服务端行为及序列化回归测试，不覆盖客户端 FOV、领域视觉效果、真实网络断连/维度切换或多人负载。仍需客户端验收与性能分析。包往返测试也不代表客户端接收与渲染链路已经验证。
