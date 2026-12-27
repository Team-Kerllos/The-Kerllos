// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ConstructionTankBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final int CAPACITY = 4000;
    public static final int CELL_CAPACITY = 1000;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 6);
    private static final VoxelShape BODY = Shapes.or(box(1,0,1,15,3,15), box(2,3,2,14,13,14),
            box(1,13,1,15,15,15));
    private static final VoxelShape Z = Shapes.or(BODY, box(3,15,6,6,16,9), box(10,15,6,13,16,9));
    private static final VoxelShape X = Shapes.or(BODY, box(6,15,3,9,16,6), box(6,15,10,9,16,13));

    public ConstructionTankBlock() {
        super(Properties.copy(Blocks.IRON_BLOCK).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(CHARGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CHARGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? Z : X;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Tank(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Tank tank) {
            tank.mana = ManaStorage.peekItemTag(stack).copy();
            tank.update(tank.amount());
        }
    }

    public static int limit(ItemStack stack, ManaAttribute attribute) {
        if (attribute == ManaAttribute.MANA3) {
            if (stack.is(TheKerllos.CONSTRUCTION_CELL.get())) return CELL_CAPACITY;
            if (stack.is(TheKerllos.CONSTRUCTION_TANK_ITEM.get())) return CAPACITY;
        }
        return Integer.MAX_VALUE;
    }

    // 保留满格专用图，避免刚扣一次魔力仍显示满电。
    public static int segments(int value, int capacity) {
        return value <= 0 ? 0 : value >= capacity ? 6 : 1 + (value - 1) * 5 / capacity;
    }

    public static ItemStack chargedCell() {
        ItemStack cell = new ItemStack(TheKerllos.CONSTRUCTION_CELL.get());
        ManaStorage.set(ManaStorage.itemTag(cell), ManaAttribute.MANA3, CELL_CAPACITY);
        return cell;
    }

    public static float cellLevel(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(ManaStorage.TAG_KEY);
        return tag == null ? 0 : segments(ManaStorage.get(tag, ManaAttribute.MANA3), CELL_CAPACITY) / 6F;
    }

    // 合成、放置、充能与掉落共用一份余额。其他属性只随材料保存。
    public static final class Tank extends BlockEntity {
        private CompoundTag mana = new CompoundTag();

        public Tank(BlockPos pos, BlockState state) {
            super(TheKerllos.CONSTRUCTION_TANK_BE.get(), pos, state);
        }

        public int amount() {
            return Math.max(0, Math.min(CAPACITY, ManaStorage.get(mana, ManaAttribute.MANA3)));
        }

        public boolean drain(int cost) {
            if (cost <= 0 || cost > amount() || isRemoved() || level == null || level.isClientSide) return false;
            update(amount() - cost);
            return true;
        }

        public void refill() {
            if (level != null && !level.isClientSide && !isRemoved()) update(CAPACITY);
        }

        private void update(int value) {
            ManaStorage.set(mana, ManaAttribute.MANA3, value);
            setChanged();
            BlockState state = getBlockState();
            int bars = segments(value, CAPACITY);
            if (level != null && state.getValue(CHARGE) != bars) {
                level.setBlock(worldPosition, state.setValue(CHARGE, bars), Block.UPDATE_CLIENTS);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            tag.put("MaterialMana", mana.copy());
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            mana = tag.getCompound("MaterialMana").copy();
        }
    }
}
