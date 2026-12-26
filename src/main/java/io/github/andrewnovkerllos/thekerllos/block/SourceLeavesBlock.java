// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 本源树叶：继承原版 {@link LeavesBlock}（保留原版 distance/persistent/waterlogged 状态、燃烧性与战利品/剪刀语义），
 * 并在随机刻枯萎判定时扩展连通支撑半径（在原版 6 格基础上额外向外沿连通本源树叶搜索至多 11 格，总计 17 格），
 * 使大半径水晶簇树冠（1×1 半径 3–5、2×2 半径 6–9 及 1–3 格下垂叶）无需在树冠内塞入人工十字/X 状原木骨架也能稳定存活，
 * 同时在砍断树干后仍可正常自然枯萎（与原版树叶一致，仅识别任意 {@code #minecraft:logs} 作为原木支撑）。
 */
public final class SourceLeavesBlock extends LeavesBlock {
    /** 在原版 distance=1..6 之外额外允许通过连通本源树叶传递的最大步数（总支撑距离 6 + 11 = 17）。 */
    public static final int EXTRA_SUPPORT_STEPS = 11;

    public SourceLeavesBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public int getFlammability(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final Direction direction) {
        return 60;
    }

    @Override
    public int getFireSpreadSpeed(final BlockState state, final BlockGetter level,
                                  final BlockPos pos, final Direction direction) {
        return 30;
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(PERSISTENT);
    }

    @Override
    public void randomTick(final BlockState state,
                           final ServerLevel level,
                           final BlockPos pos,
                           final RandomSource random) {
        if (this.decaying(state) && !hasExtendedLogSupport(level, pos)) {
            dropResources(state, level, pos);
            level.removeBlock(pos, false);
            return;
        }
        // 先抽签再检查下方空间，不扫描整棵树。永久叶和水浸叶不产生果实。
        if (!state.getValue(PERSISTENT) && !state.getValue(WATERLOGGED) && random.nextInt(64) == 0) {
            BlockPos below = pos.below();
            if (!level.isOutsideBuildHeight(below) && level.isEmptyBlock(below)) {
                level.setBlockAndUpdate(below, io.github.andrewnovkerllos.thekerllos.TheKerllos.HANGING_SOURCE_FRUIT.get().defaultBlockState());
            }
        }
    }

    /**
     * 判断该位置本源树叶当前是否受原木支撑（不会在随机刻枯萎）。
     * <ul>
     *     <li>{@code persistent=true} 或原版 {@code distance < 7} 直接视为受支撑；</li>
     *     <li>否则沿连通非持久本源树叶做有界 BFS，在 {@link #EXTRA_SUPPORT_STEPS} 步内找到原木或 {@code distance < 7} 的本源树叶即视为受支撑。</li>
     * </ul>
     */
    public static boolean isSupported(final LevelReader level, final BlockPos pos, final BlockState state) {
        if (!(state.getBlock() instanceof SourceLeavesBlock)) {
            return false;
        }
        if (state.getValue(PERSISTENT) || state.getValue(DISTANCE) < DECAY_DISTANCE) {
            return true;
        }
        return hasExtendedLogSupport(level, pos);
    }

    public static boolean hasExtendedLogSupport(final LevelReader level, final BlockPos startPos) {
        final LongArrayFIFOQueue posQueue = new LongArrayFIFOQueue(64);
        final LongArrayFIFOQueue depthQueue = new LongArrayFIFOQueue(64);
        final LongOpenHashSet visited = new LongOpenHashSet(128);
        final long startPacked = startPos.asLong();
        posQueue.enqueue(startPacked);
        depthQueue.enqueue(0L);
        visited.add(startPacked);

        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        // 深度已限制可访问的坐标范围，搜索完成前不能判定树叶无支撑。
        while (!posQueue.isEmpty()) {
            final long currentPacked = posQueue.dequeueLong();
            final int depth = (int) depthQueue.dequeueLong();
            final int cx = BlockPos.getX(currentPacked);
            final int cy = BlockPos.getY(currentPacked);
            final int cz = BlockPos.getZ(currentPacked);
            for (final Direction dir : Direction.values()) {
                final int nx = cx + dir.getStepX();
                final int ny = cy + dir.getStepY();
                final int nz = cz + dir.getStepZ();
                final long nextPacked = BlockPos.asLong(nx, ny, nz);
                if (!visited.add(nextPacked)) {
                    continue;
                }
                cursor.set(nx, ny, nz);
                // 避免在区块边缘因随机刻强行加载未加载区块；未加载时保守视为受支撑。
                if (!level.hasChunkAt(cursor)) {
                    return true;
                }
                final BlockState neighbor = level.getBlockState(cursor);
                if (neighbor.is(BlockTags.LOGS)) {
                    return true;
                }
                if (neighbor.getBlock() instanceof SourceLeavesBlock && !neighbor.getValue(PERSISTENT)) {
                    if (neighbor.getValue(DISTANCE) < DECAY_DISTANCE) {
                        return true;
                    }
                    if (depth + 1 < EXTRA_SUPPORT_STEPS) {
                        posQueue.enqueue(nextPacked);
                        depthQueue.enqueue(depth + 1L);
                    }
                }
            }
        }
        return false;
    }
}
