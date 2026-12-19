// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.item.VoidSandBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 虚无献祭台可选多方块结构「虚无献祭法阵」（{@code thekerllos:void_sacrifice_circle}）。
 *
 * <p>尺寸 3×2×3（相对中心主方块「虚无献祭台」为 {@code dx ∈ [-1, 1], dy ∈ [-1, 0], dz ∈ [-1, 1]}），
 * 完整预览共 14 个实体方块（10 块必选结构方块 + 4 座四角可选虚无仪式基座，最低 0 座、最多 4 座），
 * 呈完美 90° 四向旋转对称；结构内空气格全部忽略不限制。</p>
 * <ul>
 *   <li>5 块磨制虚无黑曜石：严格校验竖向轴（{@code axis=y}）。</li>
 *   <li>4 块虚无沙：严格要求已埋入虚无反应核心（{@code has_core=true}）。</li>
 *   <li>1 座虚无献祭台：中心主控方块（{@code (0, 0, 0)}）。</li>
 *   <li>0~4 座虚无仪式基座：四角可选位（{@code (±1, 0, ±1)}），不影响基础成型判定。</li>
 * </ul>
 * <p>成型效果：虚无献祭台的生物死亡判定半径扩大至原先的 1.5 倍（5 格 → 7.5 格）。</p>
 */
public final class VoidSacrificeCircleMultiblock {
    public static final ResourceLocation ID = new ResourceLocation(TheKerllos.MODID, "void_sacrifice_circle");
    public static final int SIZE_X = 3;
    public static final int SIZE_Y = 2;
    public static final int SIZE_Z = 3;
    /** 中心主方块「虚无献祭台」在 3×2×3 结构坐标中的基准位置。 */
    public static final int CENTER_X = 1;
    public static final int CENTER_Y = 1;
    public static final int CENTER_Z = 1;
    /** 成型后顶部悬空旋涡粒子相对多方块结构顶面（dy=0 方块顶部 y+1.0）的抬升高度（格）。 */
    public static final double PARTICLE_TOP_OFFSET_Y = 6.0d;
    /** 成型后顶部悬空旋涡粒子的基准半径（格）。 */
    public static final float PARTICLE_RADIUS = 3.0f;

    /** 四角可选虚无仪式基座相对虚无献祭台的偏移量（最低 0 座，最多 4 座）。 */
    public static final int MIN_PEDESTALS = 0;
    public static final int MAX_PEDESTALS = 4;
    public static final BlockPos[] PEDESTAL_OFFSETS = {
            new BlockPos(-1, 0, -1),
            new BlockPos(1, 0, -1),
            new BlockPos(-1, 0, 1),
            new BlockPos(1, 0, 1)
    };

    private static final int[][] CORE_SAND_COORDS = {
            {0, -1, -1}, {-1, -1, 0}, {1, -1, 0}, {0, -1, 1}
    };

    private static volatile List<Entry> cachedRequiredEntries;
    private static volatile List<Entry> cachedPreviewEntries;

    private VoidSacrificeCircleMultiblock() {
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

    /** 成型校验结果（含当前四角检测到的可选仪式基座数量 0~4）。 */
    public record CheckResult(boolean formed, @Nullable BlockPos mismatchPos, @Nullable Entry expected,
                              int pedestalCount) {
        public Component failureMessage() {
            if (formed || expected == null || mismatchPos == null) {
                return Component.empty();
            }
            return Component.translatable("message.thekerllos.void_sacrifice_circle.incomplete",
                    mismatchPos.getX(), mismatchPos.getY(), mismatchPos.getZ(),
                    expected.expectedLabel().get());
        }
    }

    /** 懒初始化完整 14 块预览/搭建条目（含 10 块必选方块与四角 4 座可选仪式基座）。 */
    public static List<Entry> entries() {
        List<Entry> result = cachedPreviewEntries;
        if (result != null) {
            return result;
        }
        synchronized (VoidSacrificeCircleMultiblock.class) {
            result = cachedPreviewEntries;
            if (result != null) {
                return result;
            }
            final List<Entry> required = buildRequiredEntries();
            final List<Entry> all = new ArrayList<>(required.size() + PEDESTAL_OFFSETS.length);
            all.addAll(required);
            for (final BlockPos offset : PEDESTAL_OFFSETS) {
                addBlock(all, TheKerllos.VOID_RITUAL_PEDESTAL,
                        new int[][]{{offset.getX(), offset.getY(), offset.getZ()}});
            }
            cachedRequiredEntries = Collections.unmodifiableList(required);
            result = Collections.unmodifiableList(all);
            cachedPreviewEntries = result;
            return result;
        }
    }

    /** 10 块必选方块条目（不含 4 个可选虚无仪式基座位）。 */
    public static List<Entry> requiredEntries() {
        entries();
        return cachedRequiredEntries;
    }

    private static List<Entry> buildRequiredEntries() {
        final List<Entry> list = new ArrayList<>(10);

        // 1. 磨制虚无黑曜石 (5 块，严格要求 axis=y)
        addPillarY(list, new int[][]{
                {-1, -1, -1}, {1, -1, -1},
                {0, -1, 0},
                {-1, -1, 1}, {1, -1, 1}
        });

        // 2. 埋有虚无反应核心的虚无沙 (4 块，严格要求 has_core=true)
        addCoreSand(list, CORE_SAND_COORDS);

        // 3. 中心主控方块：虚无献祭台 (1 座)
        addBlock(list, TheKerllos.VOID_SACRIFICE_ALTAR, new int[][]{{0, 0, 0}});
        return list;
    }

    /** 检查以 {@code centerPos}（虚无献祭台）为中心的虚无献祭法阵是否已成型（仅读已加载区块）。 */
    public static CheckResult check(final Level level, final BlockPos centerPos) {
        for (final Entry entry : requiredEntries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target)) {
                return new CheckResult(false, target, entry, 0);
            }
            final BlockState actual = level.getBlockState(target);
            if (!entry.matcher().test(actual)) {
                return new CheckResult(false, target, entry, 0);
            }
        }
        final int pedestals = countPedestals(level, centerPos);
        return new CheckResult(true, null, null, pedestals);
    }

    /** 统计四角可选位实际存在的虚无仪式基座数量（0~4，仅读已加载区块）。 */
    public static int countPedestals(final Level level, final BlockPos centerPos) {
        int count = 0;
        for (final BlockPos offset : PEDESTAL_OFFSETS) {
            final BlockPos target = centerPos.offset(offset);
            if (level.isLoaded(target) && level.getBlockState(target).is(TheKerllos.VOID_RITUAL_PEDESTAL.get())) {
                count++;
            }
        }
        return count;
    }

    public static boolean isFormed(final Level level, final BlockPos centerPos) {
        return matchesRequired(level, centerPos, false);
    }

    /** 首批虚无沙可用普通沙子铺在四个埋核位，仅判定灵魂献祭，不解锁完整法阵加成。 */
    public static boolean supportsSoulSacrifice(final Level level, final BlockPos centerPos) {
        return matchesRequired(level, centerPos, true);
    }

    private static boolean matchesRequired(final Level level, final BlockPos centerPos,
                                           final boolean allowPlainSand) {
        for (final Entry entry : requiredEntries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isLoaded(target)) {
                return false;
            }
            final BlockState state = level.getBlockState(target);
            if (!entry.matcher().test(state)
                    && !(allowPlainSand && state.is(Blocks.SAND) && isCoreSandSite(entry))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCoreSandSite(final Entry entry) {
        for (final int[] coords : CORE_SAND_COORDS) {
            if (entry.dx() == coords[0] && entry.dy() == coords[1] && entry.dz() == coords[2]) {
                return true;
            }
        }
        return false;
    }

    /** 返回成型时顶部悬空 Lodestone 旋涡粒子的世界中心点（结构顶部 y+1.0 上方 6 格）。 */
    public static Vec3 crownCenter(final BlockPos centerPos) {
        return new Vec3(
                centerPos.getX() + 0.5d,
                centerPos.getY() + 1.0d + PARTICLE_TOP_OFFSET_Y,
                centerPos.getZ() + 0.5d);
    }

    /** 判定指定献祭台位置是否应当激活成型顶部粒子（结构成型即激活，破坏即停止）。 */
    public static boolean shouldEmitCrownParticles(@Nullable final Level level, @Nullable final BlockPos centerPos) {
        return level != null && centerPos != null && isFormed(level, centerPos);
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
                return Component.translatable("message.thekerllos.void_sacrifice_circle.out_of_bounds",
                        blockedPos.getX(), blockedPos.getY(), blockedPos.getZ());
            }
            return Component.translatable("message.thekerllos.void_sacrifice_circle.blocked",
                    blockedPos.getX(), blockedPos.getY(), blockedPos.getZ(),
                    blockingBlock == null ? Component.empty() : blockingBlock);
        }
    }

    /** 轻量化空间预检：确认全部 14 个目标位在世界高度内、已加载且仅包含空气或已匹配方块。 */
    public static boolean canBuildInWorld(final Level level, final BlockPos centerPos) {
        for (final Entry entry : entries()) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                return false;
            }
            final BlockState actual = level.getBlockState(target);
            if (!entry.matcher().test(actual) && !actual.isAir()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 在世界中以 {@code centerPos} 为中心搭建完整 14 块虚无献祭法阵（含全部 4 座可选基座）。
     * 放置前原子校验全部目标位：超出世界高度范围、未加载或存在任何非匹配已有方块时中止放置，
     * 绝不破坏世界内已有方块；已有且满足目标状态的方块（含中心献祭台与已放物品的基座）均原样保留。
     * 供多方块调试工具使用。
     */
    public static BuildResult buildInWorld(final Level level, final BlockPos centerPos) {
        if (level.isClientSide) {
            return BuildResult.SUCCESS;
        }
        final List<Entry> ordered = new ArrayList<>(entries());
        ordered.sort(java.util.Comparator.comparingInt(Entry::dy));
        for (final Entry entry : ordered) {
            final BlockPos target = entry.worldPos(centerPos);
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                return BuildResult.outOfBounds(target);
            }
            final BlockState actual = level.getBlockState(target);
            if (entry.matcher().test(actual)) {
                continue;
            }
            if (!actual.isAir()) {
                return BuildResult.blocked(target, actual.getBlock().getName());
            }
        }
        for (final Entry entry : ordered) {
            final BlockPos target = entry.worldPos(centerPos);
            if (entry.matcher().test(level.getBlockState(target))) {
                continue;
            }
            level.setBlock(target, entry.previewState().get(), Block.UPDATE_ALL);
        }
        return BuildResult.SUCCESS;
    }

    /** 汇总 JEI 预览底部显示的最低成型必选材料（末尾为中心主控方块；四角可选仪式基座最低 0 座，仅在 3D 场景展示）。 */
    public static List<ItemStack> ingredients() {
        return List.of(
                new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get(), 5),
                VoidSandBlockItem.createEmbeddedCoreStack(4),
                new ItemStack(TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get(), 1)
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
