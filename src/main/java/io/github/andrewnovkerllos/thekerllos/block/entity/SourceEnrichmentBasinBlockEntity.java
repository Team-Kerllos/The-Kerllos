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
    /** 主世界本源富集盆的被动蓄魔：每 1200 tick（1 分钟）自增 1 mB。 */
    public static final long PASSIVE_INTERVAL_TICKS = 1200L;
    public static final int PASSIVE_MB = 1;

    private final FluidTank tank = new FluidTank(CAPACITY, stack -> isManaFluid(stack)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            syncToClients();
            // 液量增加时由服务端发包喷汇聚粒子（客户端渲染器不参与生成）。
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                spawnAbsorptionIfGrew(serverLevel);
            }
        }
    };
    private final LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> tank);

    private ItemStack held = ItemStack.EMPTY;
    /** 服务端专用：上一次液量，用来判断"这次变多"（不入 NBT）。 */
    private int serverLastFluidAmount = -1;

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

    /** 客户端渲染器用：上一次画到的液量。 */
    public int getClientLastFluidAmount() {
        return serverLastFluidAmount;
    }

    public void setClientLastFluidAmount(final int amount) {
        this.serverLastFluidAmount = amount;
    }

    /** 液量增加时朝池心喷 10 颗本源吸收粒子；增量只触发一轮。 */
    private void spawnAbsorptionIfGrew(final net.minecraft.server.level.ServerLevel serverLevel) {
        final int amount = tank.getFluidAmount();
        final int last = serverLastFluidAmount;
        serverLastFluidAmount = amount;
        if (last < 0 || amount <= last) {
            return;
        }
        final double cx = worldPosition.getX() + 0.5d;
        final double cy = worldPosition.getY() + 0.95d;
        final double cz = worldPosition.getZ() + 0.5d;
        for (int i = 0; i < 10; i++) {
            final double angle = serverLevel.random.nextDouble() * Math.PI * 2.0d;
            final double radius = 1.0d + serverLevel.random.nextDouble() * 0.5d;
            final double px = cx + Math.cos(angle) * radius;
            final double pz = cz + Math.sin(angle) * radius;
            final double py = worldPosition.getY() + 0.35d + serverLevel.random.nextDouble() * 0.55d;
            serverLevel.sendParticles(
                    new io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions(cx, cy, cz),
                    px, py, pz, 1, 0.0d, 0.0d, 0.0d, 0.0d);
        }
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
        // 主世界的本源富集盆会自行从环境中凝聚魔力：每分钟 1 mB，直到池满。
        if (basinType() == ManaAttribute.MANA1
                && level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                && level.getGameTime() % PASSIVE_INTERVAL_TICKS == 0L) {
            tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), PASSIVE_MB),
                    IFluidHandler.FluidAction.EXECUTE);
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

    /**
     * 统一的“按件结算”入口：{@code charge} 只负责为**一个**物品付费，付成功才扣 1 个。
     * 整堆处理完才删除掉落物，剩下多少都原样留在掉落物里。
     * 任何转化都必须走这里，避免“删一堆只结算一份”的漏洞。
     */
    private void forEachItem(final net.minecraft.world.entity.item.ItemEntity drop,
                             final java.util.function.BooleanSupplier charge) {
        final ItemStack stack = drop.getItem();
        while (stack.getCount() > 0 && charge.getAsBoolean()) {
            stack.shrink(1);
        }
        if (stack.isEmpty()) {
            drop.discard();
        } else {
            drop.setItem(stack);
        }
    }

    /** 冰之碎片在此化为 {@value #ICE_SHARD_MB} mB 本源魔力，每个碎片单独结算。 */
    public int convertShard(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        final int[] converted = {0};
        forEachItem(drop, () -> {
            if (tank.getCapacity() - tank.getFluidAmount() < ICE_SHARD_MB) {
                return false;
            }
            if (tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), ICE_SHARD_MB),
                    IFluidHandler.FluidAction.EXECUTE) != ICE_SHARD_MB) {
                return false;
            }
            converted[0] += ICE_SHARD_MB;
            return true;
        });
        return converted[0];
    }

    /**
     * 铁锭逐件合成：每消耗 1 个铁锭 + {@value #ALLOY_COST_MB} mB 本源魔力产出 1 个冰霜钢锭，
     * 全部产物合并成一堆掉在富集盆正上方。催化剂（置物台上的冰之碎片）不消耗。
     *
     * @return 实际合成的冰霜钢锭数量
     */
    public int tryAlloyIron(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        // 镶嵌在置物台上的冰之碎片是催化剂：没有它不触发合成，它本身也不会被消耗。
        if (!held.is(TheKerllos.ICE_SHARD.get())) {
            return 0;
        }
        final int[] produced = {0};
        forEachItem(drop, () -> {
            if (!tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())
                    || tank.getFluidAmount() < ALLOY_COST_MB) {
                return false;
            }
            if (tank.drain(ALLOY_COST_MB, IFluidHandler.FluidAction.EXECUTE).getAmount() != ALLOY_COST_MB) {
                return false;
            }
            produced[0]++;
            return true;
        });
        if (produced[0] > 0 && level != null) {
            // Dropped above the basin, so it pops out on top of the pool rather than beside it.
            final net.minecraft.world.entity.item.ItemEntity output =
                    new net.minecraft.world.entity.item.ItemEntity(level,
                            worldPosition.getX() + 0.5d,
                            worldPosition.getY() + 1.15d,
                            worldPosition.getZ() + 0.5d,
                            new ItemStack(TheKerllos.FROST_STEEL_INGOT.get(), produced[0]));
            output.setDefaultPickUpDelay();
            level.addFreshEntity(output);
        }
        return produced[0];
    }

    /** The attribute this basin belongs to, taken from the block instance. */
    public ManaAttribute basinType() {
        return getBlockState().getBlock() instanceof
                io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock basin
                ? basin.basinType()
                : ManaAttribute.MANA1;
    }

    /**
     * Converts a dropped stack into fluid, one item at a time. The item's mana is a stack-level
     * value, so each item is paid {@code totalMana / count}: a stack is never consumed for less
     * than its per-item share, and a share of 0 leaves the drop untouched.
     *
     * @return the amount of fluid actually inserted, 0 when nothing matched
     */
    public int convertDrop(final net.minecraft.world.entity.item.ItemEntity drop, final ManaAttribute type) {
        final ItemStack stack = drop.getItem();
        // Blacklisted items (weapons, tools, accessories, ...) are never converted or destroyed.
        if (stack.is(io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags.ENRICHMENT_BLACKLIST)) {
            return 0;
        }
        final int totalMana = Math.max(0, ManaStorage.get(ManaStorage.peekItemTag(stack), type));
        final int perItem = stack.getCount() <= 0 ? 0 : totalMana / stack.getCount();
        if (perItem <= 0) {
            return 0;
        }
        final int[] converted = {0};
        forEachItem(drop, () -> {
            if (tank.getCapacity() - tank.getFluidAmount() < perItem) {
                return false;
            }
            if (tank.fill(new FluidStack(fluidFor(type), perItem),
                    IFluidHandler.FluidAction.EXECUTE) != perItem) {
                return false;
            }
            // Pay for this item out of the stack's own mana tag, so a pool-full interruption
            // cannot re-convert the same mana from the remaining stack later.
            final CompoundTag itemTag = ManaStorage.itemTag(stack);
            ManaStorage.set(itemTag, type, Math.max(0, ManaStorage.get(itemTag, type) - perItem));
            converted[0] += perItem;
            return true;
        });
        return converted[0];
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
        // Type-check both tags: a corrupted save (e.g. /data merge writing a wrong type)
        // must not break chunk loading with a ClassCastException-style read.
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
        final CompoundTag tankTag = tag.contains(TAG_TANK, Tag.TAG_COMPOUND)
                ? tag.getCompound(TAG_TANK) : new CompoundTag();
        // Sanitize hand-written NBT: a corrupt fluid name or over-capacity amount must neither
        // crash chunk loading nor overflow the pool surface.
        if (tankTag.contains("FluidName", Tag.TAG_STRING)) {
            try {
                new net.minecraft.resources.ResourceLocation(tankTag.getString("FluidName"));
            } catch (final net.minecraft.ResourceLocationException exception) {
                tankTag.remove("FluidName");
            }
        }
        if (tankTag.contains("Amount", Tag.TAG_INT)) {
            tankTag.putInt("Amount", Math.max(0, Math.min(CAPACITY, tankTag.getInt("Amount"))));
        }
        tank.readFromNBT(tankTag);
        if (!tank.getFluid().isEmpty() && !tank.isFluidValid(0, tank.getFluid())) {
            tank.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        }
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
