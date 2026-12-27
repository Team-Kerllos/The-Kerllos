// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

public final class DissociatorMenu extends AbstractContainerMenu {
    private final ContainerData data;
    private final DissociatorBlockEntity machine;

    public DissociatorMenu(int id, Inventory player) {
        this(id, player, null, new SimpleContainerData(3));
    }

    public DissociatorMenu(int id, Inventory player, DissociatorBlockEntity machine, ContainerData data) {
        super(TheKerllos.DISSOCIATOR_MENU.get(), id);
        this.machine = machine;
        this.data = data;
        ItemStackHandler items = machine == null ? new ItemStackHandler(4) : machine.inventory();
        int[][] positions = {{21,25}, {113,17}, {141,17}, {127,66}};
        for (int i = 0; i < 4; i++) {
            int index = i;
            addSlot(new SlotItemHandler(items, i, positions[i][0], positions[i][1]) {
                @Override public void setChanged() {
                    if (machine != null) machine.setChanged();
                }

                @Override public boolean mayPlace(ItemStack stack) {
                    return DissociatorBlockEntity.accepts(index, stack);
                }
            });
        }
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(player, (row == 3 ? 0 : (row + 1) * 9) + col, 8 + col * 18,
                        row == 3 ? 158 : 100 + row * 18));
            }
        }
        addDataSlots(data);
    }

    public int stored() { return data.get(0); }
    public int grinding() { return data.get(1); }
    public int fusing() { return data.get(2); }

    @Override public boolean stillValid(Player player) {
        return machine == null || (!machine.isRemoved() && machine.getLevel() == player.level()
                && player.level().getBlockEntity(machine.getBlockPos()) == machine
                && player.distanceToSqr(machine.getBlockPos().getCenter()) <= 64);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack old = stack.copy();
        if (index < 4) {
            if (!moveItemStackTo(stack, 4, 40, true)) return ItemStack.EMPTY;
        } else {
            int target = 0;
            while (target < 3 && !DissociatorBlockEntity.accepts(target, stack)) target++;
            if (target < 3) {
                if (!moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
            } else if (!(index < 31 ? moveItemStackTo(stack, 31, 40, false)
                    : moveItemStackTo(stack, 4, 31, false))) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return old;
    }
}
