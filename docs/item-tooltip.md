# The Kerllos 物品自定义悬浮窗开发指南

> 2026-12-18 整理，研究基线 `67fa32d`。适用于 Minecraft 1.20.1、Java 17、Forge 开发端 47.3.0 和测试端 47.4.28。冰之刃已实现阶段一原型，Modern UI 画面尚待实机对照。

**冰之刃原型**沿用标准组件排版。创造栏与 JEI 使用 `RitualRecipe.ICE_BLADE.baseResult()` 的普通样品，显示本源图标和 `本源之力:100`。实际成品只读结算标签，旧存档中无魔力的冰之刃不补值。图标与数值共用 `ManaTooltipText.visibleAttributes`，不会通过图标数量暴露隐藏属性。

![冰之刃四系图标图集](../src/main/resources/assets/thekerllos/textures/gui/blade_mana_icons.png)

在测试实例中可用以下指令单独验证排版。该物品用于对照显示，守恒验证需实际启动仪式。

```mcfunction
/give @s thekerllos:ice_blade{"thekerllos:mana":{mana1:108,mana2:13,mana3:7,mana4:3}}
```

未解锁时应看到前三枚图标和对应数值 108、13、7，知晓第四态后再显示第四枚与数值 3。对应的仪式测试在 `DemoRegistryGameTests.sourceCarrierAndIngredientManaConservation`，四角供魔 100，蓝冰和钻石剑额外带入本源 6 和 2，钻石剑另含虚无 13、第四态 3，外围冰之碎片带入衍构 7。总量为 131，主手启动费、备用法杖与堆叠余料都不计入。

## 1. 先确认现有行为

| 入口 | 当前职责 | 后续约束 |
| --- | --- | --- |
| [ManaTooltip](../src/main/java/io/github/andrewnovkerllos/thekerllos/client/ManaTooltip.java) | 在客户端 `ItemTooltipEvent` 向所有含魔物品追加文字 | 保留原版及第三方物品的现有文字支持。专属美术可先限定为本模组物品 |
| [ManaTooltipText](../src/main/java/io/github/andrewnovkerllos/thekerllos/mana/ManaTooltipText.java) | 按属性顺序生成加粗彩色行，例如 `本源之力:225` | 仅显示正值，不加 mB。客户端调用显式传入知晓状态，单参数重载默认显示第四态 |
| [ManaStorage](../src/main/java/io/github/andrewnovkerllos/thekerllos/mana/ManaStorage.java) | `peekItemTag` 只读查看物品标签 | 悬停不创建或修改物品 NBT。当前显示以标签为准，勿擅自改用配方计算的固有魔力 |
| [FourthStateTooltip](../src/main/java/io/github/andrewnovkerllos/thekerllos/client/FourthStateTooltip.java) | 在 `LOWEST` 优先级清理未解锁玩家看到的第四态物品说明，仅留名称和两行混淆占位 | 后续收集图形组件时须再次判断。普通物品含第四属性与第四态专属物品的处理不同 |
| [ManaGameTests](../src/gametest/java/io/github/andrewnovkerllos/thekerllos/gametest/ManaGameTests.java) | `tooltipLinesUseTheFourColours` 检查文案、颜色、加粗、可见性及大数值等 | 改图形时继续保留文字契约，另测组件数据与客户端画面 |

当前文字配色依次为本源 `#22E2A2`、虚无 `#000080`、衍构 `#E33D3D`、第四态 `#FFFFFF`。HUD 的虚无数字提亮色 `#5E6FC9` 不直接套用到现有悬浮窗。提交 `67fa32d` 已回滚魔力字体发光，后续若尝试动画，建议先限定在图标内部。

物品没有玩家式的四属性上限。普通物品显示绝对值，不能拿玩家上限、配置限值或同一堆物品的总量凑百分比。只有具有明确容量和当前储量的装置才适合画进度条，且需区分储罐流体与物品附带魔力。参见[魔力守恒](mana-conservation.md)和[第四态保密机制](fourth-state.md)。

## 2. Forge 与 Modern UI 在哪里交接

以下流程适用于普通物品悬浮窗。JEI、模组手册、独立 HUD 和自绘菜单可能只传入文字或自行派发事件，应单独检查。

```text
物品说明 appendHoverText → ItemTooltipEvent（文字列表）
物品图形 getTooltipImage → 可选 TooltipComponent
                    ↓
ForgeHooksClient 收集文字与图形 → RenderTooltipEvent.GatherComponents
                    ↓
组件工厂转换为 ClientTooltipComponent → RenderTooltipEvent.Pre
                    ├─ 默认路径：测量、定位 → Color → 背景 → 文字与图形
                    └─ Modern UI 增强路径：HIGH 自绘 → LOW 取消默认路径
```

### Modern UI 3.11.1.6

在 `icyllis.modernui.mc.forge.UIManagerForge` 中，增强提示开启时，`onRenderTooltipH` 以 `HIGH` 优先级将物品、组件列表、字体、坐标、屏幕尺寸和定位器交给 `UIManager.drawExtTooltip`。随后 `onRenderTooltipL` 以 `LOW` 优先级取消同一 `Pre` 事件。测试端 Forge 的 `GuiGraphics` 检查到取消后直接返回，跳过默认背景流程中的 `onRenderTooltipColor`。

由此得到三条开发约束。

1. **需要参与排版的内容在收集阶段提供。** 等到普通优先级的 `Pre` 再修改，Modern UI 可能已经画完。
2. **组件自行报告尺寸并使用回调坐标。** `TooltipRenderer.drawTooltip` 仍调用 `getWidth(Font)`、`getHeight()`、`renderText`、`renderImage`。图标、文字和进度条都可以沿用这条路径。
3. **颜色事件只承担可缺省的装饰。** 组件坐标、可见性、数据初始化都不能依赖 `Color`。只关闭圆角仍可能由 Modern UI 自绘，比较默认路径时应切换整个增强提示开关。

测试实例的 `config/modernui/client.toml` 中，`[tooltip]` 下的 `enable`、`roundedShape`、`centerTitle`、`titleBreak`、`exactPositioning`、`adaptiveColors` 均为真。边框循环 1000 毫秒，圆角半径 4，阴影半径 10。其 `computeWorkingColor` 会参考名称样式、稀有度和附魔闪光等信息，`updateBorderColor` 更新动态边框。仅凭看到彩色边框无法判断 Forge 的配色事件是否生效，也无法靠改名保证精确主题色。

## 3. 三个模组分别值得借鉴什么

本次在所查类和调用链中未发现针对彼此的 Modern UI 专用适配。下面区分代码已确认的机制与画面预期。

### 3.1 神秘遗物 2.30.1：文字分层与条件显示

- `CursedRing`、`CosmicScroll` 在 `appendHoverText` 中检查 `Screen.hasShiftDown()`。常态展示背景说明和按键提示，展开后展示能力、参数及限制。`ItemLoreHelper.addLocalizedString` 用可翻译组件组织文本，并为动态参数设置样式。
- `EnigmaticEventHandler.onTooltip` 按玩家状态、物品类型和配置判断是否混淆。`SuperpositionHandler.obscureTooltip` 替换文字并保留样式，部分条件说明可以单独保留。本机 `config/enigmaticlegacy-client.omniconf` 中 `CursedRingConcealAbilities=false`，不能只用七咒之戒判断其他混淆逻辑是否有效。
- `EnigmaticEventHandler.onTooltipRendering` 在 `RenderTooltipEvent.Color` 中检查 `enigmaticlegacy` 命名空间，再设置背景及上下边框。下表为 JAR 中的 ARGB 值，八位色值的前两位代表透明度。

| 类型 | 背景 | 边框起点 | 边框终点 |
| --- | --- | --- | --- |
| 普通物品 | `#F0100010` | `#505000FF` | `#5028007F` |
| 诅咒物品及七咒之戒 | `#F7101010` | `#50FF0C00` | `#50FF0C00` |
| CosmicScroll | `#F0100010` | `#B0A800A8` | `#B0140014` |

**兼容性判断**：文字在接管前已经生成，通常能保留。增强路径跳过默认 `Color`，原配色可能被 Modern UI 自己的边框取代。日志确认 `MixinForgeHooksClient` 类被混入，但本版 `onGatherTooltipComponents` 未见 `@Inject`、`@Overwrite` 或直接调用证据。不可据此认定它接管了组件收集。

**项目取舍**：技能和背景说明可采用简短常态加 Shift 详情。保密仍用本项目的固定占位文本，在生成展示数据前过滤真实内容，避免搜索、朗读或图标泄露。

### 3.2 新生魔艺 4.12.7：让图形参与布局

1. `CasterTome`、`SpellParchment` 的 `getTooltipImage` 检查符文开关、Shift、法术隐藏状态与空法术。本机 `config/ars_nouveau-client.toml` 中 `glyphTooltips=true`。未按 Shift 且法术非空、可见时提供图形。
2. `SpellTooltip` 记录施法器与 `showName`。单参数构造默认不显示名称。`ClientEvents.ClientModEvents.registerTooltipFactory` 通过 `RegisterClientTooltipComponentFactoriesEvent` 注册客户端工厂。
3. `SpellTooltip.SpellTooltipRenderer` 报告宽度 `4 + 16 × 符文数`，显示名称时高 28，否则高 20。五枚符文对应宽 84。名称由 `renderText` 绘制，`renderImage` 从回调位置起每隔 16 像素调用 `RenderUtils.drawSpellPart`，有名称时图标下移 10 像素。

**兼容性判断**：组件在测量前存在，Modern UI 能读取尺寸，绘制时又传回实际位置。因此普通物品符文行具备兼容基础。本版 `PatchouliTooltipEvent.onTooltip` 直接返回，符文解锁菜单和实体信息 HUD 另有绘制路径。

**项目取舍**：沿用数据、工厂、渲染器三部分的分工。我们的宽度还要覆盖长中文名称、加粗文字和最大数字，不能只按图标数量估算。

### 3.3 植物魔法 456：魔力条绘制与定位风险

`ManaTabletItem`、`ManaMirrorItem`、`BandOfManaItem`、`TerraShattererItem` 使用 `ManaBarTooltip` 传递魔力比例和工具等级。`ManaBarTooltipComponent` 使用矩形填充、向上取整和正弦变化绘制进度及动态颜色，等级文字由 `renderText` 处理。

它的 `getWidth` 和 `getHeight` 都返回 0。`ForgeClientInitializer` 在 `Color` 阶段遍历组件求最大宽度，并调用 `setContext(x, y, width)`。这样魔力条能沿整个提示框延伸，却依赖后续事件提供位置。

**兼容性判断**：Modern UI 仍可能调用组件绘制，但此时默认颜色事件未提供上下文。需要实机检查魔力条是否缺失、错位或覆盖等级文字。尚未确认发生故障。

**项目取舍**：借鉴绘制方法。进度条自行申请空间，按局部宽度填充，容量小于等于零时不计算比例，比例限制在 0 到 1。若想让条宽随文字变化，将文字和条放进同一组件共同测量。

## 4. The Kerllos 实施路线

### 阶段一：验证一个可撤回的图标组件

已采用 [BladeManaIcons](../src/main/java/io/github/andrewnovkerllos/thekerllos/client/BladeManaIcons.java) 和内部渲染器。收集事件在标题下插入一行图标，其他组件和数值行保持原有相对顺序。每个图标 12×12，间距 2，上下各留 2 像素。

| 建议职责 | 实现要点 |
| --- | --- |
| 可见魔力数据 | 从 `ManaTooltipText` 提取可复用过滤逻辑，输出只含可见属性和正值的不可变快照。不要让渲染器持有整个物品 NBT |
| `ManaTooltipComponent` | 承载快照，实现 `TooltipComponent`。共同端逻辑不引用 `Minecraft`、`Font`、`Screen` 等客户端类型 |
| `ManaTooltipRenderer` | 在客户端实现 `ClientTooltipComponent`。四个方法使用同一组尺寸常量，绘制以回调坐标为原点 |
| 组件注册 | 客户端 MOD 事件总线监听 `RegisterClientTooltipComponentFactoriesEvent`，将数据类型映射到渲染器 |
| 内容收集 | 客户端 Forge 事件总线监听 `RenderTooltipEvent.GatherComponents`。从 `getTooltipElements()` 读取现有元素，保留所有第三方文字和图形 |

**选择单一插入入口**：只服务一个自有物品时可以覆写 `getTooltipImage`。为多个物品共用逻辑或需要保留现有图形时，优先选 `GatherComponents`。后者的元素类型是 `Either<FormattedText, TooltipComponent>`，文字放左侧，图形放右侧。下列伪代码描述收集阶段的判定顺序。

```text
物品为空、非试点物品或本次已有本模组组件 → 返回
读取 ClientFourthState.isKnown()
未解锁且属于第四态专属物品 → 返回，保留原有混淆结果
只读获取标签，按现有属性顺序过滤零值、负值及未解锁的第四属性
没有可见属性 → 返回，不留空行、分隔线或额外高度
以过滤后的快照创建组件，插入一个 Either.right，保留原有元素
```

例如试用 12 像素图标、2 像素间隔和上下各 2 像素留白。对非空的 n 枚图标，宽度为 `12n + 2(n − 1)`，高度为 16。只计算可见图标，隐藏属性不能改变宽度、间隔、动画或边框。图标随组件移动，无需读取鼠标绝对位置。

### 阶段二：合并图文与物品说明

- 若要每个属性独占一行，可按“图标、属性名、右对齐数值”布局。宽度按所有可见行的最大实际字宽计算，使用 `Font.width` 测量带样式文本。行高取图标高度与字体行高的较大值，再加间距。
- 只在图形路径可用且能可靠识别本模组原文字行时替换这些行。不要按颜色、中文前缀或固定索引删除其他模组的行。无法确认来源时保留文字，回退到阶段一。纯文字入口、搜索和朗读仍需可读数值。
- 为技能物品使用中文本地化键提供简要说明，Shift 展开条件、消耗与冷却。切换时保留关键数值，避免遮盖原版攻击属性、耐久、附魔及饰品信息。
- 动画只改变绘制颜色或局部亮度，保持测量结果稳定。复用纹理和固定资源标识，避免逐帧解析标签、创建纹理或重建整套说明。局部矩阵变换成对恢复。

### 阶段三：评估主题边框与跨模组推广

先让 Modern UI 保留自身背景，主题色放在组件内部。默认 Forge 路径可选用 `Color` 为本模组物品配色。若要求两条路径具有完全相同的外框，需另行核实目标版本提供的接口、依赖隔离和关闭后的回退行为。首版不引入 Modern UI 强制依赖，也不全局取消 `Pre`。

扩大到第三方含魔物品前，先检查该物品已有的组件。重点用新生魔艺法术卷轴验证多个图形能否并存。第三方物品专属外框不随魔力标签改变。

## 5. 验收与排错

### 建议的客户端对照

在同一物品、分辨率、界面缩放和语言下，分别对照默认 Forge、装有 Modern UI 但关闭增强提示、启用本机增强提示三种条件。记录版本、物品标签、知晓状态、Shift 状态及截图。配置试验结束后恢复原值。本次研究未修改客户端配置。

| 场景 | 通过条件或观察点 |
| --- | --- |
| 无标签、显式零值、单属性、多属性、大整数 | 无空白占位，顺序和数值正确，旧文字与组件不重复，无 mB 后缀 |
| 未解锁的普通混合物品、仅含第四属性的普通物品、第四态专属物品 | 分别只显示公开属性、不增加组件、只保留既定名称与混淆占位。切换知晓状态后不残留旧数据 |
| 背包、容器、创造栏、JEI 搜索及配方页 | 无重复插入，纯文字入口仍可读，移入相邻物品不串色或串数据 |
| 长中文名、改名、附魔、F3+H、Shift、窗口四角及不同界面缩放 | 标题与首行分隔正常，文字和图标不重叠，长面板滚动时组件同步移动 |
| 神秘遗物诅咒物品、CosmicScroll | 对照 Shift 内容和边框，分别记录文字变化与外框归属 |
| 新生魔艺有内容的法术卷轴 | 对照 Shift 前后符文行，附加魔力后原符文仍在且只出现一次 |
| 植物魔法魔力石板、大地粉碎者 | 先记录不带本模组新增组件时的基准，再比较魔力条位置、长度和等级文字 |

### 常见故障定位

| 现象 | 优先检查 |
| --- | --- |
| 切换 Modern UI 后只剩默认边框 | 确认增强提示开关与 `Pre` 取消顺序，检查是否仅在 `Color` 设置边框 |
| 图片出现在屏幕角落或盖住文字 | 检查宽高是否为零、是否依赖延迟赋值的坐标、是否重复叠加鼠标位置 |
| 图标出现两次或魔力数值重复 | 检查两个收集入口是否同时插入、原文字行与图形是否都绘制了数值 |
| 隐藏文字后仍能看出第四属性 | 排查快照、行数、宽度、图标、主题色及缓存键。文字清理不能代替图形过滤 |
| 没有 Modern UI 时启动失败 | 检查公共类或静态初始化是否引用可选模组和客户端类型 |

### 后续改码的验证要求

结合 `ManaGameTests` 与 `DemoRegistryGameTests` 检查可见快照与文字一致性、未知第四态过滤、显式零值、大整数及读取不修改 NBT。按[测试说明](../src/gametest/RUNNING.md)执行离线构建及 GameTest，并核对日志中的 `All N required tests passed`。客户端布局、阴影、滚动和模组叠加需单独实机验收。

依赖升级后，先核对目标 JAR 中的 `GuiGraphics`、`ForgeHooksClient`、`UIManagerForge` 和 `TooltipRenderer`，再复查三个示例模组的组件尺寸与事件入口。可用 JDK 17 的 `javap -p -c` 查看调用，`javap -p -v` 查看事件优先级和注解，结合本机 SRG 映射还原方法名。Mixin 类加载日志只能证明类参与混入，不能单独证明某个方法实际执行。
