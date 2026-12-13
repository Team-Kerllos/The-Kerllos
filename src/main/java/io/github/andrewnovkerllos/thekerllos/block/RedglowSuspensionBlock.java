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

import java.util.function.Supplier;

public final class RedglowSuspensionBlock extends LiquidBlock {
    private static final BooleanProperty CRYSTALLIZING = BooleanProperty.create("crystallizing");
    private static final int CHAIN_DELAY_TICKS = 8;
    private static final Direction[] SIDES = Direction.values();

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
        level.sendParticles(TheKerllos.REDGLOW_CRYSTALLIZATION.get(), pos.getX() + 0.5d,
                pos.getY() + 1.08d, pos.getZ() + 0.5d, 12, 0.0d, 0.0d, 0.0d, 0.0d);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS,
                0.65f, 0.9f + random.nextFloat() * 0.2f);

        for (final Direction side : SIDES) {
            final BlockPos next = pos.relative(side);
            if (!level.hasChunkAt(next)) {
                continue;
            }
            final BlockState fluid = level.getBlockState(next);
            // 待结晶状态和计划刻随区块保存，重复到达的连锁不会重置计时。
            if (fluid.is(this) && fluid.getFluidState().isSource() && !fluid.getValue(CRYSTALLIZING)
                    && level.setBlock(next, fluid.setValue(CRYSTALLIZING, true),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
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
