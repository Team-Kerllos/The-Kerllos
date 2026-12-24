// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 只在服务端响应一次潜行右键。先在副本上结算，所有槽位与储罐均可支付后再写回。 */
public final class RitualCrafting {
    private static final int STAFF_COST = 5;

    private RitualCrafting() {}

    /** 仅放有物品的仪式基座在仪式进行期间向主方块发射粒子；空基座不发射。 */
    public static boolean shouldEmitBeam(final Level level, final BlockPos pedestalPos) {
        return level != null && pedestalPos != null && level.isLoaded(pedestalPos)
                && level.getBlockEntity(pedestalPos) instanceof VoidRitualPedestalBlockEntity pedestal
                && !pedestal.getHeld().isEmpty();
    }

    public static void start(ServerLevel level, DemoCraftingBlockEntity table, Player player) {
        start(level, table, player, RitualRecipe.ALL);
    }

    static void start(ServerLevel level, DemoCraftingBlockEntity table, Player player, List<RitualRecipe> recipes) {
        boolean source = table.isSource();
        BlockPos pos = table.getBlockPos();
        ItemStack staff = player.getMainHandItem();
        ManaAttribute attribute = source ? ManaAttribute.MANA1 : ManaAttribute.MANA2;
        var mana = staff.getTagElement(ManaStorage.TAG_KEY);
        if (table.isBusy() || !table.getResult().isEmpty()) {
            fail(player, "busy");
            return;
        }
        if (!staff.is(TheKerllos.GRAVITY_STAFF.get()) || mana == null
                || GravityStaffItem.modelForm(staff) != (source ? 0.5F : 1F)
                || ManaStorage.get(mana, attribute) < STAFF_COST) {
            fail(player, source ? "need_source_staff" : "need_void_staff");
            return;
        }
        if (source) {
            var check = SourceRitualArrayMultiblock.check(level, pos);
            if (!check.formed()) {
                player.displayClientMessage(check.failureMessage(), true);
                return;
            }
        } else {
            var check = VoidRitualArrayMultiblock.check(level, pos);
            if (!check.formed()) {
                player.displayClientMessage(check.failureMessage(), true);
                return;
            }
        }

        var outer = source ? SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS
                : VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        var pedestals = new ArrayList<VoidRitualPedestalBlockEntity>();
        if (!collect(level, pos, outer, pedestals)
                || (source && !collect(level, pos, SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS, pedestals))) {
            fail(player, "pedestals_not_ready");
            return;
        }
        var slots = new ArrayList<ItemStack>();
        int size = DemoCraftingBlockEntity.SLOT_COUNT;
        for (int i = 0; i < size; i++) slots.add(table.getItems().getStackInSlot(i).copy());
        for (var pedestal : pedestals) slots.add(pedestal.getHeld().copy());
        var grid = slots.subList(0, size);
        var ring = slots.subList(size, size + outer.length);
        var corners = slots.subList(size + outer.length, slots.size());
        for (var recipe : recipes) {
            if (recipe.source() != source || !recipe.matches(grid, ring)) continue;
            var plannedTanks = new LinkedHashMap<BlockPos, Integer>();
            if (source ? !payCorners(recipe, corners) : !planTanks(level, pos, recipe.cost(), plannedTanks)) {
                fail(player, source ? "insufficient_source" : "insufficient_void");
                return;
            }
            // 同槽原位返还的物品（如生机锭仪式中的绿宝石）不参与魔力吸收，结束后原样放回（保留 NBT）。
            final Map<Integer, ItemStack> retained = new HashMap<>();
            for (var entry : recipe.remainders().entrySet()) {
                final var area = entry.getKey().area();
                if (area == RitualRecipe.Area.CORNER) continue;
                final int index = entry.getKey().index();
                final int physical = (area == RitualRecipe.Area.CORE ? 0 : size) + index;
                if (physical >= 0 && physical < size + outer.length) {
                    final ItemStack existing = slots.get(physical);
                    if (!existing.isEmpty() && existing.is(entry.getValue())) {
                        final ItemStack single = existing.copy();
                        single.setCount(1);
                        retained.put(physical, single);
                    }
                }
            }
            final var consumed = new ArrayList<ItemStack>(size + outer.length);
            for (int i = 0; i < size + outer.length; i++) {
                if (!retained.containsKey(i)) {
                    consumed.add(slots.get(i));
                }
            }
            var product = recipe.assemble(consumed);
            if (product.isEmpty()) {
                fail(player, "output_mana_overflow");
                return;
            }
            var inputs = new ArrayList<ItemStack>();
            for (int i = 0; i < size + outer.length; i++) {
                ItemStack stack = slots.get(i);
                if (i >= size) slots.set(i, ItemStack.EMPTY);
                else if (!stack.isEmpty()) inputs.add(stack.split(1));
            }
            // 可指定任意核心格、外圈或四角基座。余料挡住副产物时整个操作失败。
            Map<Integer, ItemStack> pending = new HashMap<>();
            for (var entry : recipe.remainders().entrySet()) {
                var target = switch (entry.getKey().area()) {
                    case CORE -> grid;
                    case OUTER -> ring;
                    case CORNER -> corners;
                };
                int index = entry.getKey().index();
                if (!target.get(index).isEmpty()) {
                    fail(player, "no_remainder_space");
                    return;
                }
                int base = switch (entry.getKey().area()) {
                    case CORE -> 0;
                    case OUTER -> size;
                    case CORNER -> size + outer.length;
                };
                final int physical = base + index;
                pending.put(physical, retained.getOrDefault(physical, new ItemStack(entry.getValue())));
            }
            var actualDrains = executeTankDrains(level, plannedTanks);
            var ritual = table.beginRitual(product, inputs, pending, actualDrains);
            int remainingStaffMana = ManaStorage.get(mana, attribute) - STAFF_COST;
            if (remainingStaffMana > 0) {
                ManaStorage.set(mana, attribute, remainingStaffMana);
            } else {
                mana.remove(attribute.id());
                if (ManaStorage.total(mana) == 0L) {
                    ManaConservation.clearManaTag(staff);
                }
            }
            for (int i = 0; i < size; i++) table.getItems().setStackInSlot(i, grid.get(i));
            for (int i = 0; i < pedestals.size(); i++) {
                pedestals.get(i).reserve(pos, ritual, slots.get(size + i));
            }
            RitualEffects.start(level, pos);
            return;
        }
        fail(player, "invalid_recipe");
    }

    enum Settlement { WAIT, CANCEL, COMPLETE }

    // 先核对所有锁，避免区块边界或拆换基座造成部分扣费。
    static Settlement settle(DemoCraftingBlockEntity table, java.util.UUID id, boolean cancel) {
        if (id == null) return Settlement.COMPLETE; // 旧版已在启动时结算
        var level = table.getLevel();
        var pos = table.getBlockPos();
        var outer = table.isSource() ? SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS
                : VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        var corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
        var locked = new ArrayList<VoidRitualPedestalBlockEntity>();
        for (int i = 0; i < outer.length + (table.isSource() ? corners.length : 0); i++) {
            var target = pos.offset(i < outer.length ? outer[i] : corners[i - outer.length]);
            if (!level.isLoaded(target)) {
                if (!cancel) return Settlement.WAIT;
                continue;
            }
            if (level.getBlockEntity(target) instanceof VoidRitualPedestalBlockEntity pedestal
                    && pedestal.reservedBy(pos, id)) {
                locked.add(pedestal);
            } else {
                cancel = true;
            }
        }
        for (var pedestal : locked) pedestal.release(!cancel);
        return cancel ? Settlement.CANCEL : Settlement.COMPLETE;
    }

    // 结束时才产出副产物。期间槽位被占用或基座被拆除时，退到台面掉落。
    static void finishRemainders(DemoCraftingBlockEntity table, Map<Integer, ItemStack> pending) {
        var level = table.getLevel();
        var pos = table.getBlockPos();
        var outer = table.isSource() ? SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS
                : VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        var corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
        for (var entry : pending.entrySet()) {
            int slot = entry.getKey();
            ItemStack stack = entry.getValue();
            if (slot >= 0 && slot < DemoCraftingBlockEntity.SLOT_COUNT) {
                stack = table.getItems().insertItem(slot, stack, false);
            } else {
                int i = slot - DemoCraftingBlockEntity.SLOT_COUNT;
                if (i >= 0 && i < outer.length + (table.isSource() ? corners.length : 0)) {
                    var target = pos.offset(i < outer.length ? outer[i] : corners[i - outer.length]);
                    if (level.isLoaded(target) && level.getBlockEntity(target) instanceof VoidRitualPedestalBlockEntity pedestal
                            && pedestal.getHeld().isEmpty()) {
                        pedestal.setHeld(stack);
                        continue;
                    }
                }
            }
            if (!stack.isEmpty()) DemoCraftingBlockEntity.spawnUnconditionalDrop(level, pos.above(), stack);
        }
        pending.clear();
    }

    private static boolean collect(ServerLevel level, BlockPos pos, BlockPos[] offsets,
                                   List<VoidRitualPedestalBlockEntity> out) {
        for (BlockPos offset : offsets) {
            if (!(level.getBlockEntity(pos.offset(offset)) instanceof VoidRitualPedestalBlockEntity pedestal)
                    || pedestal.isLocked() || pedestal.getHeld().getCount() > 1) return false;
            out.add(pedestal);
        }
        return true;
    }

    /** 只修改预检副本。按四角偏移顺序抽取，达到定额后不再触碰后续物品。 */
    private static boolean payCorners(RitualRecipe recipe, List<ItemStack> corners) {
        int remaining = recipe.cost();
        for (var stack : corners) {
            if (remaining == 0) break;
            remaining -= SourceCarrier.drainOne(stack, remaining);
        }
        return remaining == 0;
    }

    private static boolean planTanks(ServerLevel level, BlockPos pos, int remaining,
                                     Map<BlockPos, Integer> planned) {
        for (var offset : VoidRitualArrayMultiblock.TANK_OFFSETS) {
            var target = pos.offset(offset).immutable();
            if (level.isLoaded(target) && level.getBlockEntity(target) instanceof VoidManaTankBlockEntity tank) {
                int amount = tank.drain(remaining, IFluidHandler.FluidAction.SIMULATE).getAmount();
                if (amount > 0) planned.put(target, amount);
                remaining -= amount;
                if (remaining == 0) return true;
            }
        }
        return remaining == 0;
    }

    private static Map<BlockPos, Integer> executeTankDrains(ServerLevel level, Map<BlockPos, Integer> planned) {
        Map<BlockPos, Integer> actual = new LinkedHashMap<>();
        planned.forEach((tankPos, plannedAmount) -> {
            if (plannedAmount > 0 && level.isLoaded(tankPos)
                    && level.getBlockEntity(tankPos) instanceof VoidManaTankBlockEntity tank) {
                int drained = tank.drain(plannedAmount, IFluidHandler.FluidAction.EXECUTE).getAmount();
                if (drained > 0) {
                    actual.put(tankPos, drained);
                }
            }
        });
        return actual;
    }

    /** 虚无仪式中途取消或主台被破坏时，尽量把已扣除的虚无魔力退回原柱顶储罐（原储罐不存在或已满则安全跳过）。 */
    static void refundTanks(Level level, Map<BlockPos, Integer> drainedTanks) {
        if (level == null || level.isClientSide || drainedTanks.isEmpty()) {
            return;
        }
        drainedTanks.forEach((tankPos, amount) -> {
            if (amount > 0 && level.isLoaded(tankPos)
                    && level.getBlockEntity(tankPos) instanceof VoidManaTankBlockEntity tank) {
                tank.fill(new FluidStack(ManaFluids.VOID.source.get(), amount),
                        IFluidHandler.FluidAction.EXECUTE);
            }
        });
    }

    private static void fail(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.thekerllos.ritual." + key), true);
    }
}
