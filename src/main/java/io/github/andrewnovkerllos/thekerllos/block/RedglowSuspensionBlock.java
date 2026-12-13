// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

import java.util.ArrayDeque;
import java.util.function.Supplier;

public final class RedglowSuspensionBlock extends LiquidBlock {
    private static final Direction[] SIDES = Direction.values();

    public RedglowSuspensionBlock(final Supplier<? extends FlowingFluid> fluid, final Properties properties) {
        super(fluid, properties);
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
        if (!state.getFluidState().isSource() || !touchesTrigger(level, pos)) {
            return;
        }
        final BlockState crystal = TheKerllos.REDGLOW_CRYSTAL_BLOCK.get().defaultBlockState();
        final ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
        if (level.setBlock(pos, crystal, Block.UPDATE_ALL)) {
            frontier.addLast(pos);
        }
        while (!frontier.isEmpty()) {
            final BlockPos current = frontier.removeFirst();
            for (final Direction side : SIDES) {
                final BlockPos next = current.relative(side);
                if (!level.hasChunkAt(next)) {
                    continue;
                }
                final BlockState fluid = level.getBlockState(next);
                // 入队前替换，每个源头只处理一次，流动液体不能传递结晶。
                if (fluid.is(this) && fluid.getFluidState().isSource()
                        && level.setBlock(next, crystal, Block.UPDATE_ALL)) {
                    frontier.addLast(next);
                }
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
