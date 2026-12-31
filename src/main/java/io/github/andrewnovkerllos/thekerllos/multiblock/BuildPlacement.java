// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** 创造搭建只记录需补齐的空气格，保留已有结构及方块实体。 */
final class BuildPlacement {
    private record Cell(BlockPos pos, BlockState original, BlockState state) {}
    private final List<Cell> cells = new ArrayList<>();

    static boolean accessible(Level level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos);
    }

    static boolean clear(Level level, BlockPos pos, BlockState state) {
        return level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    void add(BlockPos pos, BlockState original, BlockState state) {
        cells.add(new Cell(pos.immutable(), original, state));
    }

    @Nullable
    BlockPos commit(Level level) {
        return commit(level, (pos, state) -> level.setBlock(pos, state, Block.UPDATE_ALL));
    }

    @Nullable
    BlockPos commit(Level level, BiPredicate<BlockPos, BlockState> write) {
        for (int i = 0; i < cells.size(); i++) {
            Cell cell = cells.get(i);
            if (!accessible(level, cell.pos) || !level.getBlockState(cell.pos).isAir()
                    || !clear(level, cell.pos, cell.state) || !write.test(cell.pos, cell.state)
                    || !level.getBlockState(cell.pos).is(cell.state.getBlock())) {
                // 逆序撤回本次已落位的方块，跳过被外部替换的格子。
                for (int j = i - 1; j >= 0; j--) {
                    Cell previous = cells.get(j);
                    BlockState current = level.getBlockState(previous.pos);
                    if (current.is(previous.state.getBlock())) {
                        // 虚无沙的 onRemove 会独立弹出核心，先在原位解除埋核。
                        if (current.getBlock() instanceof VoidSandBlock && current.getValue(VoidSandBlock.HAS_CORE)) {
                            level.setBlock(previous.pos, current.setValue(VoidSandBlock.HAS_CORE, false), Block.UPDATE_CLIENTS);
                        }
                        level.setBlock(previous.pos, previous.original, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
                return cell.pos;
            }
        }
        return null;
    }
}
