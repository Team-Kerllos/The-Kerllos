# 交接单（Handoff）

> 写于 2026-11-15 00:10。当前仓库 `HEAD = a4c3405`，`origin/main` 与本地一致。
> 本文件用于窗口交接：新窗口开工前请先 `memory_project thekerllos` 读项目全景，再看这一页。

## 一、项目一句话

The Kerllos：Minecraft Forge 1.20.1 模组（`modid thekerllos`，MIT，**仓库保持 Private**），
本地 `D:\ModOfKerllos`，私有仓库 `github.com/AndrewNovKerllos/The-Kerllos`。
核心是 Mana 体系（本源/虚无/衍构 + 第四态），文档、提交、游戏内文案全部中文。

## 二、当前状态

| 项 | 值 |
|---|---|
| 版本 | `0.0.1`，未发 release |
| 测试 | 67 项 GameTest 全绿（`gradlew build runGameTestServer`） |
| 测试实例 | `D:\Games\.minecraft\versions\1.20.1 The Kerllos Test`（PCL2 / Forge 47.4.28） |
| jar | 已安装到实例 mods，与本地产物哈希一致 |
| 最近提交 | `a4c3405` 粒子定义改名；`74520d6` 粒子无 sprite 不创建；`99c848f` 粒子服务端发包 |

## 三、已实装（截至本次交接）

- **Mana 数值系统**：`mana1..4` 当前值 + 玩家专属 `maxmana1..4` 上限；`thekerllos:talent` 天赋；自然恢复、`/mana` 全套子命令、Mana HUD、悬浮窗
- **四种魔力流体**：`mana1..4`（本源/虚无/衍构/第四态），无桶
- **富集盆**（`smoothstone_source_enrichment_basin`）：500 mB，按件转化、黑名单、主世界每分钟 +1 mB 被动蓄魔、液量增加时喷本源吸收粒子
- **虚无魔力储罐**（`void_mana_tank`）：1000 mB 只收虚无魔力，破坏保留魔力、悬浮窗显示存量
- **虚无反应核心 / 虚无献祭台**：台面悬浮献祭物、粒子球壳、半径 5 格死亡注魔（50 mB 锁单罐）
- **瓶装闪电**：仅注册，无用途无配方
- **战斗内容**：冰之刃（冰弹伤害走 `bypasses_cooldown` 伤害类型）、古植之心（脉冲领域 + 八角法阵地贴）
- **兼容**：Curios 数据驱动槽位、JEI 魔力吸收页、第四态保密机制

## 四、待办（按优先级）

1. **文档同步**（纯文字工作，随时可做）
   - `docs/primal-badge.md` 仍写「覆写 mana1-3、按 mana4 判定」，应改为「覆写 maxmana1-3、按上限判定」
   - `src/gametest/RUNNING.md` 仍写 63 项，实际已 67
   - `docs/enrichment-system.md` 缺「主世界每分钟 +1 mB 被动蓄魔」
   - `docs/void-machines.md` 缺「储罐破坏保留魔力 + 悬浮窗存量」
   - 魔力扣除器机制说明未补
2. **游戏内验收**（用户手动）：本源吸收粒子是否可见、Curios 槽 GUI、Jade 面板
3. **美术待入库**：闪长合金锭 PSD（`Downloads\闪长合金锭.psd`）、6 片羽毛闪光动画（需用户给 6 个 item id）
4. **装备系统**：三系 Mana 护甲套装或通用装备框架，范围待用户确认
5. 另外三种属性的富集盆/储罐；魔力秘叶、萤红粉的最终用途

## 五、必须知道的坑（都是踩过的）

### 构建与环境
- `JAVA_HOME=D:\`（JDK17 根目录），构建命令：
  `.\gradlew.bat build runGameTestServer --offline "-Dnet.minecraftforge.gradle.check.certs=false"`
- 改玩法/逻辑必须跑 `runGameTestServer`，纯资源改动可以只 `build`
- 构建后用 `build/libs/thekerllos-0.0.1.jar` 覆盖实例 mods，**必须先确认游戏完全关闭**
  （查 `Get-Process java,javaw`；热覆盖会导致类/资源停留在旧版本，排查时先看 jar 时间）

### 方块模型
- **元素旋转只接受 -45/-22.5/0/22.5/45**，写 90° 会让整个模型解析失败（紫黑缺失材质），
  必须把旋转烘进几何（旋转 from/to + 改面朝向）
- 透明贴图（玻璃、镂空桌布）必须 `ItemBlockRenderTypes.setRenderLayer(block, RenderType.cutout())`，
  只加 `noOcclusion()` 不够
- 模型 JSON 要带 `"parent": "minecraft:block/block"` 和 `"particle"` 贴图；`mineable/pickaxe` 标签决定能否用镐挖

### 方块实体
- `getUpdateTag()` 必须**始终**写字段（空值也写），否则客户端的「清空」同步不到
- `onContentsChanged` 里同步用 `level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS)`
- `load()` 做了「缺键保留旧值」的消毒后，`load(new CompoundTag())` **不会清空**状态；
  测试「放下恢复」要新建 BE 再 load
- BER 是**单例**，per-block 状态必须放 BE 字段（客户端专用、不入 NBT）

### 粒子（最近连续两次崩溃）
- **不要在方块实体渲染器里生成粒子**：Oculus 阴影 pass 会再调一次，SpriteSet 未就绪 → NPE
- 取不到 sprite 时 **Provider 必须返回 `null`**，不能「先创建再 remove()」，否则渲染期再 NPE
- 粒子定义文件名**必须等于粒子类型 id**：`thekerllos:source_absorption` → `particles/source_absorption.json`
- json 的 `textures` 条目不要带 `particle/` 前缀

### 数据与结算
- 掉落物转化必须走统一的 `forEachItem(drop, charge)`：删 N 个必有 N 份产出、付不起不删、余量保留
- 按件结算时同步扣减 NBT 里的魔力份额，否则池满中断会重复产出

### 协作与流程
- 多窗口并行：**不要动别的窗口正在改的文件**，提交前先 `git status`，只暂存自己的文件
- 材质过程文件（`.preview*`、GIF、PSD 中间稿）不入库；`.bbmodel` 建模源要入库到 `blockbench/`
- 建模两阶段铁律：**编辑时每个 cube 六个面各自独立贴图，入库时按内容哈希合并重复贴图**
- 完成后立即 commit + push，不要等提醒；push 失败按「代理重试 → 直连」循环

## 六、用户偏好（重要）

- 不用反复启动游戏验证，游戏内效果由用户自己验收，我做代码/测试/日志分析
- 动作成功不要文本反馈，只在失败时提示
- 碰撞箱尽量贴合模型，不要默认整块 1×1
- 配置文件名 `thekerllos.toml`，不要功能后缀，注释用中文
- 视觉特效要「一眼可见」，粒子要多、有层次

## 七、新窗口开工建议

1. 先 `memory_project thekerllos` + 读本文件
2. `git status` + `git log -5` 确认没有别的窗口未提交的改动
3. 从上面「待办」挑一项，说话前先勘察相关类/资源，不要凭记忆改
4. 任何改动都走「构建 → 测试 → 提交推送 → 装 jar」三步
