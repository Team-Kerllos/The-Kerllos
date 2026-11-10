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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 富集盆的方块实体：置物台上的一件物品 + 池内最多 {@link #CAPACITY} mB 的魔力流体。
 * 液体通过 Forge 流体能力对外暴露，因此任何流体容器或管道都能灌注/抽取。
 */
public class SourceEnrichmentBasinBlockEntity extends BlockEntity implements IFluidHandler {
    /** Total fluid capacity of the basin, in mB. */
    public static final int CAPACITY = 500;
    /** Inner pool footprint in block-space pixels: the 8x8 opening at x/z 4..12. */
    public static final float POOL_MIN = 4.0f / 16.0f;
    public static final float POOL_MAX = 12.0f / 16.0f;
    /** Inner floor and rim height: the pool is 4 pixels deep. */
    public static final float POOL_FLOOR = 12.0f / 16.0f;
    public static final float POOL_TOP = 15.5f / 16.0f;

    private static final String TAG_HELD = "Held";
    private static final String TAG_TANK = "Tank";

    private final FluidTank tank = new FluidTank(CAPACITY, stack -> isManaFluid(stack)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            syncToClients();
        }
    };
    private final LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> tank);

    private ItemStack held = ItemStack.EMPTY;

    public SourceEnrichmentBasinBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.SOURCE_ENRICHMENT_BASIN_BE.get(), pos, state);
    }

    /** Only the four Kerllos mana fluids may enter the pool. */
    public static boolean isManaFluid(final FluidStack stack) {
        return isManaFluid(stack.getFluid());
    }

    private static boolean isManaFluid(final Fluid fluid) {
        return fluid.isSame(ManaFluids.SOURCE.source.get())
                || fluid.isSame(ManaFluids.VOID.source.get())
                || fluid.isSame(ManaFluids.CONSTRUCT.source.get())
                || fluid.isSame(ManaFluids.FOURTH.source.get());
    }

    public ItemStack getHeld() {
        return held;
    }

    public void setHeld(final ItemStack stack) {
        this.held = stack;
        setChanged();
        syncToClients();
    }

    /** Read-only view of the stored fluid, used by the renderer and by commands. */
    public FluidStack getFluid() {
        return tank.getFluid();
    }

    /** 0 when empty, 1 when full. */
    public float fillRatio() {
        return tank.getFluidAmount() / (float) CAPACITY;
    }

    /** Height of the fluid surface inside the pool, empty below the floor line. */
    public float fluidSurfaceY() {
        return POOL_FLOOR + fillRatio() * (POOL_TOP - POOL_FLOOR);
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            // UPDATE_CLIENTS only: neighbours do not care, but every tracking client must redraw.
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        if (!held.isEmpty()) {
            tag.put(TAG_HELD, held.save(new CompoundTag()));
        }
        tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        // Type-check the tags: a corrupted save (e.g. /data merge writing a wrong type)
        // must not break chunk loading with a ClassCastException-style read.
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
        tank.readFromNBT(tag.getCompound(TAG_TANK));
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        // Always write both keys, even when empty, so clearing is pushed to the client.
        tag.put(TAG_HELD, held.save(new CompoundTag()));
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
