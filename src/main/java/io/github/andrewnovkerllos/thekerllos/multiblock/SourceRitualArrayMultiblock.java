// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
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
 * 固定多方块结构「本源仪式阵」（{@code thekerllos:source_ritual_array}）。
 *
 * <p>尺寸 11×9×11（相对中心主控方块「本源仪式台」为 {@code dx ∈ [-5, 5], dy ∈ [-2, 6], dz ∈ [-5, 5]}），
 * 共 246 个必选非空气方块，呈四向对称；结构内所有空气格均忽略不限制。</p>
 * <ul>
 *   <li>16 座本源仪式基座全部必选：其中十字四臂外圈 12 座只读映射至本源仪式台 GUI 外圈 12 格，
 *       内圈四角 4 座（{@code (±2, -1, ±2)}）为结构必选但不在 GUI 中映射。</li>
 *   <li>12 块本源石英柱：严格校验竖向轴（{@code axis=y}）。</li>
 *   <li>29 块本源镶晶石砖台阶：28 块严格校验下置（{@code type=bottom}），中心悬空冠底 {@code (0, 4, 0)} 严格校验上置（{@code type=top}）。</li>
 *   <li>72 块本源镶晶石砖楼梯：严格校验上下（{@code half}）与朝向（{@code facing}；转角楼梯兼容视觉几何完全等价的两种朝向）。</li>
 * </ul>
 */
public final class SourceRitualArrayMultiblock {
    public static final ResourceLocation ID = new ResourceLocation(TheKerllos.MODID, "source_ritual_array");
    public static final int SIZE_X = 11;
    public static final int SIZE_Y = 9;
    public static final int SIZE_Z = 11;
    /** 中心主方块「本源仪式台」在 11×9×11 结构坐标中的基准位置。 */
    public static final int CENTER_X = 5;
    public static final int CENTER_Y = 2;
    public static final int CENTER_Z = 5;
    /** 成型后顶部悬空旋涡粒子相对中心主方块顶面（y+1.0）的抬升高度（格）：比虚无仪式阵略高（8.0 格，悬于顶部石砖墙尖端 2 格之上）。 */
    public static final double PARTICLE_TOP_OFFSET_Y = 8.0d;
    /** 成型后顶部悬空旋涡粒子的基准半径（格）：比虚无仪式阵（4.5 格）略大，覆盖 11×11 整体外沿。 */
    public static final float PARTICLE_RADIUS = 5.5f;

    /**
     * 十字四臂外圈 12 座本源仪式基座相对主方块的偏移量，按本源仪式台 3/5/5/5/3 界面行序一一对应外圈 12 个只读展示槽：
     * 北排 3 座（西→东）、西侧/东侧中三行（北→南）、南排 3 座（西→东）。
     */
    public static final BlockPos[] MAPPED_PEDESTAL_OFFSETS = {
            new BlockPos(-1, -1, -4), new BlockPos(0, -1, -4), new BlockPos(1, -1, -4),
            new BlockPos(-4, -1, -1), new BlockPos(4, -1, -1),
            new BlockPos(-4, -1, 0), new BlockPos(4, -1, 0),
            new BlockPos(-4, -1, 1), new BlockPos(4, -1, 1),
            new BlockPos(-1, -1, 4), new BlockPos(0, -1, 4), new BlockPos(1, -1, 4)
    };

    /** 内圈四角 4 座本源仪式基座相对主方块的偏移量：参与结构成型必选校验，不映射到 GUI 槽位。 */
    public static final BlockPos[] CORNER_PEDESTAL_OFFSETS = {
            new BlockPos(-2, -1, -2),
            new BlockPos(2, -1, -2),
            new BlockPos(-2, -1, 2),
            new BlockPos(2, -1, 2)
    };

    private static volatile List<Entry> cachedEntries;

    private SourceRitualArrayMultiblock() {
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
            return Component.translatable("message.thekerllos.source_ritual_array.incomplete",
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
                return Component.translatable("message.thekerllos.source_ritual_array.out_of_bounds",
                        blockedPos.getX(), blockedPos.getY(), blockedPos.getZ());
            }
            return Component.translatable("message.thekerllos.source_ritual_array.blocked",
                    blockedPos.getX(), blockedPos.getY(), blockedPos.getZ(),
                    blockingBlock == null ? Component.empty() : blockingBlock);
        }
    }

    /** 懒初始化全部 246 块必选结构条目。 */
    public static List<Entry> entries() {
        List<Entry> result = cachedEntries;
        if (result != null) {
            return result;
        }
        synchronized (SourceRitualArrayMultiblock.class) {
            result = cachedEntries;
            if (result != null) {
                return result;
            }
            result = Collections.unmodifiableList(buildEntries());
            cachedEntries = result;
            return result;
        }
    }

    private static List<Entry> buildEntries() {
        final List<Entry> list = new ArrayList<>(246);

        // 1. 本源镶晶石砖 (73 块：dy=-2 底座 69 块 + dy=-1 中心十字 4 块)
        addBlock(list, TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS, new int[][]{
                {-2, -2, -4}, {-1, -2, -4}, {0, -2, -4}, {1, -2, -4}, {2, -2, -4},
                {-3, -2, -3}, {-2, -2, -3}, {-1, -2, -3}, {0, -2, -3}, {1, -2, -3}, {2, -2, -3}, {3, -2, -3},
                {-4, -2, -2}, {-3, -2, -2}, {-2, -2, -2}, {-1, -2, -2}, {0, -2, -2}, {1, -2, -2}, {2, -2, -2}, {3, -2, -2}, {4, -2, -2},
                {-4, -2, -1}, {-3, -2, -1}, {-2, -2, -1}, {-1, -2, -1}, {0, -2, -1}, {1, -2, -1}, {2, -2, -1}, {3, -2, -1}, {4, -2, -1},
                {-4, -2, 0}, {-3, -2, 0}, {-2, -2, 0}, {-1, -2, 0}, {0, -2, 0}, {1, -2, 0}, {2, -2, 0}, {3, -2, 0}, {4, -2, 0},
                {-4, -2, 1}, {-3, -2, 1}, {-2, -2, 1}, {-1, -2, 1}, {0, -2, 1}, {1, -2, 1}, {2, -2, 1}, {3, -2, 1}, {4, -2, 1},
                {-4, -2, 2}, {-3, -2, 2}, {-2, -2, 2}, {-1, -2, 2}, {0, -2, 2}, {1, -2, 2}, {2, -2, 2}, {3, -2, 2}, {4, -2, 2},
                {-3, -2, 3}, {-2, -2, 3}, {-1, -2, 3}, {0, -2, 3}, {1, -2, 3}, {2, -2, 3}, {3, -2, 3},
                {-2, -2, 4}, {-1, -2, 4}, {0, -2, 4}, {1, -2, 4}, {2, -2, 4},
                {0, -1, -1}, {-1, -1, 0}, {1, -1, 0}, {0, -1, 1}
        });

        // 2. 本源錾制石砖 (14 块)
        addBlock(list, TheKerllos.SOURCE_CHISELED_STONE_BRICKS, new int[][]{
                {-3, -1, -3}, {3, -1, -3}, {0, -1, -2},
                {-2, -1, 0}, {0, -1, 0}, {2, -1, 0},
                {0, -1, 2}, {-3, -1, 3}, {3, -1, 3},
                {-3, 3, -3}, {3, 3, -3}, {-3, 3, 3}, {3, 3, 3},
                {0, 5, 0}
        });

        // 3. 本源镶晶石砖墙 (29 块)
        addBlock(list, TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL, new int[][]{
                {-2, -1, -4}, {2, -1, -4}, {-2, -1, -3}, {2, -1, -3},
                {-4, -1, -2}, {-3, -1, -2}, {3, -1, -2}, {4, -1, -2},
                {-4, -1, 2}, {-3, -1, 2}, {3, -1, 2}, {4, -1, 2},
                {-2, -1, 3}, {2, -1, 3}, {-2, -1, 4}, {2, -1, 4},
                {-3, 2, -4}, {3, 2, -4}, {-4, 2, -3}, {4, 2, -3},
                {-4, 2, 3}, {4, 2, 3}, {-3, 2, 4}, {3, 2, 4},
                {-3, 4, -3}, {3, 4, -3}, {-3, 4, 3}, {3, 4, 3},
                {0, 6, 0}
        });

        // 4. 本源石英柱 (12 块，严格要求 axis=y)
        addPillarY(list, new int[][]{
                {-3, 0, -3}, {3, 0, -3}, {-3, 0, 3}, {3, 0, 3},
                {-3, 1, -3}, {3, 1, -3}, {-3, 1, 3}, {3, 1, 3},
                {-3, 2, -3}, {3, 2, -3}, {-3, 2, 3}, {3, 2, 3}
        });

        // 5. 本源镶晶石砖台阶 (29 块：28 块下置 + 1 块上置)
        addSlab(list, SlabType.BOTTOM, new int[][]{
                {-1, -1, -3}, {0, -1, -3}, {1, -1, -3},
                {-3, -1, -1}, {3, -1, -1}, {-3, -1, 0}, {3, -1, 0}, {-3, -1, 1}, {3, -1, 1},
                {-1, -1, 3}, {0, -1, 3}, {1, -1, 3},
                {0, 0, -1}, {-1, 0, 0}, {1, 0, 0}, {0, 0, 1},
                {-4, 2, -4}, {4, 2, -4}, {-4, 2, 4}, {4, 2, 4},
                {-3, 5, -3}, {3, 5, -3}, {0, 5, -1}, {-1, 5, 0}, {1, 5, 0}, {0, 5, 1}, {-3, 5, 3}, {3, 5, 3}
        });
        addSlab(list, SlabType.TOP, new int[][]{{0, 4, 0}});

        // 6. 本源镶晶石砖楼梯 (72 块：严格校验 half 与 facing；转角楼梯兼容视觉几何等价的两种朝向)
        // 正置直楼梯 (28 块)
        addStairs(list, Direction.EAST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {-5, -2, -2}, {-5, -2, -1}, {-5, -2, 0}, {-5, -2, 1}, {-5, -2, 2}, {-1, -1, -2}, {-1, -1, 2}
        });
        addStairs(list, Direction.NORTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {-2, -2, 5}, {-1, -2, 5}, {0, -2, 5}, {1, -2, 5}, {2, -2, 5}, {-2, -1, 1}, {2, -1, 1}
        });
        addStairs(list, Direction.SOUTH, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {-2, -2, -5}, {-1, -2, -5}, {0, -2, -5}, {1, -2, -5}, {2, -2, -5}, {-2, -1, -1}, {2, -1, -1}
        });
        addStairs(list, Direction.WEST, null, Half.BOTTOM, StairsShape.STRAIGHT, new int[][]{
                {5, -2, -2}, {5, -2, -1}, {5, -2, 0}, {5, -2, 1}, {5, -2, 2}, {1, -1, -2}, {1, -1, 2}
        });
        // 正置内角楼梯 (12 块)
        addStairs(list, Direction.EAST, Direction.NORTH, Half.BOTTOM, StairsShape.INNER_LEFT, new int[][]{
                {-4, -2, 3}, {-1, -1, 1}
        });
        addStairs(list, Direction.NORTH, Direction.WEST, Half.BOTTOM, StairsShape.INNER_LEFT, new int[][]{
                {1, -1, 1}
        });
        addStairs(list, Direction.SOUTH, Direction.EAST, Half.BOTTOM, StairsShape.INNER_LEFT, new int[][]{
                {-3, -2, -4}, {-1, -1, -1}
        });
        addStairs(list, Direction.WEST, Direction.SOUTH, Half.BOTTOM, StairsShape.INNER_LEFT, new int[][]{
                {1, -1, -1}
        });
        addStairs(list, Direction.EAST, Direction.SOUTH, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{
                {-4, -2, -3}
        });
        addStairs(list, Direction.NORTH, Direction.EAST, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{
                {-3, -2, 4}
        });
        addStairs(list, Direction.SOUTH, Direction.WEST, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{
                {3, -2, -4}, {4, -2, -3}
        });
        addStairs(list, Direction.WEST, Direction.NORTH, Half.BOTTOM, StairsShape.INNER_RIGHT, new int[][]{
                {4, -2, 3}, {3, -2, 4}
        });
        // 正置外角楼梯 (12 块)
        addStairs(list, Direction.EAST, Direction.NORTH, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{
                {-3, -2, 5}
        });
        addStairs(list, Direction.NORTH, Direction.WEST, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{
                {5, -2, 3}, {4, -2, 4}
        });
        addStairs(list, Direction.SOUTH, Direction.EAST, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{
                {-5, -2, -3}
        });
        addStairs(list, Direction.WEST, Direction.SOUTH, Half.BOTTOM, StairsShape.OUTER_LEFT, new int[][]{
                {3, -2, -5}, {4, -2, -4}, {5, -2, -3}
        });
        addStairs(list, Direction.EAST, Direction.SOUTH, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{
                {-3, -2, -5}, {-4, -2, -4}
        });
        addStairs(list, Direction.NORTH, Direction.EAST, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{
                {-5, -2, 3}, {-4, -2, 4}
        });
        addStairs(list, Direction.WEST, Direction.NORTH, Half.BOTTOM, StairsShape.OUTER_RIGHT, new int[][]{
                {3, -2, 5}
        });
        // 倒置直楼梯 (16 块)
        addStairs(list, Direction.EAST, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{
                {-4, 1, -3}, {-4, 1, 3}, {2, 3, -3}, {2, 3, 3}
        });
        addStairs(list, Direction.NORTH, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{
                {-3, 1, 4}, {3, 1, 4}, {-3, 3, -2}, {3, 3, -2}
        });
        addStairs(list, Direction.SOUTH, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{
                {-3, 1, -4}, {3, 1, -4}, {-3, 3, 2}, {3, 3, 2}
        });
        addStairs(list, Direction.WEST, null, Half.TOP, StairsShape.STRAIGHT, new int[][]{
                {4, 1, -3}, {4, 1, 3}, {-2, 3, -3}, {-2, 3, 3}
        });
        // 倒置外角楼梯 (4 块：dy=+1 四柱外角)
        addStairs(list, Direction.EAST, Direction.NORTH, Half.TOP, StairsShape.OUTER_LEFT, new int[][]{{-4, 1, 4}});
        addStairs(list, Direction.EAST, Direction.SOUTH, Half.TOP, StairsShape.OUTER_RIGHT, new int[][]{{-4, 1, -4}});
        addStairs(list, Direction.SOUTH, Direction.WEST, Half.TOP, StairsShape.OUTER_RIGHT, new int[][]{{4, 1, -4}});
        addStairs(list, Direction.WEST, Direction.NORTH, Half.TOP, StairsShape.OUTER_RIGHT, new int[][]{{4, 1, 4}});

        // 7. 本源仪式基座 (16 座全部必选：十字四臂外圈 12 座映射 + 内圈四角 4 座不映射)
        for (final BlockPos offset : MAPPED_PEDESTAL_OFFSETS) {
            addBlock(list, TheKerllos.SOURCE_RITUAL_PEDESTAL,
                    new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
        }
        for (final BlockPos offset : CORNER_PEDESTAL_OFFSETS) {
            addBlock(list, TheKerllos.SOURCE_RITUAL_PEDESTAL,
                    new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
        }

        // 8. 中心主控方块：本源仪式台 (1 座)
        addBlock(list, DemoRegistry.SOURCE_TABLE, new int[][]{{0, 0, 0}});
        return list;
    }

    /** 检查以 {@code centerPos}（本源仪式台）为中心的本源仪式阵是否完整成型。 */
    public static CheckResult check(final Level level, final BlockPos centerPos) {
        for (final Entry entry : entries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target)) {
                return new CheckResult(false, target, entry);
            }
            if (!entry.matcher().test(level.getBlockState(target))) {
                return new CheckResult(false, target, entry);
            }
        }
        return CheckResult.FORMED;
    }

    /** 轻量化短路成型校验（无对象分配）。 */
    public static boolean isFormed(final Level level, final BlockPos centerPos) {
        for (final Entry entry : entries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target) || !entry.matcher().test(level.getBlockState(target))) {
                return false;
            }
        }
        return true;
    }

    /** 计算本源仪式阵成型后顶部旋涡粒子的世界中心（中心方块顶面以上 {@value #PARTICLE_TOP_OFFSET_Y} 格，即 {@code y + 9.0}）。 */
    public static Vec3 crownCenter(final BlockPos centerPos) {
        return new Vec3(
                centerPos.getX() + 0.5d,
                centerPos.getY() + 1.0d + PARTICLE_TOP_OFFSET_Y,
                centerPos.getZ() + 0.5d);
    }

    /** 判定以 {@code centerPos} 为中心的本源仪式阵当前是否应运行顶部旋转旋涡粒子（成型即运行，破坏即停）。 */
    public static boolean shouldEmitCrownParticles(final Level level, final BlockPos centerPos) {
        return level != null && centerPos != null && isFormed(level, centerPos);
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
     * 在世界中以 {@code centerPos} 为中心搭建完整 246 块本源仪式阵。
     * 放置前会原子校验全部目标位：超出世界高度范围、未加载或存在任何非匹配已有方块时中止放置，
     * 绝不破坏世界内已有方块；已满足目标状态的方块（含中心仪式台与已放物品的基座）原样保留。
     */
    public static BuildResult buildInWorld(final Level level, final BlockPos centerPos) {
        if (level.isClientSide) {
            return BuildResult.SUCCESS;
        }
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

    /** 汇总 JEI 预览底部显示的 8 种建筑材料（按数量降序，末尾为中心主控方块）。 */
    public static List<ItemStack> ingredients() {
        return List.of(
                new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get(), 73),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get(), 72),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM.get(), 29),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get(), 29),
                new ItemStack(TheKerllos.SOURCE_RITUAL_PEDESTAL_ITEM.get(), 16),
                new ItemStack(TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get(), 14),
                new ItemStack(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get(), 12),
                new ItemStack(DemoRegistry.SOURCE_ITEM.get(), 1)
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
                    () -> TheKerllos.SOURCE_QUARTZ_PILLAR.get().defaultBlockState()
                            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
                    state -> state.is(TheKerllos.SOURCE_QUARTZ_PILLAR.get())
                            && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y,
                    () -> Component.translatable("message.thekerllos.source_ritual_array.pillar_y")));
        }
    }

    private static void addSlab(final List<Entry> list, final SlabType type, final int[][] coords) {
        final String key = type == SlabType.TOP
                ? "message.thekerllos.source_ritual_array.slab_top"
                : "message.thekerllos.source_ritual_array.slab_bottom";
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB.get().defaultBlockState()
                            .setValue(SlabBlock.TYPE, type),
                    state -> state.is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB.get())
                            && state.getValue(SlabBlock.TYPE) == type,
                    () -> Component.translatable(key)));
        }
    }

    private static void addStairs(final List<Entry> list, final Direction facing,
                                  @Nullable final Direction altFacing, final Half half,
                                  final StairsShape shape, final int[][] coords) {
        final String halfKey = half == Half.TOP ? "top" : "bottom";
        for (final int[] c : coords) {
            list.add(new Entry(c[0], c[1], c[2],
                    () -> TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, facing)
                            .setValue(StairBlock.HALF, half)
                            .setValue(StairBlock.SHAPE, shape),
                    state -> {
                        if (!state.is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS.get())
                                || state.getValue(StairBlock.HALF) != half) {
                            return false;
                        }
                        final Direction actual = state.getValue(StairBlock.FACING);
                        return actual == facing || (altFacing != null && actual == altFacing);
                    },
                    () -> Component.translatable("message.thekerllos.source_ritual_array.stairs." + halfKey,
                            Component.translatable("message.thekerllos.direction." + facing.getName()))));
        }
    }
}
