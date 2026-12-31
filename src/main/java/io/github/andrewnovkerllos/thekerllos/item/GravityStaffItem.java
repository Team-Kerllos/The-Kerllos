// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock;
import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import net.minecraft.world.entity.Entity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.RitualCrafting;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import io.github.andrewnovkerllos.thekerllos.multiblock.MultiblockAutoBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

public final class GravityStaffItem extends Item {
    public static final int CHARGE_TICKS = 40;
    private static final int CHARGE_AMOUNT = 25;
    private static final String CONSTRUCTION_BASE = "thekerllos:construction_base";
    private final Map<Player, StandingCharge> standing = new WeakHashMap<>();

    private static final String TAG_BOUND_TANK = "thekerllos:bound_tank";
    private static final String TAG_TANK_POS = "Pos";
    private static final String TAG_TANK_DIM = "Dim";

    // 仅服务端记录本次长按的实际物品与储罐，临时目标不写入物品存档。
    private final Map<Player, Charge> charges = new WeakHashMap<>();

    public GravityStaffItem() {
        super(new Properties().stacksTo(1));
    }

    public static ItemStack constructionSample() {
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        staff.getOrCreateTag().putInt(CONSTRUCTION_BASE, 0);
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA3, CHARGE_AMOUNT);
        return staff;
    }

    public static float modelForm(final ItemStack stack) {
        final CompoundTag mana = stack.getTagElement(ManaStorage.TAG_KEY);
        if (mana == null) {
            return 0.0F;
        }
        if (ManaStorage.get(mana, ManaAttribute.MANA2) > 0) {
            return 1.0F;
        }
        if (ManaStorage.get(mana, ManaAttribute.MANA1) > 0) return 0.5F;
        // 旧法杖可能自带材料衍构魔力，仅站罐新增的部分决定形态。
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(CONSTRUCTION_BASE)
                && ManaStorage.get(mana, ManaAttribute.MANA3) > tag.getInt(CONSTRUCTION_BASE) ? 0.75F : 0F;
    }

    public static boolean payConstruction(ItemStack staff, int cost) {
        if (!(staff.getItem() instanceof GravityStaffItem) || modelForm(staff)!=0.75F || cost<=0) return false;
        var tag = staff.getTag();
        int base = Math.max(0,tag.getInt(CONSTRUCTION_BASE));
        var mana = ManaStorage.itemTag(staff);
        int current = ManaStorage.get(mana,ManaAttribute.MANA3);
        if (current-base < cost) return false;
        ManaStorage.set(mana,ManaAttribute.MANA3,current-cost);
        if (current-cost==base) tag.remove(CONSTRUCTION_BASE);
        if (ManaStorage.total(mana)==0) io.github.andrewnovkerllos.thekerllos.mana.ManaConservation.clearManaTag(staff);
        return true;
    }

    private static final class StandingCharge {
        ItemStack staff;
        ConstructionTankBlock.Tank tank;
        int lastTick;
        int ticks;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        ItemStack main = player.getMainHandItem();
        if (stack != main && (stack != player.getOffhandItem() || main.is(this))) return;
        if (!player.isAlive() || player.isSpectator() || !player.onGround() || player.isPassenger()
                || player.getAbilities().flying || player.isUsingItem() || modelForm(stack) != 0F) {
            standing.remove(player);
            return;
        }
        BlockPos pos = BlockPos.containing(player.getX(), player.getY() - 0.01, player.getZ());
        if (!(level.getBlockEntity(pos) instanceof ConstructionTankBlock.Tank tank)
                || player.getY() - pos.getY() < 0.9374 || tank.amount() < CHARGE_AMOUNT) {
            standing.remove(player);
            return;
        }
        StandingCharge progress = standing.computeIfAbsent(player, ignored -> new StandingCharge());
        if (progress.staff != stack || progress.tank != tank || progress.lastTick + 1 != player.tickCount) {
            progress.staff = stack;
            progress.tank = tank;
            progress.ticks = 0;
        }
        progress.lastTick = player.tickCount;
        if (++progress.ticks < CHARGE_TICKS) return;
        standing.remove(player);
        int base = Math.max(0, ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA3));
        if (base > Integer.MAX_VALUE - CHARGE_AMOUNT || !canAccept(stack, ManaAttribute.MANA3, base + CHARGE_AMOUNT)
                || !tank.drain(CHARGE_AMOUNT)) return;
        stack.getOrCreateTag().putInt(CONSTRUCTION_BASE, base);
        ManaStorage.set(ManaStorage.itemTag(stack), ManaAttribute.MANA3, base + CHARGE_AMOUNT);
        level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.65F, 1F);
    }

    private record Charge(ItemStack staff, @Nullable VoidManaTankBlockEntity tank) {
        boolean valid(final Player player) {
            if (!player.isAlive() || player.getMainHandItem() != staff) {
                return false;
            }
            // 形态未归零时禁止充能或切换形态，避免覆盖原有魔力余额。
            if (modelForm(staff) != 0.0F) {
                return false;
            }
            if (tank == null) {
                if (!player.getOffhandItem().is(TheKerllos.SOURCE_CRYSTAL.get())) {
                    return false;
                }
                final int incoming = Math.min(CHARGE_AMOUNT, SourceCarrier.available(player.getOffhandItem()));
                return incoming > 0 && canAccept(staff, ManaAttribute.MANA1, incoming);
            }
            if (tank.isRemoved() || tank.getLevel() != player.level()
                    || tank.getFluid().getAmount() < CHARGE_AMOUNT
                    || !canAccept(staff, ManaAttribute.MANA2, CHARGE_AMOUNT)) {
                return false;
            }
            final HitResult hit = player.pick(player.getBlockReach(), 1.0F, false);
            return hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit
                    && blockHit.getBlockPos().equals(tank.getBlockPos())
                    && player.level().getBlockEntity(tank.getBlockPos()) == tank;
        }
    }

    private static boolean canAccept(final ItemStack staff, final ManaAttribute attribute, final int value) {
        if (value <= 0) {
            return false;
        }
        final CompoundTag current = ManaStorage.peekItemTag(staff);
        return !ManaStorage.itemCapped()
                || ManaStorage.totalExcept(current, attribute) + value <= ManaStorage.itemMax();
    }

    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null || player.isSpectator() || player.isShiftKeyDown()
                || context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        final Level level = context.getLevel();
        final BlockPos clickedPos = context.getClickedPos();
        final var state = level.getBlockState(clickedPos);
        if (!MultiblockAutoBuilder.isController(state)) {
            return InteractionResult.PASS;
        }
        // 已成型的衍构装配台手持衍构杖右键，或台面已有成品时，优先走取件/启动装配逻辑。
        if (state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())
                && level.getBlockEntity(clickedPos) instanceof io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity assembly
                && (!assembly.result().isEmpty()
                        || (modelForm(stack) == 0.75F && ConstructAssemblyArray.formed(level, clickedPos)))) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            if (MultiblockAutoBuilder.canPlaceAny(level, clickedPos, player)) {
                return InteractionResult.sidedSuccess(true);
            }
            return state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())
                    ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        final int placed = MultiblockAutoBuilder.buildFromInventory(level, clickedPos, player);
        if (placed > 0) {
            level.playSound(null, clickedPos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
            return InteractionResult.sidedSuccess(false);
        }
        return state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())
                ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Player player = context.getPlayer();
        final Level level = context.getLevel();
        final BlockPos clickedPos = context.getClickedPos();
        if (context.getHand() == InteractionHand.MAIN_HAND && player != null && player.isShiftKeyDown()) {
            if (level.getBlockEntity(clickedPos) instanceof io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity assembly
                    && assembly.table) {
                if (!level.isClientSide) {
                    if (!assembly.result().isEmpty()) assembly.collect(player);
                    else assembly.activate(player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (level.getBlockEntity(clickedPos) instanceof DemoCraftingBlockEntity table) {
                if (level instanceof ServerLevel server) {
                    RitualCrafting.start(server, table, player);
                }
                return InteractionResult.CONSUME;
            }
            if (EtchingTableBlock.isBindableManaTank(level, clickedPos)) {
                if (!level.isClientSide) {
                    storeSelectedTank(context.getItemInHand(), level, clickedPos);
                    player.displayClientMessage(Component.translatable(
                            "message.thekerllos.etching.tank_selected",
                            clickedPos.getX(), clickedPos.getY(), clickedPos.getZ()), true);
                    level.playSound(null, clickedPos, SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.PLAYERS, 0.6F, 1.2F);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (level.getBlockEntity(clickedPos) instanceof EtchingTableBlock.TableEntity etchingTable) {
                final CompoundTag link = context.getItemInHand().getTagElement(TAG_BOUND_TANK);
                final boolean hasSelected = link != null && link.contains(TAG_TANK_POS);
                if (!hasSelected && !etchingTable.hasBoundTank()) {
                    return InteractionResult.PASS;
                }
                if (!level.isClientSide) {
                    handleEtchingTableLink(context.getItemInHand(), level, etchingTable, player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (context.getHand() != InteractionHand.MAIN_HAND || player == null
                || !(level.getBlockEntity(clickedPos) instanceof VoidManaTankBlockEntity tank)) {
            return InteractionResult.PASS;
        }
        return begin(player, tank);
    }

    private static void storeSelectedTank(final ItemStack staff, final Level level, final BlockPos tankPos) {
        final CompoundTag link = staff.getOrCreateTagElement(TAG_BOUND_TANK);
        link.putLong(TAG_TANK_POS, tankPos.asLong());
        link.putString(TAG_TANK_DIM, level.dimension().location().toString());
    }

    private static void clearSelectedTank(final ItemStack staff) {
        final CompoundTag root = staff.getTag();
        if (root == null || !root.contains(TAG_BOUND_TANK)) {
            return;
        }
        root.remove(TAG_BOUND_TANK);
        if (root.isEmpty()) {
            staff.setTag(null);
        }
    }

    private static void handleEtchingTableLink(final ItemStack staff, final Level level,
                                               final EtchingTableBlock.TableEntity etchingTable,
                                               final Player player) {
        final CompoundTag link = staff.getTagElement(TAG_BOUND_TANK);
        if (link == null || !link.contains(TAG_TANK_POS)) {
            if (etchingTable.hasBoundTank()) {
                etchingTable.unbindTank();
                player.displayClientMessage(Component.translatable("message.thekerllos.etching.tank_unbound"), true);
                level.playSound(null, etchingTable.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(),
                        SoundSource.PLAYERS, 0.6F, 0.8F);
            }
            return;
        }
        final String dim = link.getString(TAG_TANK_DIM);
        final BlockPos tankPos = BlockPos.of(link.getLong(TAG_TANK_POS));
        final double maxDistSq = (double) EtchingTableBlock.MAX_TANK_LINK_RANGE * EtchingTableBlock.MAX_TANK_LINK_RANGE;
        if (!level.dimension().location().toString().equals(dim)
                || etchingTable.getBlockPos().distSqr(tankPos) > maxDistSq) {
            player.displayClientMessage(Component.translatable("message.thekerllos.etching.tank_too_far"), true);
            level.playSound(null, etchingTable.getBlockPos(), SoundEvents.NOTE_BLOCK_BASS.value(),
                    SoundSource.PLAYERS, 0.5F, 0.7F);
            return;
        }
        if (!EtchingTableBlock.isBindableManaTank(level, tankPos)) {
            clearSelectedTank(staff);
            player.displayClientMessage(Component.translatable("message.thekerllos.etching.tank_invalid"), true);
            level.playSound(null, etchingTable.getBlockPos(), SoundEvents.NOTE_BLOCK_BASS.value(),
                    SoundSource.PLAYERS, 0.5F, 0.7F);
            return;
        }
        etchingTable.bindTank(tankPos);
        clearSelectedTank(staff);
        player.displayClientMessage(Component.translatable("message.thekerllos.etching.tank_bound"), true);
        level.playSound(null, etchingTable.getBlockPos(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 0.65F, 1.15F);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.getOffhandItem().is(TheKerllos.SOURCE_CRYSTAL.get())) {
            return InteractionResultHolder.pass(stack);
        }
        return new InteractionResultHolder<>(begin(player, null), stack);
    }

    private InteractionResult begin(final Player player, @Nullable final VoidManaTankBlockEntity tank) {
        final Charge charge = new Charge(player.getMainHandItem(), tank);
        if (player.isUsingItem() || !charge.valid(player)) {
            return InteractionResult.FAIL;
        }
        player.startUsingItem(InteractionHand.MAIN_HAND);
        if (!player.isUsingItem()) {
            return InteractionResult.FAIL;
        }
        if (!player.level().isClientSide) {
            charges.put(player, charge);
            player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.55F, 1.0F);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(final ItemStack stack) {
        return CHARGE_TICKS;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (!level.isClientSide && user instanceof Player player) {
            final Charge charge = charges.get(player);
            if (charge == null || !charge.valid(player)) {
                player.stopUsingItem();
            }
        }
    }

    @Override
    public void onStopUsing(final ItemStack stack, final LivingEntity user, final int remaining) {
        if (!user.level().isClientSide && user instanceof Player player) {
            charges.remove(player);
        }
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity user) {
        if (level.isClientSide || !(user instanceof Player player)) {
            return stack;
        }
        final Charge charge = charges.remove(player);
        if (charge == null || charge.staff() != stack || !charge.valid(player)) {
            return stack;
        }
        final boolean source = charge.tank() == null;
        int charged = CHARGE_AMOUNT;
        if (source) {
            var crystals = player.getOffhandItem();
            var one = crystals.split(1);
            charged = SourceCarrier.drainOne(one, CHARGE_AMOUNT);
            if (!one.isEmpty()) {
                if (crystals.isEmpty()) player.setItemInHand(InteractionHand.OFF_HAND, one);
                else if (!player.getInventory().add(one)) player.drop(one, false);
            }
        } else {
            charged = charge.tank().drain(CHARGE_AMOUNT, IFluidHandler.FluidAction.EXECUTE).getAmount();
            if (charged <= 0) {
                return stack;
            }
        }
        final CompoundTag mana = ManaStorage.itemTag(stack);
        ManaStorage.set(mana, source ? ManaAttribute.MANA1 : ManaAttribute.MANA2, charged);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 0.65F, source ? 1.2F : 0.8F);
        return stack;
    }
}
