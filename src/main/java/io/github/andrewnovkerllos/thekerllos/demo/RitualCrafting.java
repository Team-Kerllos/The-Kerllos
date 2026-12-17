// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;

/** 只在服务端响应一次潜行右键。先在副本上结算，所有槽位与储罐均可支付后再写回。 */
public final class RitualCrafting {
    public static final int STAFF_COST = 5;

    private RitualCrafting() {}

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
            fail(player, "仪式正在进行或产物尚未取走");
            return;
        }
        if (!staff.is(TheKerllos.GRAVITY_STAFF.get()) || mana == null
                || GravityStaffItem.modelForm(staff) != (source ? 0.5F : 1F)
                || ManaStorage.get(mana, attribute) < STAFF_COST) {
            fail(player, source ? "需要至少 5 mB 本源魔力的引力法杖" : "需要至少 5 mB 虚无魔力的引力法杖");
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
            fail(player, "仪式基座未就绪");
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
            var drains = new ArrayList<Runnable>();
            if (source ? !payCorners(recipe, corners) : !planTanks(level, pos, recipe.cost(), drains)) {
                fail(player, recipe.crystalsOnly() ? "请在四角基座各放一颗本源结晶" : "仪式阵魔力不足");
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
                    fail(player, "请为仪式副产物腾出位置");
                    return;
                }
                int base = switch (entry.getKey().area()) {
                    case CORE -> 0;
                    case OUTER -> size;
                    case CORNER -> size + outer.length;
                };
                pending.put(base + index, new ItemStack(entry.getValue()));
            }
            var ritual = table.beginRitual(new ItemStack(recipe.result()), inputs, pending);
            ManaStorage.set(mana, attribute, ManaStorage.get(mana, attribute) - STAFF_COST);
            drains.forEach(Runnable::run);
            for (int i = 0; i < size; i++) table.getItems().setStackInSlot(i, grid.get(i));
            for (int i = 0; i < pedestals.size(); i++) {
                pedestals.get(i).reserve(pos, ritual, slots.get(size + i));
            }
            RitualEffects.start(level, pos);
            return;
        }
        fail(player, "材料与仪式配方不符");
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
            if (!stack.isEmpty()) Block.popResource(level, pos.above(), stack);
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

    private static boolean payCorners(RitualRecipe recipe, List<ItemStack> corners) {
        int remaining = recipe.cost();
        for (int i = 0; i < corners.size(); i++) {
            var stack = corners.get(i);
            if (stack.is(TheKerllos.SOURCE_CRYSTAL.get())) {
                if (remaining >= SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB) {
                    remaining -= SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB;
                    corners.set(i, ItemStack.EMPTY);
                }
            } else if (recipe.crystalsOnly()) {
                return false;
            } else {
                var tag = stack.getTagElement(ManaStorage.TAG_KEY);
                if (tag == null) continue;
                int amount = ManaStorage.get(tag, ManaAttribute.MANA1);
                if (amount <= 0) continue;
                int used = Math.min(amount, remaining);
                ManaStorage.set(tag, ManaAttribute.MANA1, amount - used);
                remaining -= used;
            }
        }
        return remaining == 0;
    }

    private static boolean planTanks(ServerLevel level, BlockPos pos, int remaining, List<Runnable> drains) {
        for (var offset : VoidRitualArrayMultiblock.TANK_OFFSETS) {
            var target = pos.offset(offset);
            if (level.isLoaded(target) && level.getBlockEntity(target) instanceof VoidManaTankBlockEntity tank) {
                int amount = tank.drain(remaining, IFluidHandler.FluidAction.SIMULATE).getAmount();
                if (amount > 0) drains.add(() -> tank.drain(amount, IFluidHandler.FluidAction.EXECUTE));
                remaining -= amount;
                if (remaining == 0) return true;
            }
        }
        return remaining == 0;
    }

    private static void fail(Player player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}
