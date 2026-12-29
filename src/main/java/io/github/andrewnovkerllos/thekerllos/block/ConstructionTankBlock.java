// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ConstructionTankBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final int CAPACITY = 4000;
    public static final int CELL_CAPACITY = 1000;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 6);
    /** 罐体内腔渲染范围：位于四壁玻璃板（2..3 / 13..14）与上下内沿（4..12）之间。 */
    public static final float INNER_MIN = 3.0F / 16.0F;
    public static final float INNER_MAX = 13.0F / 16.0F;
    public static final float BOTTOM = 4.0F / 16.0F;
    public static final float TOP = 11.95F / 16.0F;

    private static final VoxelShape BODY = Shapes.or(box(1, 0, 1, 15, 3, 15), box(2, 3, 2, 14, 13, 14),
            box(1, 13, 1, 15, 15, 15));
    private static final VoxelShape Z = Shapes.or(BODY, box(3, 15, 6, 6, 16, 9), box(10, 15, 6, 13, 16, 9));
    private static final VoxelShape X = Shapes.or(BODY, box(6, 15, 3, 9, 16, 6), box(6, 15, 10, 9, 16, 13));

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
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Tank tank)) {
            return InteractionResult.PASS;
        }
        if (FluidUtil.interactWithFluidHandler(player, hand, tank)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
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

    /**
     * 衍构魔力储罐方块实体：容量 {@value #CAPACITY} mB，仅存储衍构魔力流体（{@code mana3}）。
     * 合成、放置、充能、管道流体输入输出、蚀刻台绑定与挖掘掉落共用同一份余额；其他附加属性仅随材料保留。
     */
    public static final class Tank extends BlockEntity implements IFluidHandler {
        private static final String TAG_MATERIAL_MANA = "MaterialMana";
        private CompoundTag mana = new CompoundTag();
        private LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> this);

        public Tank(BlockPos pos, BlockState state) {
            super(TheKerllos.CONSTRUCTION_TANK_BE.get(), pos, state);
        }

        public int amount() {
            return Math.max(0, Math.min(CAPACITY, ManaStorage.get(mana, ManaAttribute.MANA3)));
        }

        public float fillRatio() {
            return amount() / (float) CAPACITY;
        }

        public float fluidSurfaceY() {
            return BOTTOM + fillRatio() * (TOP - BOTTOM);
        }

        public FluidStack getFluid() {
            final int current = amount();
            return current > 0 ? new FluidStack(ManaFluids.CONSTRUCT.source.get(), current) : FluidStack.EMPTY;
        }

        public boolean isConstructMana(final FluidStack stack) {
            return !stack.isEmpty() && stack.getFluid().isSame(ManaFluids.CONSTRUCT.source.get());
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
            final int clamped = Math.max(0, Math.min(CAPACITY, value));
            ManaStorage.set(mana, ManaAttribute.MANA3, clamped);
            setChanged();
            if (level != null) {
                BlockState state = getBlockState();
                int bars = segments(clamped, CAPACITY);
                if (state.getValue(CHARGE) != bars) {
                    state = state.setValue(CHARGE, bars);
                    level.setBlock(worldPosition, state, Block.UPDATE_CLIENTS);
                }
                if (level instanceof net.minecraft.server.level.ServerLevel server) {
                    server.getChunkSource().blockChanged(worldPosition);
                }
            }
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(final int tankIndex) {
            return tankIndex == 0 ? getFluid() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(final int tankIndex) {
            return tankIndex == 0 ? CAPACITY : 0;
        }

        @Override
        public boolean isFluidValid(final int tankIndex, final @NotNull FluidStack stack) {
            return tankIndex == 0 && isConstructMana(stack);
        }

        @Override
        public int fill(final FluidStack resource, final FluidAction action) {
            if (isRemoved() || !isConstructMana(resource)) {
                return 0;
            }
            final int current = amount();
            final int accepted = Math.min(CAPACITY - current, resource.getAmount());
            if (accepted <= 0) {
                return 0;
            }
            if (action.execute()) {
                update(current + accepted);
            }
            return accepted;
        }

        @Override
        public @NotNull FluidStack drain(final FluidStack resource, final FluidAction action) {
            if (isRemoved() || !isConstructMana(resource)) {
                return FluidStack.EMPTY;
            }
            return drain(resource.getAmount(), action);
        }

        @Override
        public @NotNull FluidStack drain(final int maxDrain, final FluidAction action) {
            if (isRemoved() || maxDrain <= 0) {
                return FluidStack.EMPTY;
            }
            final int current = amount();
            final int drained = Math.min(current, maxDrain);
            if (drained <= 0) {
                return FluidStack.EMPTY;
            }
            if (action.execute()) {
                update(current - drained);
            }
            return new FluidStack(ManaFluids.CONSTRUCT.source.get(), drained);
        }

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(final @NotNull Capability<T> cap,
                                                          final @Nullable Direction side) {
            if (cap == ForgeCapabilities.FLUID_HANDLER) {
                return fluidHandler.cast();
            }
            return super.getCapability(cap, side);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            fluidHandler.invalidate();
        }

        @Override
        public void reviveCaps() {
            super.reviveCaps();
            fluidHandler = LazyOptional.of(() -> this);
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (!mana.isEmpty() && ManaStorage.total(mana) > 0L) {
                tag.put(TAG_MATERIAL_MANA, mana.copy());
            }
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            mana = tag.getCompound(TAG_MATERIAL_MANA).copy();
            final int clamped = amount();
            if (ManaStorage.get(mana, ManaAttribute.MANA3) != clamped) {
                ManaStorage.set(mana, ManaAttribute.MANA3, clamped);
            }
        }

        @Override
        public CompoundTag getUpdateTag() {
            final CompoundTag tag = super.getUpdateTag();
            tag.put(TAG_MATERIAL_MANA, mana.copy());
            return tag;
        }

        @Override
        public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket pkt) {
            final CompoundTag tag = pkt.getTag();
            if (tag != null) {
                load(tag);
            }
        }
    }
}
