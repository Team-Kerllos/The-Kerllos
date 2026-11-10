// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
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
    /** 每个冰之碎片化作的本源魔力，mB。 */
    public static final int ICE_SHARD_MB = 10;
    /** 铁锭 + 本源魔力 → 冰霜钢锭 所需的魔力，mB。 */
    public static final int ALLOY_COST_MB = 100;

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

    /**
     * Called from the block ticker on the server: any dropped item carrying mana of this basin's
     * attribute is consumed and turned into that many mB of the matching fluid.
     */
    public void serverTick() {
        if (level == null || level.isClientSide || level.getGameTime() % 5L != 0L) {
            return;
        }
        final ManaAttribute type = ((io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock) getBlockState().getBlock()).basinType();
        final net.minecraft.world.phys.AABB pool = new net.minecraft.world.phys.AABB(
                worldPosition.getX() + POOL_MIN, worldPosition.getY() + POOL_FLOOR,
                worldPosition.getZ() + POOL_MIN,
                worldPosition.getX() + POOL_MAX, worldPosition.getY() + 1.25d,
                worldPosition.getZ() + POOL_MAX);
        for (final net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, pool)) {
            final ItemStack stack = drop.getItem();
            if (stack.is(io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags.ENRICHMENT_BLACKLIST)) {
                continue;
            }
            // Ice shards feed the pool directly; iron ingots wait for enough mana to alloy.
            if (stack.is(TheKerllos.ICE_SHARD.get())) {
                convertShard(drop);
            } else if (stack.is(net.minecraft.world.item.Items.IRON_INGOT)) {
                tryAlloyIron(drop);
            } else {
                convertDrop(drop, type);
            }
        }
    }

    /** 冰之碎片在此化为 {@value #ICE_SHARD_MB} mB 本源魔力，按“每个”结算，自身被删除。 */
    public int convertShard(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        final ItemStack stack = drop.getItem();
        int converted = 0;
        // A dropped stack holds many shards: convert one item at a time so a stack of 64 pays 640 mB
        // (or as many as the pool still has room for) instead of a single shard's worth.
        while (!stack.isEmpty() && stack.getCount() > 0) {
            final int space = tank.getCapacity() - tank.getFluidAmount();
            if (space < ICE_SHARD_MB) {
                break;
            }
            if (tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), ICE_SHARD_MB),
                    IFluidHandler.FluidAction.EXECUTE) != ICE_SHARD_MB) {
                break;
            }
            stack.shrink(1);
            converted += ICE_SHARD_MB;
        }
        if (stack.isEmpty()) {
            drop.discard();
        } else if (converted > 0) {
            drop.setItem(stack);
        }
        return converted;
    }

    /**
     * 铁锭留在池中，等池内本源魔力达到 {@value #ALLOY_COST_MB} mB 后消耗铁锭与魔力，
     * 在盆边生成一个冰霜钢锭掉落物。
     *
     * @return true when the alloy was produced
     */
    public boolean tryAlloyIron(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (basinType() != ManaAttribute.MANA1) {
            return false;
        }
        // 镶嵌在置物台上的冰之碎片是催化剂：没有它不触发合成，它本身也不会被消耗。
        if (!held.is(TheKerllos.ICE_SHARD.get())) {
            return false;
        }
        if (!tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())
                || tank.getFluidAmount() < ALLOY_COST_MB) {
            return false;
        }
        if (tank.drain(ALLOY_COST_MB, IFluidHandler.FluidAction.EXECUTE).getAmount() != ALLOY_COST_MB) {
            return false;
        }
        drop.discard();
        if (level != null) {
            // Dropped above the basin, so it pops out on top of the pool rather than beside it.
            final net.minecraft.world.entity.item.ItemEntity output =
                    new net.minecraft.world.entity.item.ItemEntity(level,
                            worldPosition.getX() + 0.5d,
                            worldPosition.getY() + 1.15d,
                            worldPosition.getZ() + 0.5d,
                            new ItemStack(TheKerllos.FROST_STEEL_INGOT.get()));
            output.setDefaultPickUpDelay();
            level.addFreshEntity(output);
        }
        return true;
    }

    /** The attribute this basin belongs to, taken from the block instance. */
    public ManaAttribute basinType() {
        return getBlockState().getBlock() instanceof
                io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock basin
                ? basin.basinType()
                : ManaAttribute.MANA1;
    }

    /**
     * Converts one dropped stack: its matching mana becomes fluid, the drop is removed.
     *
     * @return the amount of fluid actually inserted, 0 when nothing matched
     */
    public int convertDrop(final net.minecraft.world.entity.item.ItemEntity drop, final ManaAttribute type) {
        final ItemStack stack = drop.getItem();
        // Blacklisted items (weapons, tools, accessories, ...) are never converted or destroyed.
        if (stack.is(io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags.ENRICHMENT_BLACKLIST)) {
            return 0;
        }
        final CompoundTag mana = ManaStorage.peekItemTag(stack);
        final int available = Math.max(0, ManaStorage.get(mana, type));
        if (available <= 0) {
            return 0;
        }
        final int space = tank.getCapacity() - tank.getFluidAmount();
        if (space <= 0) {
            return 0;
        }
        final int converted = Math.min(available, space);
        final FluidStack toInsert = new FluidStack(fluidFor(type), converted);
        if (tank.fill(toInsert, IFluidHandler.FluidAction.EXECUTE) != converted) {
            return 0;
        }
        // The drop is consumed entirely, as requested: the item does not survive the conversion.
        drop.discard();
        return converted;
    }

    private static Fluid fluidFor(final ManaAttribute type) {
        return switch (type) {
            case MANA1 -> ManaFluids.SOURCE.source.get();
            case MANA2 -> ManaFluids.VOID.source.get();
            case MANA3 -> ManaFluids.CONSTRUCT.source.get();
            case MANA4 -> ManaFluids.FOURTH.source.get();
        };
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
