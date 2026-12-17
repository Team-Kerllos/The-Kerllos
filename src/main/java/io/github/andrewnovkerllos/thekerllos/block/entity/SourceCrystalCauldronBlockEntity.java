// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceCrystalCauldronBlock;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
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
 * 本源镶晶炼药锅的方块实体：容量 {@value #CAPACITY} mB，**接受任意流体**（水、荧红悬浊液、魔力流体等），
 * 液面按原版炼药锅的三档水位（level 1~3）显示，经 Forge 流体能力对外暴露。
 */
public class SourceCrystalCauldronBlockEntity extends BlockEntity implements IFluidHandler {
    /** Tank capacity in mB (three vanilla cauldron "bottles" worth). */
    public static final int CAPACITY = 1000;
    /** Inner cavity in block space: the 12x12 opening at x/z 2..14. */
    public static final float INNER_MIN = 2.0f / 16.0f;
    public static final float INNER_MAX = 14.0f / 16.0f;
    /** Vanilla cauldron content floor: y = 4/16. */
    public static final float FLOOR = 4.0f / 16.0f;
    /** Surface heights of the three vanilla fill levels (level 1..3). */
    public static final float[] LEVEL_SURFACE = {0.0f, 9.0f / 16.0f, 12.0f / 16.0f, 15.0f / 16.0f};

    private static final String TAG_TANK = "Tank";
    public static final String TAG_ITEM_MANA = "ItemMana";
    private CompoundTag itemMana = new CompoundTag();

    private final FluidTank tank = new FluidTank(CAPACITY) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            syncBlockStateLevel();
            syncToTrackingPlayers();
            refreshConverterRegistration();
        }
    };
    private LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> tank);

    /**
     * 主动把方块实体数据包发给追踪该区块的玩家（含 64~192 格远视距），并保持方块 LEVEL 属性同步。
     */
    private void syncToTrackingPlayers() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        final ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
        final net.minecraft.world.level.ChunkPos chunkPos = new net.minecraft.world.level.ChunkPos(worldPosition);
        for (final net.minecraft.server.level.ServerPlayer player
                : serverLevel.getChunkSource().chunkMap.getPlayers(chunkPos, false)) {
            player.connection.send(packet);
        }
    }

    private void syncBlockStateLevel() {
        if (level == null || level.isClientSide) {
            return;
        }
        final BlockState state = getBlockState();
        final int target = fillLevel();
        if (state.hasProperty(SourceCrystalCauldronBlock.LEVEL)
                && state.getValue(SourceCrystalCauldronBlock.LEVEL) != target) {
            level.setBlock(worldPosition, state.setValue(SourceCrystalCauldronBlock.LEVEL, target),
                    Block.UPDATE_CLIENTS);
        }
    }

    public SourceCrystalCauldronBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_BE.get(), pos, state);
    }

    public FluidStack getFluid() {
        return tank.getFluid();
    }

    public CompoundTag getItemMana() {
        return itemMana.copy();
    }

    public void setItemMana(final CompoundTag source) {
        this.itemMana = sanitizeItemMana(source);
        setChanged();
    }

    private static CompoundTag sanitizeItemMana(final CompoundTag raw) {
        final CompoundTag clean = new CompoundTag();
        if (raw == null) {
            return clean;
        }
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            final int value = ManaStorage.get(raw, attribute);
            if (value > 0) {
                ManaStorage.set(clean, attribute, value);
            }
        }
        return clean;
    }

    /** Replaces the contents; triggers the NBT dirty and client sync hooks. */
    public void setFluid(final FluidStack stack) {
        // Forge 的 FluidTank.setFluid 只赋值、不调用 onContentsChanged（实现里直接 putfield return），
        // 所以这里必须手动标记脏数据并同步，否则客户端永远停在旧流体。
        tank.setFluid(stack);
        setChanged();
        syncBlockStateLevel();
        syncToTrackingPlayers();
        refreshConverterRegistration();
    }

    /** Keeps the suspension converter's water-cauldron registry in sync with our contents. */
    private void refreshConverterRegistration() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        final net.minecraft.world.level.material.Fluid fluid = tank.getFluid().getFluid();
        if (!tank.getFluid().isEmpty() && fluid.isSame(net.minecraft.world.level.material.Fluids.WATER)) {
            io.github.andrewnovkerllos.thekerllos.RedglowSuspensionConverter
                    .registerWaterCauldron(serverLevel, worldPosition);
        } else {
            io.github.andrewnovkerllos.thekerllos.RedglowSuspensionConverter
                    .unregisterWaterCauldron(serverLevel, worldPosition);
        }
    }

    /** 1..3, matching the vanilla cauldron fill levels; empty shows level 1 with no fluid rendered. */
    public int fillLevel() {
        if (tank.getFluidAmount() <= 0) {
            return 1;
        }
        return Math.max(1, Math.min(3, (int) Math.ceil(tank.getFluidAmount() * 3.0d / CAPACITY)));
    }

    /** Surface height for the renderer (0 when empty). */
    public float fluidSurfaceY() {
        if (tank.getFluidAmount() <= 0) {
            return 0.0f;
        }
        return LEVEL_SURFACE[fillLevel()];
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
        if (ManaStorage.total(itemMana) > 0L) {
            tag.put(TAG_ITEM_MANA, itemMana.copy());
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        itemMana = tag.contains(TAG_ITEM_MANA, Tag.TAG_COMPOUND)
                ? sanitizeItemMana(tag.getCompound(TAG_ITEM_MANA))
                : new CompoundTag();
        final CompoundTag tankTag = tag.contains(TAG_TANK, Tag.TAG_COMPOUND)
                ? tag.getCompound(TAG_TANK).copy() : new CompoundTag();
        // Sanitize hand-written NBT: a corrupt fluid name or over-capacity amount must not crash.
        if (tankTag.contains("FluidName", Tag.TAG_STRING)) {
            try {
                new ResourceLocation(tankTag.getString("FluidName"));
            } catch (final net.minecraft.ResourceLocationException exception) {
                tankTag.remove("FluidName");
            }
        }
        if (tankTag.contains("Amount", Tag.TAG_ANY_NUMERIC)) {
            tankTag.putInt("Amount", Math.max(0, Math.min(CAPACITY, tankTag.getInt("Amount"))));
        }
        tank.readFromNBT(tankTag);
        if (tank.getFluidAmount() > CAPACITY) {
            tank.getFluid().setAmount(CAPACITY);
        }
        refreshConverterRegistration();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        refreshConverterRegistration();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            io.github.andrewnovkerllos.thekerllos.RedglowSuspensionConverter
                    .unregisterWaterCauldron(serverLevel, worldPosition);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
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

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        fluidHandler = LazyOptional.of(() -> tank);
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
