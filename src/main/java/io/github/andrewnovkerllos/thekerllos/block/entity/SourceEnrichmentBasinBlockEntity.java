// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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

import java.util.List;

/**
 * 富集池的方块实体：置物台上的一件物品 + 池内最多 {@link #CAPACITY} mB 的魔力流体。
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

    private static final Direction[] OUTLETS = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
    private static final String TAG_HELD = "Held";
    private static final String TAG_TANK = "Tank";
    /** 每个冰之碎片化作的本源魔力，mB。 */
    public static final int ICE_SHARD_MB = 10;
    /** 每个本源结晶化作的本源魔力，mB。 */
    public static final int SOURCE_CRYSTAL_MB = 25;
    /** 每件堆肥桶可接收物品化作的本源魔力，mB。 */
    public static final int COMPOSTABLE_MB = 5;
    /** 铁锭 + 本源魔力 → 冰霜钢锭 所需的魔力，mB。 */
    public static final int ALLOY_COST_MB = 100;
    /** 原版建筑方块（石英柱/石砖/錾制石砖）+ 本源魔力 → 本源建筑方块 所需的魔力，mB（本源结晶催化）。 */
    public static final int SOURCE_BLOCK_INFUSE_COST_MB = 100;
    /** 萤红混合粉 → 充能萤红混合粉 所需的魔力，mB（红石火把催化）。 */
    public static final int CHARGE_DUST_COST_MB = 500;
    /** 每个充能萤红混合粉固定携带的本源魔力。 */
    public static final int CHARGED_DUST_MANA = 500;

    public static ItemStack createFrostSteelIngot() {
        return ManaConservation.assemble(new ItemStack(TheKerllos.FROST_STEEL_INGOT.get()),
                ALLOY_COST_MB, 0, List.of());
    }

    public static ItemStack createTidalCrystal() {
        return ManaConservation.assemble(new ItemStack(TheKerllos.TIDAL_CRYSTAL.get()),
                CAPACITY, 0, List.of(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get())));
    }

    public static ItemStack createChargedDust() {
        final ItemStack charged = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
        ManaStorage.set(ManaStorage.itemTag(charged), ManaAttribute.MANA1, CHARGED_DUST_MANA);
        return charged;
    }

    public static ItemStack createCrystalCauldron() {
        return ManaConservation.assemble(new ItemStack(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get()),
                CAULDRON_COST_MB, 0, List.of());
    }

    public static ItemStack createSourceSapling() {
        return ManaConservation.assemble(new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get()),
                SOURCE_SAPLING_COST_MB, 0, List.of());
    }
    /** 炼药锅 + 水桶 → 本源镶晶炼药锅 + 空桶 所需的魔力，mB（满池）。 */
    public static final int CAULDRON_COST_MB = 500;
    /** 任意树苗 + 一份试剂 → 本源树苗所需的魔力（满池）。 */
    public static final int SOURCE_SAPLING_COST_MB = CAPACITY;
    /** 主世界本源富集池的被动蓄魔：每 1200 tick（1 分钟）自增 1 mB。 */
    public static final long PASSIVE_INTERVAL_TICKS = 1200L;
    public static final int PASSIVE_MB = 1;

    private final FluidTank tank = new FluidTank(CAPACITY, stack -> isManaFluid(stack)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            updateCrystalAppearance();
            syncToClients();
            // 液量增加时由服务端发包喷汇聚粒子（客户端渲染器不参与生成）。
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                spawnAbsorptionIfGrew(serverLevel);
            }
        }
    };
    private LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> tank);

    private ItemStack held = ItemStack.EMPTY;
    /** 服务端专用：上一次液量，用来判断"这次变多"（不入 NBT）。 */
    private int serverLastFluidAmount = -1;
    /** 服务端专用：同 tick 粒子发射节流，防止整组冰之碎片同刻触发数百颗粒子。 */
    private long lastAbsorptionParticleTick = Long.MIN_VALUE;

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

    /** 液量增加时朝池心喷 10 颗本源吸收粒子；同一游戏刻最多触发一轮。 */
    private void spawnAbsorptionIfGrew(final net.minecraft.server.level.ServerLevel serverLevel) {
        final int amount = tank.getFluidAmount();
        final int last = serverLastFluidAmount;
        serverLastFluidAmount = amount;
        if (amount <= last) {
            return;
        }
        final long now = serverLevel.getGameTime();
        if (now == lastAbsorptionParticleTick) {
            return;
        }
        lastAbsorptionParticleTick = now;
        final double cx = worldPosition.getX() + 0.5d;
        final double cy = worldPosition.getY() + 0.95d;
        final double cz = worldPosition.getZ() + 0.5d;
        // One packet for all ten particles: they scatter around the pool rim by the offsets.
        serverLevel.sendParticles(
                new io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions(cx, cy, cz),
                cx, cy, cz, 10, 0.5d, 0.3d, 0.5d, 0.0d);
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
        // 旧存档和直接写入 NBT 的液量也需要与方块外观对齐。
        updateCrystalAppearance();
        // Resolve the basin type once; it drives both the passive accumulation and the conversion.
        final ManaAttribute type = basinType();
        // 主世界的本源富集池会自行从环境中凝聚魔力：每分钟 1 mB，直到池满。
        // Stagger by position so a field of basins does not all tick in the same minute.
        // The phase must stay a multiple of 5 so it aligns with the %5 tick gate above.
        if (type == ManaAttribute.MANA1
                && level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                && Math.floorMod(level.getGameTime()
                        + Math.floorMod(worldPosition.hashCode(), PASSIVE_INTERVAL_TICKS / 5L) * 5L,
                        PASSIVE_INTERVAL_TICKS) == 0L) {
            tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), PASSIVE_MB),
                    IFluidHandler.FluidAction.EXECUTE);
        }
        final net.minecraft.world.phys.AABB pool = new net.minecraft.world.phys.AABB(
                worldPosition.getX() + POOL_MIN, worldPosition.getY() + POOL_FLOOR,
                worldPosition.getZ() + POOL_MIN,
                worldPosition.getX() + POOL_MAX, worldPosition.getY() + 1.25d,
                worldPosition.getZ() + POOL_MAX);
        final java.util.List<net.minecraft.world.entity.item.ItemEntity> drops =
                new java.util.ArrayList<>(level.getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class, pool));
        // 双物品配方先结算，避免原料被当作普通投料吸收。
        tryMakeCrystalCauldron(drops);
        boolean hasCauldronDrop = false;
        boolean hasWaterBucketDrop = false;
        for (final ItemEntity drop : drops) {
            if (drop.isRemoved() || !acceptsInput(drop.getItem())) {
                continue;
            }
            if (drop.getItem().is(Items.CAULDRON)) {
                hasCauldronDrop = true;
            } else if (drop.getItem().is(Items.WATER_BUCKET)) {
                hasWaterBucketDrop = true;
            }
        }
        final boolean cauldronPairWaiting = hasCauldronDrop && hasWaterBucketDrop;
        final boolean saplingCatalyst = held.is(ItemTags.SAPLINGS);
        if (saplingCatalyst) {
            tryMakeSourceSapling(drops);
        }
        for (final ItemEntity drop : drops) {
            if (drop.isRemoved()) {
                continue;
            }
            final ItemStack stack = drop.getItem();
            if (!acceptsInput(stack)
                    || (cauldronPairWaiting && (stack.is(Items.CAULDRON) || stack.is(Items.WATER_BUCKET)))
                    || (saplingCatalyst && (stack.is(ItemTags.SAPLINGS)
                    || stack.is(TheKerllosTags.SOURCE_SAPLING_REAGENTS)))) {
                continue;
            }
            // Ice shards, source crystals, and compostables feed the pool; iron/redglow craft when catalyzed.
            if (stack.is(TheKerllos.ICE_SHARD.get())) {
                if (convertDrop(drop, type) == 0 && !drop.isRemoved()) {
                    convertShard(drop);
                }
            } else if (stack.is(Items.GOLD_INGOT)) {
                tryFullPoolInfusion(drop, TheKerllos.SOURCE_GILDED_INGOT.get());
            } else if (stack.is(TheKerllos.SOURCE_CRYSTAL.get())) {
                if (held.is(Items.SPONGE)) {
                    tryFullPoolInfusion(drop, TheKerllos.TIDAL_CRYSTAL.get());
                } else if (convertDrop(drop, type) == 0 && !drop.isRemoved()) {
                    convertSourceCrystal(drop);
                }
            } else if (stack.is(net.minecraft.world.item.Items.IRON_INGOT)) {
                if (!held.is(TheKerllos.ICE_SHARD.get())) {
                    convertDrop(drop, type);
                } else {
                    tryAlloyIron(drop);
                }
            } else if (stack.is(net.minecraft.world.item.Items.QUARTZ_PILLAR)
                    || stack.is(Items.STONE_BRICKS) || stack.is(Items.CHISELED_STONE_BRICKS)) {
                if (!held.is(TheKerllos.SOURCE_CRYSTAL.get())) {
                    convertDrop(drop, type);
                } else {
                    tryInfuseSourceBlock(drop);
                }
            } else if (stack.is(TheKerllos.REDGLOW_MIXED_DUST.get())) {
                if (!held.is(Items.REDSTONE_TORCH)) {
                    // Powder without the redstone-torch catalyst still goes through the normal
                    // "carried mana becomes fluid" path (normally 0, since it carries no mana).
                    convertDrop(drop, type);
                } else {
                    tryChargeRedglow(drop);
                }
            } else {
                if (convertDrop(drop, type) == 0
                        && !drop.isRemoved()
                        && isCompostableFeed(drop.getItem())) {
                    convertCompostable(drop);
                }
            }
        }
    }

    /** 投入池中的物品受黑名单约束，任何武器均不得作为富集池魔力来源；置物台上的催化剂独立判定。 */
    public static boolean acceptsInput(final ItemStack stack) {
        return !stack.isEmpty() && !stack.is(TheKerllosTags.ENRICHMENT_BLACKLIST) && !isWeapon(stack);
    }

    /** 判定物品是否为武器（剑、三叉戟、弓弩、斧、本模组法杖武器或带有正主手攻击力加成的装备）。 */
    private static boolean isWeapon(final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        final Item item = stack.getItem();
        if (item instanceof SwordItem
                || item instanceof TridentItem
                || item instanceof ProjectileWeaponItem
                || item instanceof AxeItem
                || stack.is(ItemTags.SWORDS)
                || stack.is(TheKerllos.USURPER.get())
                || stack.is(TheKerllos.REAPER.get())
                || stack.is(TheKerllos.VOID_BLADE.get())) {
            return true;
        }
        for (final AttributeModifier modifier : stack.getAttributeModifiers(EquipmentSlot.MAINHAND)
                .get(Attributes.ATTACK_DAMAGE)) {
            if (modifier.getAmount() > 0.0d) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSaplingInput(final ItemStack stack) {
        return acceptsInput(stack) && stack.is(ItemTags.SAPLINGS) && !stack.is(TheKerllos.SOURCE_SAPLING_ITEM.get());
    }

    public static boolean isSaplingReagent(final ItemStack stack) {
        return acceptsInput(stack) && stack.is(TheKerllosTags.SOURCE_SAPLING_REAGENTS)
                && !stack.is(TheKerllos.SOURCE_SAPLING_ITEM.get());
    }

    /** 消耗两种投入物各一件，置物台上的树苗保留。 */
    public int tryMakeSourceSapling(final List<ItemEntity> drops) {
        if (level == null || level.isClientSide || basinType() != ManaAttribute.MANA1
                || !held.is(ItemTags.SAPLINGS) || tank.getFluidAmount() < SOURCE_SAPLING_COST_MB
                || !tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())) {
            return 0;
        }
        ItemEntity sapling = null;
        ItemEntity reagent = null;
        for (final ItemEntity drop : drops) {
            final ItemStack stack = drop.getItem();
            if (drop.isRemoved()) {
                continue;
            }
            if (sapling == null && isSaplingInput(stack)) {
                sapling = drop;
            } else if (reagent == null && isSaplingReagent(stack)) {
                reagent = drop;
            }
            if (sapling != null && reagent != null) {
                final ItemStack result = ManaConservation.assemble(
                        new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get()),
                        SOURCE_SAPLING_COST_MB, 0,
                        List.of(sapling.getItem(), reagent.getItem()));
                if (result.isEmpty()) {
                    return 0;
                }
                // 先确认池沿可出料，四侧受阻时保留材料和魔力，等待下一次扫描。
                final Vec3 outlet = findOutlet(0.45d);
                if (outlet == null || tank.drain(SOURCE_SAPLING_COST_MB, FluidAction.EXECUTE).getAmount()
                        != SOURCE_SAPLING_COST_MB) {
                    return 0;
                }
                consumeOne(sapling);
                consumeOne(reagent);
                spawnAt(result, outlet);
                return 1;
            }
        }
        return 0;
    }

    /**
     * 本源镶晶炼药锅的配方：池内有 {@value #CAULDRON_COST_MB} mB 本源魔力时，同时投入
     * 1 个原版炼药锅与 1 个水桶（无需催化剂），产出 1 个本源镶晶炼药锅 + 1 个空桶。
     *
     * @return 实际合成的数量（0 或 1）
     */
    public int tryMakeCrystalCauldron(
            final java.util.List<net.minecraft.world.entity.item.ItemEntity> drops) {
        if (basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        net.minecraft.world.entity.item.ItemEntity cauldronDrop = null;
        net.minecraft.world.entity.item.ItemEntity bucketDrop = null;
        for (final net.minecraft.world.entity.item.ItemEntity drop : drops) {
            if (drop.isRemoved() || !acceptsInput(drop.getItem())) {
                continue;
            }
            if (cauldronDrop == null
                    && drop.getItem().is(net.minecraft.world.item.Items.CAULDRON)) {
                cauldronDrop = drop;
            } else if (bucketDrop == null
                    && drop.getItem().is(net.minecraft.world.item.Items.WATER_BUCKET)) {
                bucketDrop = drop;
            }
        }
        if (cauldronDrop == null || bucketDrop == null) {
            return 0;
        }
        if (!tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())
                || tank.getFluidAmount() < CAULDRON_COST_MB) {
            return 0;
        }
        final ItemStack result = ManaConservation.assemble(
                new ItemStack(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get()),
                CAULDRON_COST_MB, 0,
                List.of(cauldronDrop.getItem(), bucketDrop.getItem()));
        if (result.isEmpty()) {
            return 0;
        }
        if (tank.drain(CAULDRON_COST_MB, IFluidHandler.FluidAction.EXECUTE).getAmount()
                != CAULDRON_COST_MB) {
            return 0;
        }
        consumeOne(cauldronDrop);
        consumeOne(bucketDrop);
        if (level != null) {
            spawnAbove(result, 0.0d);
            spawnAbove(new ItemStack(net.minecraft.world.item.Items.BUCKET), 0.3d);
        }
        return 1;
    }

    /** 满池单件转化，置物台内容不消耗。未满池或出料受阻时保留原料。 */
    private void tryFullPoolInfusion(ItemEntity drop, Item output) {
        if (basinType() != ManaAttribute.MANA1 || tank.getFluidAmount() < CAPACITY
                || !tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())) return;
        Vec3 outlet = findOutlet(0.45d);
        if (outlet == null) return;
        ItemStack result = ManaConservation.assemble(new ItemStack(output), CAPACITY, 0, List.of(drop.getItem()));
        if (result.isEmpty()) return;
        tank.drain(CAPACITY, IFluidHandler.FluidAction.EXECUTE);
        consumeOne(drop);
        spawnAt(result, outlet);
    }

    @Nullable
    private Vec3 findOutlet(final double offset) {
        final Vec3 center = Vec3.atBottomCenterOf(worldPosition).add(0, 1.15d, 0);
        if (offset == 0.0d) {
            return center;
        }
        for (final Direction side : OUTLETS) {
            final Vec3 point = center.relative(side, offset);
            // 检查从池沿到抛出最高点的空间，防止物品被相邻方块挤回池口。
            if (level.noCollision(new AABB(point.x - 0.125d, worldPosition.getY() + 1.0d, point.z - 0.125d,
                    point.x + 0.125d, point.y + 0.5d, point.z + 0.125d))) {
                return point;
            }
        }
        return null;
    }

    private void spawnAbove(final ItemStack stack, final double offset) {
        final Vec3 point = findOutlet(offset);
        // 原有空桶和充能粉保留东侧偏移兜底，避免充能粉退回池心。
        spawnAt(stack, point != null ? point : Vec3.atBottomCenterOf(worldPosition).add(offset, 1.15d, 0));
    }

    private void spawnAt(final ItemStack stack, final Vec3 point) {
        final ItemEntity output = new ItemEntity(level, point.x, point.y, point.z, stack, 0.0d, 0.12d, 0.0d);
        output.setDefaultPickUpDelay();
        level.addFreshEntity(output);
    }

    /** Shrinks the drop by one item, discarding it when the stack runs out. */
    private static void consumeOne(final net.minecraft.world.entity.item.ItemEntity drop) {
        final ItemStack stack = drop.getItem().copy();
        stack.shrink(1);
        if (stack.isEmpty()) {
            drop.discard();
        } else {
            drop.setItem(stack);
        }
    }

    /**
     * 统一的“按件结算”入口：{@code charge} 只负责为**一个**物品付费，付成功才扣 1 个。
     * 整堆处理完才删除掉落物，剩下多少都原样留在掉落物里。
     * 任何转化都必须走这里，避免“删一堆只结算一份”的漏洞。
     */
    private void forEachItem(final net.minecraft.world.entity.item.ItemEntity drop,
                             final java.util.function.BooleanSupplier charge) {
        final ItemStack stack = drop.getItem().copy();
        final int before = stack.getCount();
        while (stack.getCount() > 0 && charge.getAsBoolean()) {
            stack.shrink(1);
        }
        if (stack.isEmpty()) {
            drop.discard();
        } else if (stack.getCount() != before) {
            drop.setItem(stack);
        }
    }

    /** 物品是否携带任意正数魔力 NBT（避免将玩家注入其他属性魔力的可堆肥物品按 5 mB 误消耗）。 */
    private static boolean hasAnyMana(final ItemStack stack) {
        final CompoundTag manaTag = ManaStorage.peekItemTag(stack);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (ManaStorage.get(manaTag, attribute) > 0) {
                return true;
            }
        }
        return false;
    }

    /** 富集池可堆肥的物品。专用投料和催化原料优先使用各自的结算分支。 */
    public static boolean isCompostableFeed(final ItemStack stack) {
        return acceptsInput(stack)
                && !stack.is(TheKerllos.ICE_SHARD.get()) && !stack.is(TheKerllos.SOURCE_CRYSTAL.get())
                && !stack.is(Items.IRON_INGOT) && !stack.is(TheKerllos.REDGLOW_MIXED_DUST.get())
                && !stack.is(Items.QUARTZ_PILLAR) && !stack.is(Items.STONE_BRICKS)
                && !stack.is(Items.CHISELED_STONE_BRICKS)
                && net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES.getFloat(stack.getItem()) > 0.0f;
    }

    /**
     * 冰之碎片在此化为 {@value #ICE_SHARD_MB} mB 本源魔力，每个碎片单独结算；
     * 池内剩余空间不足 {@value #ICE_SHARD_MB} mB 时直接充满并消耗该碎片，已满则不消耗。
     */
    public int convertShard(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (!drop.getItem().is(TheKerllos.ICE_SHARD.get())) {
            return 0;
        }
        return convertFixedSourceFeed(drop, ICE_SHARD_MB);
    }

    /**
     * 本源结晶在此化为 {@value #SOURCE_CRYSTAL_MB} mB 本源魔力，逐件结算；
     * 池内剩余空间不足 {@value #SOURCE_CRYSTAL_MB} mB 时直接充满并消耗该结晶，已满则不消耗。
     */
    public int convertSourceCrystal(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (!drop.getItem().is(TheKerllos.SOURCE_CRYSTAL.get())) {
            return 0;
        }
        return convertFixedSourceFeed(drop, SOURCE_CRYSTAL_MB);
    }

    /**
     * 任何堆肥桶可接收物品在此化为 {@value #COMPOSTABLE_MB} mB 本源魔力，逐件结算；
     * 池内剩余空间不足 {@value #COMPOSTABLE_MB} mB 时直接充满并消耗该物品，已满则不消耗。
     */
    public int convertCompostable(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (!isCompostableFeed(drop.getItem())) {
            return 0;
        }
        return convertFixedSourceFeed(drop, COMPOSTABLE_MB);
    }

    private int convertFixedSourceFeed(final net.minecraft.world.entity.item.ItemEntity drop, final int mbPerItem) {
        if (basinType() != ManaAttribute.MANA1 || mbPerItem <= 0) {
            return 0;
        }
        final ItemStack current = drop.getItem();
        if (!acceptsInput(current)
                || hasAnyMana(current)) {
            return 0;
        }
        // 带固有本源的物品（如本源结晶）一旦存在非空显式魔力标签（含 mana1=0 归零哨兵），
        // 必须与 SourceCarrier/ManaConservation 一致视为按显式余额结算，不得回落固定产魔。
        if (SourceCarrier.inherentSource(current.getItem()) > 0) {
            final CompoundTag explicitTag = current.getTagElement(ManaStorage.TAG_KEY);
            if (explicitTag != null && !explicitTag.isEmpty()) {
                return 0;
            }
        }
        final int[] converted = {0};
        forEachItem(drop, () -> {
            final int free = tank.getCapacity() - tank.getFluidAmount();
            if (free <= 0) {
                return false;
            }
            final int toFill = Math.min(mbPerItem, free);
            final int filled = tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), toFill),
                    IFluidHandler.FluidAction.EXECUTE);
            if (filled <= 0) {
                return false;
            }
            converted[0] += filled;
            return true;
        });
        return converted[0];
    }

    /**
     * 铁锭逐件合成：每消耗 1 个铁锭 + {@value #ALLOY_COST_MB} mB 本源魔力产出 1 个冰霜钢锭，
     * 全部产物合并成一堆掉在富集池正上方。催化剂（置物台上的冰之碎片）不消耗。
     *
     * @return 实际合成的冰霜钢锭数量
     */
    public int tryAlloyIron(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (level == null || basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        // 镶嵌在置物台上的冰之碎片是催化剂：没有它不触发合成，它本身也不会被消耗。
        if (!held.is(TheKerllos.ICE_SHARD.get()) || !acceptsInput(drop.getItem())) {
            return 0;
        }
        final ItemStack single = ManaConservation.assemble(
                new ItemStack(TheKerllos.FROST_STEEL_INGOT.get()),
                ALLOY_COST_MB, 0, List.of(drop.getItem()));
        if (single.isEmpty()) {
            return 0;
        }
        // 带本源魔力的冰霜钢锭须从池沿出料，四侧受阻时暂缓扣费，防止产物回落池心被吸回销毁。
        final Vec3 outlet = findOutlet(0.45d);
        if (outlet == null) {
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
        if (produced[0] > 0) {
            spawnAt(single.copyWithCount(produced[0]), outlet);
        }
        return produced[0];
    }

    /**
     * 本源建筑方块逐件催化转化（本源结晶催化，不消耗催化剂）：
     * 石英柱 → 本源石英柱，石砖 → 本源镶晶石砖，錾制石砖 → 本源錾制石砖；单个方块消耗 {@value #SOURCE_BLOCK_INFUSE_COST_MB} mB 本源魔力。
     *
     * @return 实际转化的方块数量
     */
    public int tryInfuseSourceBlock(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (basinType() != ManaAttribute.MANA1 || !held.is(TheKerllos.SOURCE_CRYSTAL.get())) {
            return 0;
        }
        final ItemStack input = drop.getItem();
        if (!acceptsInput(input)) {
            return 0;
        }
        final net.minecraft.world.item.Item output;
        if (input.is(net.minecraft.world.item.Items.QUARTZ_PILLAR)) {
            output = TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get();
        } else if (input.is(net.minecraft.world.item.Items.STONE_BRICKS)) {
            output = TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get();
        } else if (input.is(Items.CHISELED_STONE_BRICKS)) {
            output = TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get();
        } else {
            return 0;
        }
        final ItemStack single = ManaConservation.assemble(
                new ItemStack(output), SOURCE_BLOCK_INFUSE_COST_MB, 0, List.of(input));
        if (single.isEmpty()) {
            return 0;
        }
        // 含显式附加魔力的建筑方块需走池沿出料，避免回落池心被 convertDrop 吸走；普通固有本源方块则可安全弹出。
        final Vec3 outlet = ManaConservation.hasExplicitMana(single)
                ? (level == null ? null : findOutlet(0.45d))
                : null;
        if (ManaConservation.hasExplicitMana(single) && outlet == null) {
            return 0;
        }
        final int[] produced = {0};
        forEachItem(drop, () -> {
            if (!tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())
                    || tank.getFluidAmount() < SOURCE_BLOCK_INFUSE_COST_MB) {
                return false;
            }
            if (tank.drain(SOURCE_BLOCK_INFUSE_COST_MB, IFluidHandler.FluidAction.EXECUTE).getAmount()
                    != SOURCE_BLOCK_INFUSE_COST_MB) {
                return false;
            }
            produced[0]++;
            return true;
        });
        if (produced[0] > 0 && level != null) {
            final ItemStack stack = single.copyWithCount(produced[0]);
            if (outlet != null) {
                spawnAt(stack, outlet);
            } else {
                spawnAbove(stack, 0.0d);
            }
        }
        return produced[0];
    }

    /**
     * 萤红混合粉逐件充能：每消耗 1 个萤红混合粉 + {@value #CHARGE_DUST_COST_MB} mB 本源魔力，
     * 产出 1 个充能萤红混合粉，每个产物固定携带 {@value #CHARGED_DUST_MANA} 本源魔力。
     * 催化剂（置物台上的红石火把）不消耗，没有它不触发。
     *
     * @return 实际充能的数量
     */
    public int tryChargeRedglow(final net.minecraft.world.entity.item.ItemEntity drop) {
        if (level == null || basinType() != ManaAttribute.MANA1) {
            return 0;
        }
        // 镶嵌在置物台上的红石火把是催化剂：没有它不触发充能，它本身也不会被消耗。
        if (!held.is(net.minecraft.world.item.Items.REDSTONE_TORCH) || !acceptsInput(drop.getItem())) {
            return 0;
        }
        final ItemStack single = ManaConservation.assemble(
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()),
                CHARGE_DUST_COST_MB, 0, List.of(drop.getItem()));
        if (single.isEmpty()) {
            return 0;
        }
        // 带本源魔力的充能粉须从池沿出料，四侧受阻时暂缓扣费，防止产物卡入实体方块或回落池心。
        final Vec3 outlet = findOutlet(0.45d);
        if (outlet == null) {
            return 0;
        }
        final int[] produced = {0};
        forEachItem(drop, () -> {
            if (!tank.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get())
                    || tank.getFluidAmount() < CHARGE_DUST_COST_MB) {
                return false;
            }
            if (tank.drain(CHARGE_DUST_COST_MB, IFluidHandler.FluidAction.EXECUTE).getAmount()
                    != CHARGE_DUST_COST_MB) {
                return false;
            }
            produced[0]++;
            return true;
        });
        if (produced[0] > 0) {
            // 每个产物独立掉出并各带 500 本源 + 原料额外魔力：充能粉最大堆叠为 1，分开掉保证逐件精确守恒。
            for (int i = 0; i < produced[0]; i++) {
                spawnAt(single.copy(), outlet);
            }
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
     * Converts a dropped stack into fluid, strictly per item: the item's mana NBT represents
     * the mana carried by **each** item in the stack. When the pool has less free space than one
     * whole item is worth, only that single item is partially drained (split off if stacked) while
     * any remaining items in the stack keep their full per-item mana.
     *
     * @return the amount of fluid actually inserted, 0 when nothing matched
     */
    public int convertDrop(final net.minecraft.world.entity.item.ItemEntity drop, final ManaAttribute type) {
        final ItemStack stack = drop.getItem().copy();
        // Blacklisted items (weapons, tools, accessories, ...) are never converted or destroyed.
        if (!acceptsInput(stack)) {
            return 0;
        }
        final int perItem = Math.max(0, ManaStorage.get(ManaStorage.peekItemTag(stack), type));
        if (perItem <= 0 || stack.getCount() <= 0) {
            return 0;
        }
        final boolean hasOtherMana = ManaStorage.totalExcept(ManaStorage.peekItemTag(stack), type) > 0L;
        int converted = 0;
        int drainedWholeWithOtherMana = 0;
        while (stack.getCount() > 0) {
            final int free = tank.getCapacity() - tank.getFluidAmount();
            if (free <= 0) {
                break;
            }
            if (free >= perItem) {
                if (tank.fill(new FluidStack(fluidFor(type), perItem),
                        IFluidHandler.FluidAction.EXECUTE) != perItem) {
                    break;
                }
                stack.shrink(1);
                converted += perItem;
                if (hasOtherMana) {
                    drainedWholeWithOtherMana++;
                }
                continue;
            }
            // The last item to fit does not fit whole: fill the remaining space and deduct only
            // from that one item (splitting it out if the stack still had multiple items).
            if (tank.fill(new FluidStack(fluidFor(type), free),
                    IFluidHandler.FluidAction.EXECUTE) != free) {
                break;
            }
            if (stack.getCount() == 1) {
                ManaStorage.set(ManaStorage.itemTag(stack), type, Math.max(0, perItem - free));
            } else {
                final ItemStack partial = stack.copyWithCount(1);
                ManaStorage.set(ManaStorage.itemTag(partial), type, Math.max(0, perItem - free));
                stack.shrink(1);
                if (level != null) {
                    final net.minecraft.world.entity.item.ItemEntity splitDrop =
                            new net.minecraft.world.entity.item.ItemEntity(level,
                                    drop.getX(), drop.getY(), drop.getZ(), partial,
                                    drop.getDeltaMovement().x,
                                    drop.getDeltaMovement().y,
                                    drop.getDeltaMovement().z);
                    splitDrop.setDefaultPickUpDelay();
                    level.addFreshEntity(splitDrop);
                }
            }
            converted += free;
            break;
        }
        if (converted > 0) {
            if (drainedWholeWithOtherMana > 0) {
                final ItemStack remainder = drop.getItem().copyWithCount(drainedWholeWithOtherMana);
                ManaStorage.set(ManaStorage.itemTag(remainder), type, 0);
                if (stack.isEmpty()) {
                    drop.setItem(remainder);
                } else {
                    drop.setItem(stack);
                    if (level != null) {
                        final net.minecraft.world.entity.item.ItemEntity otherDrop =
                                new net.minecraft.world.entity.item.ItemEntity(level,
                                        drop.getX(), drop.getY(), drop.getZ(), remainder,
                                        drop.getDeltaMovement().x,
                                        drop.getDeltaMovement().y,
                                        drop.getDeltaMovement().z);
                        otherDrop.setDefaultPickUpDelay();
                        level.addFreshEntity(otherDrop);
                    }
                }
            } else if (stack.isEmpty()) {
                drop.discard();
            } else {
                drop.setItem(stack);
            }
        }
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

    private void updateCrystalAppearance() {
        if (level == null || level.isClientSide || isRemoved()) {
            return;
        }
        final BlockState state = getBlockState();
        final FluidStack fluid = tank.getFluid();
        final boolean charged = !fluid.isEmpty() && fluid.getFluid().isSame(ManaFluids.SOURCE.source.get());
        if (state.getValue(SourceEnrichmentBasinBlock.SOURCE_CHARGED) != charged) {
            level.setBlock(worldPosition, state.setValue(SourceEnrichmentBasinBlock.SOURCE_CHARGED, charged),
                    Block.UPDATE_CLIENTS);
        }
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
                ? tag.getCompound(TAG_TANK).copy() : new CompoundTag();
        // Sanitize hand-written NBT: a corrupt fluid name or over-capacity amount must neither
        // crash chunk loading nor overflow the pool surface.
        if (tankTag.contains("FluidName", Tag.TAG_STRING)) {
            try {
                new net.minecraft.resources.ResourceLocation(tankTag.getString("FluidName"));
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
        if (!tank.getFluid().isEmpty() && !tank.isFluidValid(0, tank.getFluid())) {
            tank.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        }
        // Baseline for the absorption particles: after a chunk reload the first "increase" is
        // not a real increase, so seed the last-known amount with the loaded value.
        serverLastFluidAmount = tank.getFluidAmount();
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
