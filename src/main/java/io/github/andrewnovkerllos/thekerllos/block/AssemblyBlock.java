// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AssemblyBlock extends BaseEntityBlock {
    private final boolean table;

    public AssemblyBlock(Properties properties, boolean table) {
        super(properties);
        this.table = table;
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return table ? ConstructAssemblyBlocks.TABLE_SHAPE : ConstructAssemblyBlocks.PEDESTAL_SHAPE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AssemblyEntity tile) {
            tile.setMaterialMana(stack);
        }
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblyEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                            BlockEntityType<T> type) {
        return table ? createTickerHelper(type, TheKerllos.ASSEMBLY_BE.get(), AssemblyEntity::tick) : null;
    }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                            InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AssemblyEntity tile) {
            if (!table) tile.exchange(player);
            else if (!tile.result().isEmpty()) tile.collect(player);
            else if (player.getMainHandItem().getItem() instanceof GravityStaffItem) tile.activate(player);
            else if (!tile.checkStructure()) player.displayClientMessage(Component.translatable("message.thekerllos.construct_assembly.incomplete"), true);
            else if (!tile.running()) player.openMenu(tile);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(state.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof AssemblyEntity tile) {
            tile.cancel();
            Containers.dropContents(level, pos, tile.items);
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), tile.result());
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
