// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * 本源树树干生成器：
 * <ul>
 *     <li>支持 1×1 高直树干（基准 6、最高 10）与 2×2 巨树树干（基准 9、最高 15）；</li>
 *     <li>不调用 {@code setDirtAt}，严格保留脚下原方块不变；</li>
 *     <li>2×2 模式下随机在树苗侧面生成 1–3 格高的原木树根，并按概率在中上端生出水平约 5 格、末端上翘的分支；</li>
 *     <li>在树冠核心内部布置隐蔽原木骨架，确保半径达 5/9 格且带 1–3 格下垂叶的树冠全部树叶满足原版 distance &lt; 7 不误枯萎。</li>
 * </ul>
 */
public final class SourceTreeTrunkPlacer extends TrunkPlacer {
    public static final Codec<SourceTreeTrunkPlacer> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.intRange(0, 32).fieldOf("base_height").forGetter(p -> p.baseHeight),
                    Codec.intRange(0, 24).fieldOf("height_rand_a").forGetter(p -> p.heightRandA),
                    Codec.intRange(0, 24).fieldOf("height_rand_b").forGetter(p -> p.heightRandB),
                    Codec.BOOL.fieldOf("mega").forGetter(p -> p.mega),
                    Codec.intRange(0, 8).fieldOf("crown_base_radius").forGetter(p -> p.crownBaseRadius),
                    Codec.intRange(0, 6).fieldOf("crown_extra_radius_max").forGetter(p -> p.crownExtraRadiusMax),
                    Codec.floatRange(0.0f, 1.0f).fieldOf("branch_chance").forGetter(p -> p.branchChance),
                    Codec.intRange(1, 10).fieldOf("branch_length").forGetter(p -> p.branchLength),
                    Codec.intRange(0, 5).fieldOf("side_root_max_height").forGetter(p -> p.sideRootMaxHeight)
            ).apply(instance, SourceTreeTrunkPlacer::new));

    private static final int[][] MEGA_SIDE_ROOT_OFFSETS = {
            {-1, 0}, {-1, 1},
            {2, 0}, {2, 1},
            {0, -1}, {1, -1},
            {0, 2}, {1, 2}
    };

    private final boolean mega;
    private final int crownBaseRadius;
    private final int crownExtraRadiusMax;
    private final float branchChance;
    private final int branchLength;
    private final int sideRootMaxHeight;

    public SourceTreeTrunkPlacer(final int baseHeight,
                                 final int heightRandA,
                                 final int heightRandB,
                                 final boolean mega,
                                 final int crownBaseRadius,
                                 final int crownExtraRadiusMax,
                                 final float branchChance,
                                 final int branchLength,
                                 final int sideRootMaxHeight) {
        super(baseHeight, heightRandA, heightRandB);
        this.mega = mega;
        this.crownBaseRadius = crownBaseRadius;
        this.crownExtraRadiusMax = crownExtraRadiusMax;
        this.branchChance = branchChance;
        this.branchLength = branchLength;
        this.sideRootMaxHeight = sideRootMaxHeight;
    }

    @Override
    protected TrunkPlacerType<?> type() {
        return TheKerllos.SOURCE_TRUNK_PLACER.get();
    }

    @Override
    public List<FoliagePlacer.FoliageAttachment> placeTrunk(final LevelSimulatedReader level,
                                                            final BiConsumer<BlockPos, BlockState> blockSetter,
                                                            final RandomSource random,
                                                            final int freeTreeHeight,
                                                            final BlockPos startPos,
                                                            final TreeConfiguration config) {
        // 严格遵守“树木生成完成后不改变脚下方块”：不调用 setDirtAt。
        final List<FoliagePlacer.FoliageAttachment> attachments = new ArrayList<>();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // 预先掷出主树冠半径增量，确保树干内部支撑骨架与 CrystalClusterFoliagePlacer 半径完全一致。
        final int extraRadius = crownExtraRadiusMax > 0 ? random.nextInt(crownExtraRadiusMax + 1) : 0;
        final int effectiveRadius = crownBaseRadius + extraRadius;

        if (!mega) {
            for (int y = 0; y < freeTreeHeight; y++) {
                placeLog(level, blockSetter, random, startPos.above(y), config);
            }
            // 短内撑放在 y = freeTreeHeight - 1（树冠第 1 层内部），上下均有树叶完全包裹，
            // 且主干顶端不再突出到 freeTreeHeight，保证冠顶至少 2 层完整树叶覆盖。
            placeSingleCrownSupport(level, blockSetter, random, startPos.above(freeTreeHeight - 1),
                    effectiveRadius, config);
            attachments.add(new FoliagePlacer.FoliageAttachment(startPos.above(freeTreeHeight), extraRadius, false));
            return attachments;
        }

        // 2×2 高直主干
        for (int y = 0; y < freeTreeHeight; y++) {
            placeLogIfFree(level, blockSetter, random, cursor.setWithOffset(startPos, 0, y, 0), config);
            placeLogIfFree(level, blockSetter, random, cursor.setWithOffset(startPos, 1, y, 0), config);
            placeLogIfFree(level, blockSetter, random, cursor.setWithOffset(startPos, 0, y, 1), config);
            placeLogIfFree(level, blockSetter, random, cursor.setWithOffset(startPos, 1, y, 1), config);
        }

        // 2×2 树苗方块侧面随机生成 1–3 格高原木树根（从 y=0 向上生长，不改动脚下泥土/草方块）
        if (sideRootMaxHeight > 0) {
            placeMegaSideRoots(level, blockSetter, random, startPos, config);
        }

        // 2×2 中上端概率生成水平伸出约 5 格、末端上翘的分支，分支末端附带小型水晶簇树冠
        if (branchChance > 0.0f && random.nextFloat() < branchChance) {
            placeMegaUpturnedBranches(level, blockSetter, random, startPos, freeTreeHeight, config, attachments);
        }

        // 2×2 主冠隐蔽核心与辐射骨架：保证半径 6–9 + 1–3 下垂叶与尖顶全部满足原版 distance <= 6
        placeMegaCrownSupport(level, blockSetter, random, startPos.above(freeTreeHeight), effectiveRadius, config);

        // 主树冠附着点放首位
        attachments.add(0, new FoliagePlacer.FoliageAttachment(startPos.above(freeTreeHeight), extraRadius, true));
        return attachments;
    }

    private void placeSingleCrownSupport(final LevelSimulatedReader level,
                                         final BiConsumer<BlockPos, BlockState> blockSetter,
                                         final RandomSource random,
                                         final BlockPos waistCenter,
                                         final int radius,
                                         final TreeConfiguration config) {
        if (radius < 3) {
            return;
        }
        final int cardinalReach = Math.min(2, radius - 2);
        for (final Direction dir : Direction.Plane.HORIZONTAL) {
            for (int step = 1; step <= cardinalReach; step++) {
                placeAxisLog(level, blockSetter, random, waistCenter.relative(dir, step), dir.getAxis(), config);
            }
        }
        if (radius >= 5) {
            // 半径 5 时补 4 根对角 2 格内撑，使 (4,3) 处 3 格下垂叶末端仍满足曼哈顿距离 <= 6。
            final int[][] diags = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
            for (final int[] d : diags) {
                placeLog(level, blockSetter, random, waistCenter.offset(d[0], 0, d[1]), config);
                placeLog(level, blockSetter, random, waistCenter.offset(d[0] * 2, 0, d[1] * 2), config);
            }
        }
    }

    private void placeMegaSideRoots(final LevelSimulatedReader level,
                                    final BiConsumer<BlockPos, BlockState> blockSetter,
                                    final RandomSource random,
                                    final BlockPos startPos,
                                    final TreeConfiguration config) {
        final List<int[]> slots = new ArrayList<>(MEGA_SIDE_ROOT_OFFSETS.length);
        for (final int[] offset : MEGA_SIDE_ROOT_OFFSETS) {
            slots.add(offset);
        }
        // 洗牌后随机选 3–5 处侧面生成高度 1–3 的原木树根
        for (int i = slots.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final int[] tmp = slots.get(i);
            slots.set(i, slots.get(j));
            slots.set(j, tmp);
        }
        final int count = 3 + random.nextInt(3);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < count; i++) {
            final int[] off = slots.get(i);
            final int rootHeight = 1 + random.nextInt(sideRootMaxHeight);
            for (int y = 0; y < rootHeight; y++) {
                placeLogIfFree(level, blockSetter, random, cursor.setWithOffset(startPos, off[0], y, off[1]), config);
            }
        }
    }

    private void placeMegaUpturnedBranches(final LevelSimulatedReader level,
                                           final BiConsumer<BlockPos, BlockState> blockSetter,
                                           final RandomSource random,
                                           final BlockPos startPos,
                                           final int freeTreeHeight,
                                           final TreeConfiguration config,
                                           final List<FoliagePlacer.FoliageAttachment> attachments) {
        final List<Direction> dirs = new ArrayList<>(List.of(
                Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
        for (int i = dirs.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final Direction tmp = dirs.get(i);
            dirs.set(i, dirs.get(j));
            dirs.set(j, tmp);
        }
        final int branchCount = 1 + random.nextInt(3); // 1–3 条中上端分枝
        final int minY = Math.max(4, (int) Math.floor(freeTreeHeight * 0.52));
        final int maxY = Math.max(minY, (int) Math.floor(freeTreeHeight * 0.76));

        for (int i = 0; i < branchCount; i++) {
            final Direction dir = dirs.get(i);
            final int startY = minY + (maxY > minY ? random.nextInt(maxY - minY + 1) : 0);
            // 从对应 2×2 树干外侧面引出
            final int baseX = dir == Direction.EAST ? 1 : (dir == Direction.WEST ? 0 : random.nextInt(2));
            final int baseZ = dir == Direction.SOUTH ? 1 : (dir == Direction.NORTH ? 0 : random.nextInt(2));
            BlockPos current = startPos.offset(baseX, startY, baseZ);

            // 水平伸出约 5 格（4–6 格，均值 5），中段微抬，末端 2 格上翘
            final int reach = Math.max(3, branchLength + random.nextInt(3) - 1);
            BlockPos elbowPos = current;
            for (int step = 1; step <= reach; step++) {
                current = current.relative(dir);
                if (step == reach / 2 + 1) {
                    // 中后段先斜抬 1 格，形成自然微弧
                    placeAxisLog(level, blockSetter, random, current, dir.getAxis(), config);
                    current = current.above();
                    elbowPos = current;
                }
                placeAxisLog(level, blockSetter, random, current, dir.getAxis(), config);
            }
            // 末端上翘 2 格（竖向原木）
            final BlockPos tip1 = current.above();
            final BlockPos tip2 = tip1.above();
            placeLog(level, blockSetter, random, tip1, config);
            placeLog(level, blockSetter, random, tip2, config);

            // 中后段弯折处补一簇贴合小叶团，防止外段斜枝裸露；上翘枝顶挂饱满水晶簇子冠（包裹 tip1/tip2 及顶面）
            final int collarOffset = -(Math.max(1, crownBaseRadius - 2));
            attachments.add(new FoliagePlacer.FoliageAttachment(elbowPos.above(), collarOffset, false));
            final int tipOffset = -(Math.max(1, crownBaseRadius - 3));
            attachments.add(new FoliagePlacer.FoliageAttachment(tip2.above(), tipOffset, false));
        }
    }

    private void placeMegaCrownSupport(final LevelSimulatedReader level,
                                       final BiConsumer<BlockPos, BlockState> blockSetter,
                                       final RandomSource random,
                                       final BlockPos trunkTop,
                                       final int radius,
                                       final TreeConfiguration config) {
        // 1. 冠内原木芯严格限制在 trunkTop + 0..2（即最小 7 层树冠的第 3–5 层内部），
        // 确保即便最小 7 层树冠（顶层 trunkTop + 3）也在顶面和四周完整包裹原木，同时支撑 11 层尖顶不误枯萎。
        for (int dy = 0; dy <= 2; dy++) {
            placeLog(level, blockSetter, random, trunkTop.offset(0, dy, 0), config);
            placeLog(level, blockSetter, random, trunkTop.offset(1, dy, 0), config);
            placeLog(level, blockSetter, random, trunkTop.offset(0, dy, 1), config);
            placeLog(level, blockSetter, random, trunkTop.offset(1, dy, 1), config);
        }

        // 2. 下腹内撑辐射枝（位于 y = trunkTop - 2，即树冠第 1 层内部，上下与外侧均有完整树叶包裹）
        final BlockPos waistBase = trunkTop.below(2);
        final int spokeReach = Math.max(2, radius - 3);
        for (int step = 1; step <= spokeReach; step++) {
            placeAxisLog(level, blockSetter, random, waistBase.offset(-step, 0, 0), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(-step, 0, 1), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(1 + step, 0, 0), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(1 + step, 0, 1), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(0, 0, -step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(1, 0, -step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(0, 0, 1 + step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, waistBase.offset(1, 0, 1 + step), Direction.Axis.Z, config);
        }

        // 四斜向内撑（严格收缩在安全核心半径内，避免从圆周底缘或破碎切面露骨）
        final int diagReach = Math.max(1, (int) Math.floor((radius - 2.6) / Math.sqrt(2.0)));
        final int[][] diagOrigins = {{0, 0, -1, -1}, {1, 0, 1, -1}, {0, 1, -1, 1}, {1, 1, 1, 1}};
        for (final int[] d : diagOrigins) {
            for (int step = 1; step <= diagReach; step++) {
                final int x = d[0] + d[2] * step;
                final int z = d[1] + d[3] * step;
                placeLog(level, blockSetter, random, waistBase.offset(x, 0, z), config);
            }
            if (radius >= 7) {
                final int mid = Math.max(2, diagReach - 1);
                placeLog(level, blockSetter, random,
                        waistBase.offset(d[0] + d[2] * (mid + 1), 0, d[1] + d[3] * (mid - 1)), config);
                placeLog(level, blockSetter, random,
                        waistBase.offset(d[0] + d[2] * (mid - 1), 0, d[1] + d[3] * (mid + 1)), config);
            }
        }

        // 3. 中层内撑十字（位于 y = trunkTop，即第 3 层内部，完全被第 4 层及以上树叶严密覆盖）
        final BlockPos upperBase = trunkTop;
        final int upperReach = Math.max(2, Math.min(4, radius - 4));
        for (int step = 1; step <= upperReach; step++) {
            placeAxisLog(level, blockSetter, random, upperBase.offset(-step, 0, 0), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(-step, 0, 1), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(1 + step, 0, 0), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(1 + step, 0, 1), Direction.Axis.X, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(0, 0, -step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(1, 0, -step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(0, 0, 1 + step), Direction.Axis.Z, config);
            placeAxisLog(level, blockSetter, random, upperBase.offset(1, 0, 1 + step), Direction.Axis.Z, config);
        }
        final int upperDiag = Math.max(1, Math.min(3, (int) Math.floor((radius - 3.6) / Math.sqrt(2.0))));
        for (final int[] d : diagOrigins) {
            for (int step = 1; step <= upperDiag; step++) {
                placeLog(level, blockSetter, random,
                        upperBase.offset(d[0] + d[2] * step, 0, d[1] + d[3] * step), config);
            }
        }
    }

    private void placeAxisLog(final LevelSimulatedReader level,
                              final BiConsumer<BlockPos, BlockState> blockSetter,
                              final RandomSource random,
                              final BlockPos pos,
                              final Direction.Axis axis,
                              final TreeConfiguration config) {
        placeLog(level, blockSetter, random, pos, config,
                state -> state.hasProperty(RotatedPillarBlock.AXIS)
                        ? state.setValue(RotatedPillarBlock.AXIS, axis)
                        : state);
    }
}
