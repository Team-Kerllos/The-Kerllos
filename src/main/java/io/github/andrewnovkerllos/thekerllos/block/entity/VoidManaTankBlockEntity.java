// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 虚无魔力储罐的方块实体：容量 {@value #CAPACITY} mB，只接受虚无魔力，默认空。
 * 液体经 Forge 流体能力从任意面暴露，渲染端按存量映射液面。
 */
public class VoidManaTankBlockEntity extends BlockEntity implements IFluidHandler {
    /** Tank capacity in mB. */
    public static final int CAPACITY = 1000;
    /** Inner cavity in block space: 8x8 opening between the pane walls. */
    public static final float INNER_MIN = 4.0f / 16.0f;
    public static final float INNER_MAX = 12.0f / 16.0f;
    /** Fluid rests on the upper base plate and must stay below the cap. */
    public static final float BOTTOM = 2.0f / 16.0f;
    public static final float TOP = 11.9f / 16.0f;

    private static final String TAG_TANK = "Tank";

    private final FluidTank tank = new FluidTank(CAPACITY, this::isVoidMana) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    };
    private final LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> tank);

    public VoidManaTankBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.VOID_MANA_TANK_BE.get(), pos, state);
    }

    /** Only void mana (mana2) may enter this tank. */
    public boolean isVoidMana(final FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid().isSame(ManaFluids.VOID.source.get());
    }

    public FluidStack getFluid() {
        return tank.getFluid();
    }

    /** 0 when empty, 1 when full. */
    public float fillRatio() {
        return tank.getFluidAmount() / (float) CAPACITY;
    }

    /** Surface height inside the glass: bottom plate to just under the cap. */
    public float fluidSurfaceY() {
        return BOTTOM + fillRatio() * (TOP - BOTTOM);
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        if (tag.contains(TAG_TANK, Tag.TAG_COMPOUND)) {
            tank.readFromNBT(tag.getCompound(TAG_TANK));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        // Always written, so emptying the tank reaches the client too.
        tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
        return tag;
    }

    @Override
    public void handleUpdateTag(final CompoundTag tag) {
        load(tag);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(final Connection connection, final ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) {
            load(packet.getTag());
        }
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(final @NotNull Capability<T> capability,
                                                      final @Nullable Direction side) {
        if (capability == ForgeCapabilities.FLUID_HANDLER) {
            return fluidHandler.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluidHandler.invalidate();
    }

    // ---------------------------------------------------------------- IFluidHandler

    @Override
    public int getTanks() {
        return tank.getTanks();
    }

    @Override
    public @NotNull FluidStack getFluidInTank(final int tankIndex) {
        return tank.getFluidInTank(tankIndex);
    }

    @Override
    public int getTankCapacity(final int tankIndex) {
        return tank.getTankCapacity(tankIndex);
    }

    @Override
    public boolean isFluidValid(final int tankIndex, final @NotNull FluidStack stack) {
        return tank.isFluidValid(tankIndex, stack);
    }

    @Override
    public int fill(final FluidStack resource, final FluidAction action) {
        return tank.fill(resource, action);
    }

    @Override
    public @NotNull FluidStack drain(final FluidStack resource, final FluidAction action) {
        return tank.drain(resource, action);
    }

    @Override
    public @NotNull FluidStack drain(final int maxDrain, final FluidAction action) {
        return tank.drain(maxDrain, action);
    }
}
