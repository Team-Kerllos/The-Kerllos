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
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 固定多方块结构「虚无仪式阵」（{@code thekerllos:void_ritual_array}）。
 *
 * <p>尺寸 17×7×17（相对正中心主方块「虚无仪式台」为 {@code dx ∈ [-8, 8], dy ∈ [-2, 4], dz ∈ [-8, 8]}），
 * 完整预览共 218 个实体方块（202 块必选结构方块 + 16 个柱顶可选虚无魔力储罐位，成型至少需要
 * {@value #MIN_VOID_TANKS} 座储罐），呈完美 90° 四向旋转对称；结构内所有空气格均忽略不限制。</p>
 * <ul>
 *   <li>4 块虚无沙：严格要求已埋入虚无反应核心（{@code has_core=true}）。</li>
 *   <li>76 块虚无黑曜石砖楼梯：严格校验上下（{@code half}）与朝向（{@code facing}；底层 16 处内外拐角兼容视觉几何完全等价的两种朝向）。</li>
 *   <li>44 块虚无黑曜石砖台阶：严格校验下置（{@code type=bottom}）。</li>
 *   <li>36 块磨制虚无黑曜石：严格校验竖向轴（{@code axis=y}）。</li>
 * </ul>
 */
public final class VoidRitualArrayMultiblock {
    public static final ResourceLocation ID = new ResourceLocation(TheKerllos.MODID, "void_ritual_array");
    public static final int SIZE_X = 17;
    public static final int SIZE_Y = 7;
    public static final int SIZE_Z = 17;
    /** 中心主方块在 17×7×17 结构坐标中的基准位置。 */
    public static final int CENTER_X = 8;
    public static final int CENTER_Y = 2;
    public static final int CENTER_Z = 8;
    /** 成型后顶部悬空法阵粒子相对中心主方块顶面（y+1.0）的抬升高度（格），与虚无献祭法阵保持一致。 */
    public static final double PARTICLE_TOP_OFFSET_Y = VoidSacrificeCircleMultiblock.PARTICLE_TOP_OFFSET_Y;
    /** 成型后顶部悬空法阵粒子的基准半径（格）。 */
    public static final float PARTICLE_RADIUS = 4.5f;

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

    /** 虚无仪式阵四个角柱顶环共 16 个可选虚无魔力储罐位；成型至少需要 {@value #MIN_VOID_TANKS} 座。 */
    public static final int MIN_VOID_TANKS = 1;
    public static final BlockPos[] TANK_OFFSETS = {
            new BlockPos(-3, 3, -4), new BlockPos(3, 3, -4),
            new BlockPos(-4, 3, -3), new BlockPos(-2, 3, -3),
            new BlockPos(2, 3, -3), new BlockPos(4, 3, -3),
            new BlockPos(-3, 3, -2), new BlockPos(3, 3, -2),
            new BlockPos(-3, 3, 2), new BlockPos(3, 3, 2),
            new BlockPos(-4, 3, 3), new BlockPos(-2, 3, 3),
            new BlockPos(2, 3, 3), new BlockPos(4, 3, 3),
            new BlockPos(-3, 3, 4), new BlockPos(3, 3, 4)
    };

    private static volatile List<Entry> cachedRequiredEntries;
    private static volatile List<Entry> cachedPreviewEntries;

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
    public record CheckResult(boolean formed, @Nullable BlockPos mismatchPos, @Nullable Entry expected,
                              boolean missingVoidTank) {
        public static final CheckResult FORMED = new CheckResult(true, null, null, false);

        public Component failureMessage() {
            if (formed) {
                return Component.empty();
            }
            if (missingVoidTank) {
                return Component.translatable("message.thekerllos.void_ritual_array.missing_tank", MIN_VOID_TANKS);
            }
            if (expected == null || mismatchPos == null) {
                return Component.empty();
            }
            return Component.translatable("message.thekerllos.void_ritual_array.incomplete",
                    mismatchPos.getX(), mismatchPos.getY(), mismatchPos.getZ(),
                    expected.expectedLabel().get());
        }
    }

    /** 调试工具搭建结果：空间不足或存在非匹配已有方块时中止放置，绝不破坏世界内已有方块。 */
    public record BuildResult(boolean success, @Nullable BlockPos blockedPos, @Nullable Component blockingBlock,
                              boolean outOfBounds) {
        public static final BuildResult SUCCESS = new BuildResult(true, null, null, false);

        public static BuildResult outOfBounds(final BlockPos pos) {
            return new BuildResult(false, pos, null, true);
        }

        public static BuildResult blocked(final BlockPos pos, final Component blockName) {
            return new BuildResult(false, pos, blockName, false);
        }

        public Component failureMessage() {
            if (success || blockedPos == null) {
                return Component.empty();
            }
            if (outOfBounds) {
                return Component.translatable("message.thekerllos.void_ritual_array.out_of_bounds",
                        blockedPos.getX(), blockedPos.getY(), blockedPos.getZ());
            }
            return Component.translatable("message.thekerllos.void_ritual_array.blocked",
                    blockedPos.getX(), blockedPos.getY(), blockedPos.getZ(),
                    blockingBlock == null ? Component.empty() : blockingBlock);
        }
    }

    /** 懒初始化完整 218 块预览/搭建条目（含 202 块必选方块与全部 16 座可选虚无魔力储罐）。 */
    public static List<Entry> entries() {
        List<Entry> result = cachedPreviewEntries;
        if (result != null) {
            return result;
        }
        synchronized (VoidRitualArrayMultiblock.class) {
            result = cachedPreviewEntries;
            if (result != null) {
                return result;
            }
            final List<Entry> required = buildRequiredEntries();
            final List<Entry> all = new ArrayList<>(required.size() + TANK_OFFSETS.length);
            all.addAll(required);
            for (final BlockPos offset : TANK_OFFSETS) {
                addBlock(all, TheKerllos.VOID_MANA_TANK,
                        new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
            }
            cachedRequiredEntries = Collections.unmodifiableList(required);
            result = Collections.unmodifiableList(all);
            cachedPreviewEntries = result;
            return result;
        }
    }

    /** 202 块必选方块条目（不含 16 个可选虚无魔力储罐位）。 */
    public static List<Entry> requiredEntries() {
        entries();
        return cachedRequiredEntries;
    }

    private static List<Entry> buildRequiredEntries() {
        final List<Entry> list = new ArrayList<>(202);

        // 1. 磨制虚无黑曜石 (36 块，严格要求 axis=y：dy=-2 外扩 8 块 + 上层 28 块)
        addPillarY(list, new int[][]{
                {-7, -2, 0}, {7, -2, 0}, {0, -2, -7}, {0, -2, 7},
                {-4, -2, -4}, {4, -2, -4}, {-4, -2, 4}, {4, -2, 4},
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

        // 2. 虚无黑曜石砖 (29 块：优先放置 dy=-2 四块托沙底块，随后放置 20 块十字长臂与外角底块 + dy=-1 五块中心底座)
        addBlock(list, TheKerllos.VOID_OBSIDIAN_BRICKS, new int[][]{
                {0, -2, -1}, {-1, -2, 0}, {1, -2, 0}, {0, -2, 1},
                {-6, -2, 0}, {-5, -2, 0}, {-4, -2, 0},
                {4, -2, 0}, {5, -2, 0}, {6, -2, 0},
                {0, -2, -6}, {0, -2, -5}, {0, -2, -4},
                {0, -2, 4}, {0, -2, 5}, {0, -2, 6},
                {-4, -2, -3}, {-4, -2, 3}, {4, -2, -3}, {4, -2, 3},
                {-3, -2, -4}, {-3, -2, 4}, {3, -2, -4}, {3, -2, 4},
                {-1, -1, -1}, {1, -1, -1}, {0, -1, 0}, {-1, -1, 1}, {1, -1, 1}
        });

        // 3. 虚无黑曜石砖台阶 (44 块，严格要求 type=bottom：dy=-2 四角 L 形包边 20 块 + 上层 24 块)
        addBottomSlab(list, new int[][]{
                {-5, -2, -5}, {-5, -2, -4}, {-5, -2, -3}, {-4, -2, -5}, {-3, -2, -5},
                {5, -2, -5}, {5, -2, -4}, {5, -2, -3}, {4, -2, -5}, {3, -2, -5},
                {-5, -2, 5}, {-5, -2, 4}, {-5, -2, 3}, {-4, -2, 5}, {-3, -2, 5},
                {5, -2, 5}, {5, -2, 4}, {5, -2, 3}, {4, -2, 5}, {3, -2, 5},
                {-2, -1, -3}, {-1, -1, -3}, {1, -1, -3}, {2, -1, -3},
                {-3, -1, -2}, {0, -1, -2}, {3, -1, -2},
                {-3, -1, -1}, {3, -1, -1},
                {-2, -1, 0}, {2, -1, 0},
                {-3, -1, 1}, {3, -1, 1},
                {-3, -1, 2}, {0, -1, 2}, {3, -1, 2},
                {-2, -1, 3}, {-1, -1, 3}, {1, -1, 3}, {2, -1, 3},
                {-1, 0, -1}, {1, 0, -1}, {-1, 0, 1}, {1, 0, 1}
        });

        // 4. 虚无黑曜石砖楼梯 (76 块：严格要求 half 与 facing；底层 16 处内外拐角兼容视觉几何完全等价的两种朝向)
        // dy=-2 正置直楼梯 (36 块)
        addStairs(list, Direction.EAST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {-8, -2, 0}, {-4, -2, -2}, {-4, -2, 2},
                {-1, -2, -7}, {-1, -2, -6}, {-1, -2, -5},
                {-1, -2, 5}, {-1, -2, 6}, {-1, -2, 7}
        });
        addStairs(list, Direction.WEST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {8, -2, 0}, {4, -2, -2}, {4, -2, 2},
                {1, -2, -7}, {1, -2, -6}, {1, -2, -5},
                {1, -2, 5}, {1, -2, 6}, {1, -2, 7}
        });
        addStairs(list, Direction.SOUTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {0, -2, -8}, {-2, -2, -4}, {2, -2, -4},
                {-7, -2, -1}, {-6, -2, -1}, {-5, -2, -1},
                {5, -2, -1}, {6, -2, -1}, {7, -2, -1}
        });
        addStairs(list, Direction.NORTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {0, -2, 8}, {-2, -2, 4}, {2, -2, 4},
                {-7, -2, 1}, {-6, -2, 1}, {-5, -2, 1},
                {5, -2, 1}, {6, -2, 1}, {7, -2, 1}
        });
        // dy=-2 正置外拐角楼梯 (8 块：四臂末端两侧，兼容两种等价朝向)
        addStairs(list, Direction.SOUTH, Direction.EAST, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{{-8, -2, -1}});
        addStairs(list, Direction.NORTH, Direction.EAST, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{{-8, -2, 1}});
        addStairs(list, Direction.SOUTH, Direction.WEST, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{{8, -2, -1}});
        addStairs(list, Direction.WEST, Direction.NORTH, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{{8, -2, 1}, {1, -2, 8}});
        addStairs(list, Direction.EAST, Direction.SOUTH, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{{-1, -2, -8}});
        addStairs(list, Direction.WEST, Direction.SOUTH, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{{1, -2, -8}});
        addStairs(list, Direction.EAST, Direction.NORTH, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{{-1, -2, 8}});
        // dy=-2 正置内拐角楼梯 (8 块：四臂根部与中心圆盘交汇处，兼容两种等价朝向)
        addStairs(list, Direction.EAST, Direction.SOUTH, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{{-4, -2, -1}, {-1, -2, -4}});
        addStairs(list, Direction.NORTH, Direction.EAST, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{{-4, -2, 1}, {-1, -2, 4}});
        addStairs(list, Direction.SOUTH, Direction.WEST, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{{4, -2, -1}, {1, -2, -4}});
        addStairs(list, Direction.WEST, Direction.NORTH, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{{4, -2, 1}, {1, -2, 4}});
        // 原上层楼梯 (24 块)
        addStairs(list, Direction.EAST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{{-2, -1, -1}, {-2, -1, 1}});
        addStairs(list, Direction.EAST, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{{-4, 2, -3}, {2, 2, -3}, {-4, 2, 3}, {2, 2, 3}});
        addStairs(list, Direction.NORTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{{-1, -1, 2}, {1, -1, 2}});
        addStairs(list, Direction.NORTH, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{{-3, 2, -2}, {3, 2, -2}, {-3, 2, 4}, {3, 2, 4}});
        addStairs(list, Direction.SOUTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{{-1, -1, -2}, {1, -1, -2}});
        addStairs(list, Direction.SOUTH, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{{-3, 2, -4}, {3, 2, -4}, {-3, 2, 2}, {3, 2, 2}});
        addStairs(list, Direction.WEST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{{2, -1, -1}, {2, -1, 1}});
        addStairs(list, Direction.WEST, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{{-2, 2, -3}, {4, 2, -3}, {-2, 2, 3}, {4, 2, 3}});

        // 5. 虚无黑曜石砖墙 (4 根，四柱顶端 y=+4)
        addBlock(list, TheKerllos.VOID_OBSIDIAN_BRICK_WALL, new int[][]{
                {-3, 4, -3}, {3, 4, -3}, {-3, 4, 3}, {3, 4, 3}
        });

        // 6. 虚无仪式基座 (8 座，与 PEDESTAL_OFFSETS 一致，补全西南角 (-2, 0, 2))
        for (final BlockPos offset : PEDESTAL_OFFSETS) {
            addBlock(list, TheKerllos.VOID_RITUAL_PEDESTAL,
                    new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
        }

        // 7. 埋有虚无反应核心的虚无沙 (4 块，严格要求 has_core=true)
        addCoreSand(list, new int[][]{{0, -1, -1}, {-1, -1, 0}, {1, -1, 0}, {0, -1, 1}});

        // 8. 中心主控方块：虚无仪式台 (1 座)
        addBlock(list, DemoRegistry.DEMO_BLOCK, new int[][]{{0, 0, 0}});
        return list;
    }

    /** 检查以 {@code centerPos}（虚无仪式台）为中心的虚无仪式阵是否已完整成型。 */
    public static CheckResult check(final Level level, final BlockPos centerPos) {
        for (final Entry entry : requiredEntries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target)) {
                return new CheckResult(false, target, entry, false);
            }
            final BlockState actual = level.getBlockState(target);
            if (!entry.matcher().test(actual)) {
                return new CheckResult(false, target, entry, false);
            }
        }
        int tankCount = 0;
        for (final BlockPos offset : TANK_OFFSETS) {
            final BlockPos target = centerPos.offset(offset);
            if (level.isLoaded(target) && level.getBlockState(target).is(TheKerllos.VOID_MANA_TANK.get())) {
                tankCount++;
            }
        }
        if (tankCount < MIN_VOID_TANKS) {
            return new CheckResult(false, centerPos.offset(TANK_OFFSETS[0]), null, true);
        }
        return CheckResult.FORMED;
    }

    /** 轻量化空间预检：确认全部目标位在世界高度内、已加载且仅包含空气或已匹配方块（供客户端防误挥手与测试调用）。 */
    public static boolean canBuildInWorld(final Level level, final BlockPos centerPos) {
        for (final Entry entry : entries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!BuildPlacement.accessible(level, target)) {
                return false;
            }
            final BlockState actual = level.getBlockState(target);
            if (!entry.matcher().test(actual) && (!actual.isAir() || !BuildPlacement.clear(level, target, entry.previewState().get()))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 在世界中以 {@code centerPos} 为中心放置完整 218 块虚无仪式阵（含全部 16 座储罐）。
     * 放置前会原子校验全部目标位：超出世界高度范围、未加载或存在任何非匹配已有方块时中止放置，
     * 绝不破坏世界内已有方块；已有且满足目标状态的方块（含中心仪式台、已存魔力的储罐、已放物品的基座等）均原样保留。
     * 供创造引力法杖使用。
     */
    public static BuildResult buildInWorld(final Level level, final BlockPos centerPos) {
        if (level.isClientSide) {
            return BuildResult.SUCCESS;
        }
        // 按 dy 升序逐层校验并放置，保证任何受重力方块（如 y=-1 的虚无沙）下方已有支撑。
        final List<Entry> ordered = new ArrayList<>(entries());
        final BuildPlacement plan = new BuildPlacement();
        ordered.sort(java.util.Comparator.comparingInt(Entry::dy));
        for (final Entry entry : ordered) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!BuildPlacement.accessible(level, target)) {
                return BuildResult.outOfBounds(target);
            }
            final BlockState actual = level.getBlockState(target);
            if (entry.matcher().test(actual)) {
                continue;
            }
            if (!actual.isAir() || !BuildPlacement.clear(level, target, entry.previewState().get())) {
                return BuildResult.blocked(target, actual.isAir()
                        ? Component.translatable("message.thekerllos.build_entity") : actual.getBlock().getName());
            }
            plan.add(target, actual, entry.previewState().get());
        }
        final BlockPos failed = plan.commit(level);
        return failed == null ? BuildResult.SUCCESS : BuildResult.blocked(failed,
                Component.translatable("message.thekerllos.build_failed"));
    }

    /** 轻量化短路成型校验：先检 202 块必选方块，16 个柱顶储罐位命中首座储罐即刻返回 true，避免无谓全扫与对象分配。 */
    public static boolean isFormed(final Level level, final BlockPos centerPos) {
        for (final Entry entry : requiredEntries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target) || !entry.matcher().test(level.getBlockState(target))) {
                return false;
            }
        }
        int tankCount = 0;
        for (final BlockPos offset : TANK_OFFSETS) {
            final BlockPos target = centerPos.offset(offset);
            if (level.isLoaded(target) && level.getBlockState(target).is(TheKerllos.VOID_MANA_TANK.get())) {
                if (++tankCount >= MIN_VOID_TANKS) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 计算虚无仪式阵成型后顶部悬空法阵粒子的世界坐标中心（主方块顶面上方 6 格，即 {@code y + 7.0}）。 */
    public static Vec3 crownCenter(final BlockPos centerPos) {
        return new Vec3(
                centerPos.getX() + 0.5d,
                centerPos.getY() + 1.0d + PARTICLE_TOP_OFFSET_Y,
                centerPos.getZ() + 0.5d);
    }

    /** 判定该位置的虚无仪式台是否应当运行成型顶部法阵粒子（多方块成型即激活，破坏即停止）。 */
    public static boolean shouldEmitCrownParticles(final Level level, final BlockPos centerPos) {
        return level != null && centerPos != null && isFormed(level, centerPos);
    }

    /** 汇总 JEI 预览底部显示的 9 种建筑材料（按最低成型数量降序，储罐为最少所需 {@value #MIN_VOID_TANKS} 座，末尾为中心主方块）。 */
    public static List<ItemStack> ingredients() {
        return List.of(
                new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS_ITEM.get(), 76),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB_ITEM.get(), 44),
                new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get(), 36),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get(), 29),
                new ItemStack(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get(), 8),
                VoidSandBlockItem.createEmbeddedCoreStack(4),
                new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_WALL_ITEM.get(), 4),
                new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get(), MIN_VOID_TANKS),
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
                    () -> TheKerllos.VOID_OBSIDIAN_BRICK_SLAB.get().defaultBlockState()
                            .setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                    state -> state.is(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB.get())
                            && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM,
                    () -> Component.translatable("message.thekerllos.void_ritual_array.slab_bottom")));
        }
    }

    private static void addStairs(final List<Entry> list, final Direction facing,
                                  @Nullable final Direction altFacing, final Half half,
                                  final StairsShape shape, final int[][] coords) {
        final String halfKey = half == Half.TOP ? "top" : "bottom";
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, facing)
                            .setValue(StairBlock.HALF, half)
                            .setValue(StairBlock.SHAPE, shape),
                    state -> {
                        if (!state.is(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS.get())
                                || state.getValue(StairBlock.HALF) != half) {
                            return false;
                        }
                        final Direction actual = state.getValue(StairBlock.FACING);
                        return actual == facing || (altFacing != null && actual == altFacing);
                    },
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
