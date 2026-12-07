// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.item.VoidSandBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 固定多方块结构「虚无仪式阵」（{@code thekerllos:void_ritual_array}）。
 *
 * <p>尺寸 9×7×9（相对正中心主方块「虚无仪式台」为 {@code dx ∈ [-4, 4], dy ∈ [-2, 4], dz ∈ [-4, 4]}），
 * 共 118 个实体方块且呈完美 90° 四向旋转对称；结构内所有空气格均忽略不限制。</p>
 * <ul>
 *   <li>4 块虚无沙：严格要求已埋入虚无反应核心（{@code has_core=true}）。</li>
 *   <li>24 块虚无黑曜石楼梯：严格校验朝向（{@code facing}）与上下（{@code half}）。</li>
 *   <li>24 块虚无黑曜石台阶：严格校验下置（{@code type=bottom}）。</li>
 *   <li>28 块磨制虚无黑曜石：严格校验竖向轴（{@code axis=y}）。</li>
 * </ul>
 */
public final class VoidRitualArrayMultiblock {
    public static final ResourceLocation ID = new ResourceLocation(TheKerllos.MODID, "void_ritual_array");
    public static final int SIZE_X = 9;
    public static final int SIZE_Y = 7;
    public static final int SIZE_Z = 9;
    /** 中心主方块在 9×7×9 结构坐标中的基准位置。 */
    public static final int CENTER_X = 4;
    public static final int CENTER_Y = 2;
    public static final int CENTER_Z = 4;

    /**
     * 外圈 8 座虚无仪式基座相对主方块的偏移量，顺序与仪式台 7×7 菱形 GUI 外圈 8 个只读槽一一对应：
     * 北、西北、东北、西、东、西南、东南、南。
     */
    public static final BlockPos[] PEDESTAL_OFFSETS = {
            new BlockPos(0, 0, -3),
            new BlockPos(-2, 0, -2),
            new BlockPos(2, 0, -2),
            new BlockPos(-3, 0, 0),
            new BlockPos(3, 0, 0),
            new BlockPos(-2, 0, 2),
            new BlockPos(2, 0, 2),
            new BlockPos(0, 0, 3)
    };

    private static volatile List<Entry> cachedEntries;

    private VoidRitualArrayMultiblock() {
    }

    /** 结构中单格方块的相对坐标、预览状态、严格校验谓词与提示描述。 */
    public record Entry(
            int dx,
            int dy,
            int dz,
            Supplier<BlockState> previewState,
            Predicate<BlockState> matcher,
            Supplier<Component> expectedLabel) {
        public BlockPos worldPos(final BlockPos center) {
            return center.offset(dx, dy, dz);
        }

        public BlockPos localPos() {
            return new BlockPos(dx + CENTER_X, dy + CENTER_Y, dz + CENTER_Z);
        }
    }

    /** 成型校验结果。 */
    public record CheckResult(boolean formed, @Nullable BlockPos mismatchPos, @Nullable Entry expected) {
        public static final CheckResult FORMED = new CheckResult(true, null, null);

        public Component failureMessage() {
            if (formed || expected == null || mismatchPos == null) {
                return Component.empty();
            }
            return Component.translatable("message.thekerllos.void_ritual_array.incomplete",
                    mismatchPos.getX(), mismatchPos.getY(), mismatchPos.getZ(),
                    expected.expectedLabel().get());
        }
    }

    /** 懒初始化 118 个精确方块条目（仅在注册完成后首次读取时构建）。 */
    public static List<Entry> entries() {
        List<Entry> result = cachedEntries;
        if (result != null) {
            return result;
        }
        synchronized (VoidRitualArrayMultiblock.class) {
            result = cachedEntries;
            if (result != null) {
                return result;
            }
            final List<Entry> list = new ArrayList<>(118);

            // 1. 磨制虚无黑曜石 (28 块，严格要求 axis=y)
            addPillarY(list, new int[][]{
                    {-3, -1, -3}, {0, -1, -3}, {3, -1, -3},
                    {-2, -1, -2}, {2, -1, -2},
                    {-3, -1, 0}, {3, -1, 0},
                    {-2, -1, 2}, {2, -1, 2},
                    {-3, -1, 3}, {0, -1, 3}, {3, -1, 3},
                    {-3, 0, -3}, {3, 0, -3}, {-3, 0, 3}, {3, 0, 3},
                    {-3, 1, -3}, {3, 1, -3}, {-3, 1, 3}, {3, 1, 3},
                    {-3, 2, -3}, {3, 2, -3}, {-3, 2, 3}, {3, 2, 3},
                    {-3, 3, -3}, {3, 3, -3}, {-3, 3, 3}, {3, 3, 3}
            });

            // 2. 虚无魔力储罐 (16 座，四根角柱顶环 y=+3)
            addBlock(list, TheKerllos.VOID_MANA_TANK, new int[][]{
                    {-3, 3, -4}, {3, 3, -4},
                    {-4, 3, -3}, {-2, 3, -3}, {2, 3, -3}, {4, 3, -3},
                    {-3, 3, -2}, {3, 3, -2},
                    {-3, 3, 2}, {3, 3, 2},
                    {-4, 3, 3}, {-2, 3, 3}, {2, 3, 3}, {4, 3, 3},
                    {-3, 3, 4}, {3, 3, 4}
            });

            // 3. 虚无黑曜石 (9 块：y=-2 四块托沙 + y=-1 五块中心底座)
            addBlock(list, TheKerllos.VOID_OBSIDIAN, new int[][]{
                    {0, -2, -1}, {-1, -2, 0}, {1, -2, 0}, {0, -2, 1},
                    {-1, -1, -1}, {1, -1, -1}, {0, -1, 0}, {-1, -1, 1}, {1, -1, 1}
            });

            // 4. 虚无黑曜石台阶 (24 块，严格要求 type=bottom)
            addBottomSlab(list, new int[][]{
                    {-2, -1, -3}, {-1, -1, -3}, {1, -1, -3}, {2, -1, -3},
                    {-3, -1, -2}, {0, -1, -2}, {3, -1, -2},
                    {-3, -1, -1}, {3, -1, -1},
                    {-2, -1, 0}, {2, -1, 0},
                    {-3, -1, 1}, {3, -1, 1},
                    {-3, -1, 2}, {0, -1, 2}, {3, -1, 2},
                    {-2, -1, 3}, {-1, -1, 3}, {1, -1, 3}, {2, -1, 3},
                    {-1, 0, -1}, {1, 0, -1}, {-1, 0, 1}, {1, 0, 1}
            });

            // 5. 虚无黑曜石楼梯 (24 块，严格要求 facing 与 half)
            addStairs(list, Direction.EAST, Half.BOTTOM, new int[][]{{-2, -1, -1}, {-2, -1, 1}});
            addStairs(list, Direction.EAST, Half.TOP, new int[][]{{-4, 2, -3}, {2, 2, -3}, {-4, 2, 3}, {2, 2, 3}});
            addStairs(list, Direction.NORTH, Half.BOTTOM, new int[][]{{-1, -1, 2}, {1, -1, 2}});
            addStairs(list, Direction.NORTH, Half.TOP, new int[][]{{-3, 2, -2}, {3, 2, -2}, {-3, 2, 4}, {3, 2, 4}});
            addStairs(list, Direction.SOUTH, Half.BOTTOM, new int[][]{{-1, -1, -2}, {1, -1, -2}});
            addStairs(list, Direction.SOUTH, Half.TOP, new int[][]{{-3, 2, -4}, {3, 2, -4}, {-3, 2, 2}, {3, 2, 2}});
            addStairs(list, Direction.WEST, Half.BOTTOM, new int[][]{{2, -1, -1}, {2, -1, 1}});
            addStairs(list, Direction.WEST, Half.TOP, new int[][]{{-2, 2, -3}, {4, 2, -3}, {-2, 2, 3}, {4, 2, 3}});

            // 6. 虚无黑曜石墙 (4 根，四柱顶端 y=+4)
            addBlock(list, TheKerllos.VOID_OBSIDIAN_WALL, new int[][]{
                    {-3, 4, -3}, {3, 4, -3}, {-3, 4, 3}, {3, 4, 3}
            });

            // 7. 虚无仪式基座 (8 座，与 PEDESTAL_OFFSETS 一致)
            for (final BlockPos offset : PEDESTAL_OFFSETS) {
                addBlock(list, TheKerllos.VOID_RITUAL_PEDESTAL,
                        new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
            }

            // 8. 埋有虚无反应核心的虚无沙 (4 块，严格要求 has_core=true)
            addCoreSand(list, new int[][]{{0, -1, -1}, {-1, -1, 0}, {1, -1, 0}, {0, -1, 1}});

            // 9. 中心主控方块：虚无仪式台 (1 座)
            addBlock(list, DemoRegistry.DEMO_BLOCK, new int[][]{{0, 0, 0}});

            result = Collections.unmodifiableList(list);
            cachedEntries = result;
            return result;
        }
    }

    /** 检查以 {@code centerPos}（虚无仪式台）为中心的虚无仪式阵是否已完整成型。 */
    public static CheckResult check(final Level level, final BlockPos centerPos) {
        for (final Entry entry : entries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target)) {
                return new CheckResult(false, target, entry);
            }
            final BlockState actual = level.getBlockState(target);
            if (!entry.matcher().test(actual)) {
                return new CheckResult(false, target, entry);
            }
        }
        return CheckResult.FORMED;
    }

    public static boolean isFormed(final Level level, final BlockPos centerPos) {
        return check(level, centerPos).formed();
    }

    /** 汇总 JEI 预览底部显示的 9 种建筑材料（按数量降序，末尾为中心主方块）。 */
    public static List<ItemStack> ingredients() {
        return List.of(
                new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get(), 28),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_SLAB_ITEM.get(), 24),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_STAIRS_ITEM.get(), 24),
                new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get(), 16),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get(), 9),
                new ItemStack(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get(), 8),
                VoidSandBlockItem.createEmbeddedCoreStack(4),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_WALL_ITEM.get(), 4),
                new ItemStack(DemoRegistry.DEMO_ITEM.get(), 1)
        );
    }

    private static void addBlock(final List<Entry> list, final Supplier<Block> blockSupplier,
                                 final int[][] coords) {
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> blockSupplier.get().defaultBlockState(),
                    state -> state.is(blockSupplier.get()),
                    () -> blockSupplier.get().getName()));
        }
    }

    private static void addPillarY(final List<Entry> list, final int[][] coords) {
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.POLISHED_VOID_OBSIDIAN.get().defaultBlockState()
                            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
                    state -> state.is(TheKerllos.POLISHED_VOID_OBSIDIAN.get())
                            && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y,
                    () -> Component.translatable("message.thekerllos.void_ritual_array.polished_y")));
        }
    }

    private static void addBottomSlab(final List<Entry> list, final int[][] coords) {
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.VOID_OBSIDIAN_SLAB.get().defaultBlockState()
                            .setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                    state -> state.is(TheKerllos.VOID_OBSIDIAN_SLAB.get())
                            && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM,
                    () -> Component.translatable("message.thekerllos.void_ritual_array.slab_bottom")));
        }
    }

    private static void addStairs(final List<Entry> list, final Direction facing, final Half half,
                                  final int[][] coords) {
        final String halfKey = half == Half.TOP ? "top" : "bottom";
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.VOID_OBSIDIAN_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, facing)
                            .setValue(StairBlock.HALF, half),
                    state -> state.is(TheKerllos.VOID_OBSIDIAN_STAIRS.get())
                            && state.getValue(StairBlock.FACING) == facing
                            && state.getValue(StairBlock.HALF) == half,
                    () -> Component.translatable("message.thekerllos.void_ritual_array.stairs." + halfKey,
                            Component.translatable("message.thekerllos.direction." + facing.getName()))));
        }
    }

    private static void addCoreSand(final List<Entry> list, final int[][] coords) {
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.VOID_SAND.get().defaultBlockState()
                            .setValue(VoidSandBlock.HAS_CORE, Boolean.TRUE),
                    state -> state.is(TheKerllos.VOID_SAND.get())
                            && state.getValue(VoidSandBlock.HAS_CORE),
                    () -> Component.translatable("block.thekerllos.void_sand.with_core")));
        }
    }
}
