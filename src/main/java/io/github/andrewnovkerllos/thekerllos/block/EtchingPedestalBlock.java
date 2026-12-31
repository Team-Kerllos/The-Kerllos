// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 蚀刻基座方块：与蚀刻台同源暗靛金属与黄铜镶边工艺。
 * 聚魔水晶只有直接以方块形式放置于蚀刻基座正上方时，才会被 9×9 范围内的蚀刻台识别并建立有效链接。
 */
public final class EtchingPedestalBlock extends Block implements EntityBlock {
    // 只保存制作材料属性，不能向蚀刻台供魔。
    public static final class Material extends BlockEntity {
        private CompoundTag mana = new CompoundTag();
        public Material(BlockPos pos, BlockState state) {
            super(TheKerllos.ETCHING_PEDESTAL_BE.get(),pos,state);
        }
        @Override protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (!mana.isEmpty()) tag.put("MaterialMana",mana.copy());
        }
        @Override public void load(CompoundTag tag) {
            super.load(tag);
            mana = tag.getCompound("MaterialMana").copy();
        }
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Material(pos,state); }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Material be) {
            be.mana = ManaStorage.peekItemTag(stack).copy();
            be.setChanged();
        }
    }

    private static final VoxelShape SHAPE = Shapes.or(
            box(2, 0, 2, 14, 2, 14),
            box(5, 0, 1, 11, 3, 4),
            box(5, 0, 12, 11, 3, 15),
            box(1, 0, 5, 4, 3, 11),
            box(12, 0, 5, 15, 3, 11),
            box(4, 2, 4, 12, 12, 12),
            box(3, 12, 3, 13, 13, 13),
            box(1, 13, 1, 15, 15, 15),
            box(1, 15, 1, 4, 16, 4),
            box(12, 15, 1, 15, 16, 4),
            box(1, 15, 12, 4, 16, 15),
            box(12, 15, 12, 15, 16, 15));

    public EtchingPedestalBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos,
                        final BlockState oldState, final boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos.above());
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos.above());
        }
    }
}
