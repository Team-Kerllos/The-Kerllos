// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** 支持斧头右键去皮与原版木质可燃性的柱状原木/木头方块，去皮时保留原有 {@link #AXIS} 朝向。 */
public final class StrippablePillarBlock extends RotatedPillarBlock {
    private final Supplier<? extends Block> strippedBlock;

    public StrippablePillarBlock(final Properties properties, final Supplier<? extends Block> strippedBlock) {
        super(properties);
        this.strippedBlock = strippedBlock;
    }

    @Override
    public int getFlammability(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final Direction direction) {
        return 5;
    }

    @Override
    public int getFireSpreadSpeed(final BlockState state, final BlockGetter level,
                                  final BlockPos pos, final Direction direction) {
        return 5;
    }

    @Override
    @Nullable
    public BlockState getToolModifiedState(final BlockState state,
                                           final UseOnContext context,
                                           final ToolAction toolAction,
                                           final boolean simulate) {
        if (toolAction == ToolActions.AXE_STRIP) {
            final BlockState target = strippedBlock.get().defaultBlockState();
            return target.hasProperty(AXIS) ? target.setValue(AXIS, state.getValue(AXIS)) : target;
        }
        return super.getToolModifiedState(state, context, toolAction, simulate);
    }
}
