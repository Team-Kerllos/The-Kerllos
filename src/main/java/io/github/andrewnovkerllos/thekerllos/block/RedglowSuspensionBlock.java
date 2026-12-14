// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FlowingFluid;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class RedglowSuspensionBlock extends LiquidBlock {
    private static final BooleanProperty CRYSTALLIZING = BooleanProperty.create("crystallizing");
    public static final int CHAIN_DELAY_TICKS = 8;
    /** 同刻连锁音效与粒子抽样上限，防止大片源头池波阵面并发造成爆音与网络发包风暴。 */
    private static final int MAX_SOUNDS_PER_TICK = 4;
    private static final int MAX_FULL_PARTICLE_BURSTS_PER_TICK = 8;
    private static final int MAX_LIGHT_PARTICLE_BURSTS_PER_TICK = 24;
    private static final Direction[] SIDES = Direction.values();

    // 服务端主线程访问。每个世界独立计数，弱键不保留已卸载的世界。
    private final Map<ServerLevel, EffectBudget> budgets = new WeakHashMap<>();

    /** 32×32 格区域共享抽样序号。每刻只记录有限个活跃区域，避免超大池无限发包。 */
    public static final class EffectBudget {
        private static final int MAX_REGIONS = 64;
        private final Long2IntOpenHashMap counts = new Long2IntOpenHashMap();
        private long tick = Long.MIN_VALUE;

        public int next(final long gameTime, final BlockPos pos) {
            if (gameTime != tick) {
                tick = gameTime;
                counts.clear();
            }
            final long key = net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 5, pos.getZ() >> 5);
            if (counts.size() >= MAX_REGIONS && !counts.containsKey(key)) {
                return MAX_LIGHT_PARTICLE_BURSTS_PER_TICK;
            }
            return counts.addTo(key, 1);
        }
    }

    public RedglowSuspensionBlock(final Supplier<? extends FlowingFluid> fluid, final Properties properties) {
        super(fluid, properties);
        registerDefaultState(defaultBlockState().setValue(CRYSTALLIZING, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CRYSTALLIZING);
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos,
                        final BlockState oldState, final boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        scheduleCrystallization(level, pos, state);
    }

    @Override
    public void neighborChanged(final BlockState state, final Level level, final BlockPos pos,
                                final Block neighbor, final BlockPos neighborPos, final boolean moving) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
        scheduleCrystallization(level, pos, state);
    }

    private void scheduleCrystallization(final Level level, final BlockPos pos, final BlockState state) {
        if (level instanceof ServerLevel server && state.getFluidState().isSource()
                && touchesTrigger(server, pos)) {
            // 在方块更新结束后再结晶，避免连锁重入邻居更新。
            server.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        if (!state.getFluidState().isSource()
                || (!state.getValue(CRYSTALLIZING) && !touchesTrigger(level, pos))) {
            return;
        }
        final BlockState crystal = TheKerllos.REDGLOW_CRYSTAL_BLOCK.get().defaultBlockState();
        if (!level.setBlock(pos, crystal, Block.UPDATE_ALL)) {
            return;
        }
        final int effectIndex = budgets.computeIfAbsent(level, ignored -> new EffectBudget())
                .next(level.getGameTime(), pos);
        if (effectIndex < MAX_FULL_PARTICLE_BURSTS_PER_TICK) {
            level.sendParticles(TheKerllos.REDGLOW_CRYSTALLIZATION.get(), pos.getX() + 0.5d,
                    pos.getY() + 1.08d, pos.getZ() + 0.5d, 12, 0.0d, 0.0d, 0.0d, 0.0d);
        } else if (effectIndex < MAX_LIGHT_PARTICLE_BURSTS_PER_TICK) {
            level.sendParticles(TheKerllos.REDGLOW_CRYSTALLIZATION.get(), pos.getX() + 0.5d,
                    pos.getY() + 1.08d, pos.getZ() + 0.5d, 4, 0.0d, 0.0d, 0.0d, 0.0d);
        }
        if (effectIndex < MAX_SOUNDS_PER_TICK) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS,
                    0.65f, 0.9f + random.nextFloat() * 0.2f);
        }

        for (final Direction side : SIDES) {
            final BlockPos next = pos.relative(side);
            if (!level.hasChunkAt(next)) {
                continue;
            }
            final BlockState fluid = level.getBlockState(next);
            // 待结晶状态在客户端无外观差异，去掉 UPDATE_CLIENTS 避免无意义的额外网络包与流体网格重烘焙。
            if (fluid.is(this) && fluid.getFluidState().isSource() && !fluid.getValue(CRYSTALLIZING)
                    && level.setBlock(next, fluid.setValue(CRYSTALLIZING, true),
                            Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE)) {
                level.scheduleTick(next, this, CHAIN_DELAY_TICKS);
            }
        }
    }

    private static boolean touchesTrigger(final ServerLevel level, final BlockPos pos) {
        for (final Direction side : SIDES) {
            final BlockPos next = pos.relative(side);
            if (!level.hasChunkAt(next)) {
                continue;
            }
            final BlockState block = level.getBlockState(next);
            if (block.is(Blocks.ICE) || block.is(Blocks.PACKED_ICE)
                    || block.is(Blocks.BLUE_ICE) || block.is(Blocks.MAGMA_BLOCK)) {
                return true;
            }
        }
        return false;
    }
}
