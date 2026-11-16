# JEI 配方页规格：魔力吸收（mana_absorption）

供 JEI 兼容窗口实现。分类名「魔力吸收」，图标用本源魔力富集池（以及后续加入的魔力富集装置）。

## 视觉规则

- 页面**不画任何文字标签**（输入/装置/催化剂/产物等都不写）。
- 魔力体积不画文字；鼠标悬停在装置剪影内的液体矩形上时，用 tooltip 显示「属性名 + 体积」。
- 整体是 L 型：顶上投入物品 → 向下箭头 → 装置侧视剪影（内含液体）→ 向右箭头 → 产物。

## 面板与元素坐标

面板：`200 × 132`（GUI 像素）。参考图：`docs/jei/mana_absorption_mock.png`。

| 元素 | 坐标 / 尺寸 |
| --- | --- |
| 输入槽 ×3 | 按数量居中：3 个 `(7,8)/(27,8)/(47,8)`、2 个 `(17,8)/(37,8)`、1 个 `(27,8)`，每个 18×18；空槽隐藏 |
| 垂直箭头 | 从 `(35,30)` 到 `(35,54)`，与池口中心对齐（输入槽行中心 36 左移 1px） |
| 装置剪影（侧视） | 矩形 `(18,52)–(48,91)`，用一张 16~32px 像素剪影贴图 |
| 液体矩形（剪影内部） | `(27,55)–(45,70)`，与池内空间对齐，按魔力属性染色 |
| 水平箭头 | `(56,62)` → `(147,62)`，两端各留约 8px 与装置/产物槽分隔 |
| 产物槽 | `(156,53)`，18×18 |
| 催化剂槽 | `(93,76)`，18×18；配方无催化剂时隐藏 |

## 交互

- 液体矩形悬停：显示 `本源之力 100 mB`（属性名 + 体积）。
- 装置剪影悬停：显示装置名（如「平滑石本源富集池」）。
- 输入/产物/催化剂槽：标准 JEI 物品 tooltip。

## 配方内容

机制：单种或多种物品 + 可选催化剂 + 单种魔力 → 产物；魔力一次性扣除，无需持续浸泡。

- 流体 id：`thekerllos:mana1`（本源）、`mana2`（虚无）、`mana3`（衍构）、`mana4`（第四态）。
- 目前可用的富集装置：`thekerllos:smoothstone_source_enrichment_basin`（只处理本源）。
- 示例（现有实现）：铁锭 + 100 mB `mana1` + 催化剂冰之碎片 → 冰霜钢锭。

## 配方数据结构（建议）

```json
{
  "type": "thekerllos:mana_absorption",
  "items": [{ "item": "minecraft:iron_ingot" }],
  "catalyst": { "item": "thekerllos:ice_shard" },
  "fluid": "thekerllos:mana1",
  "amount": 100,
  "output": { "item": "thekerllos:frost_steel_ingot", "count": 1 },
  "ticks": 100
}
```

- `items`：1~3 个物品；`catalyst` 可为 `null`；`amount` 单位 mB；`ticks` 为耗时。
- 当前冰霜钢锭合成写在 `SourceEnrichmentBasinBlockEntity` 里，尚未抽成 datapack 配方；JEI 窗口可先读同一常量/注册表，抽成数据驱动时再统一。

## 实现提示

- `IRecipeCategory`：`IGuiItemStackGroup`（输入/催化剂/产物）+ `IGuiFluidStackGroup`（液体矩形）+ 自绘 `IDrawable`（装置剪影与箭头）。
- 催化剂槽位于横箭头正下方居中，不是右上角。
- 装置剪影贴图建议 32×40 左右，换装置只换这张图，布局不变。
