// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class AssemblyMenu extends AbstractContainerMenu {
    private final AssemblyEntity table;
    private final SimpleContainer mirrors = new SimpleContainer(12);

    public AssemblyMenu(int id, Inventory inventory) { this(id, inventory, null); }

    public AssemblyMenu(int id, Inventory inventory, AssemblyEntity table) {
        super(TheKerllos.ASSEMBLY_MENU.get(), id);
        this.table = table;
        var grid = table == null ? new SimpleContainer(9) : table.items;
        for (int i = 0; i < 9; i++) addSlot(new Slot(grid, i, 60 + i%3*20, 41 + i/3*20));
        for (int i = 0; i < 12; i++) {
            int x = i%3 == 1 ? 34 : 14, y = i%3 == 2 ? 33 : 13;
            addSlot(new Slot(mirrors, i, i < 6 ? x : 160-x, i/3%2 == 0 ? y : 122-y) {
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int i = 0; i < 36; i++) {
            addSlot(new Slot(inventory, (i+9)%36, 8+i%9*18, i<27 ? 141+i/9*18 : 199));
        }
        refresh();
    }

    private void refresh() {
        if (table == null || table.isRemoved()) return;
        for (int i = 0; i < 12; i++) {
            var stand = table.stand(i);
            var stack = stand == null ? ItemStack.EMPTY : stand.items.getItem(0);
            if (!ItemStack.matches(stack, mirrors.getItem(i))) mirrors.setItem(i, stack.copy());
        }
    }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        return table == null || (!table.isRemoved() && table.formed() && !table.running() && table.result().isEmpty()
                && table.getLevel() == player.level() && table.getBlockPos().closerToCenterThan(player.position(), 8));
    }

    @Override public void clicked(int id, int button, ClickType type, Player player) {
        if (stillValid(player) && (id < 9 || id >= 21)) super.clicked(id, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size() || index >= 9 && index < 21) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        var stack = slot.getItem();
        var old = stack.copy();
        if (index < 9 ? !moveItemStackTo(stack, 21, 57, true) : !moveItemStackTo(stack, 0, 9, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return old;
    }
}
