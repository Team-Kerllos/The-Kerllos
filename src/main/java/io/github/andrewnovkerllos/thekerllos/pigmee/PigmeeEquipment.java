// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 猪咪佩戴状态判定（仅原版头盔槽）。
 */
public final class PigmeeEquipment {
    private PigmeeEquipment() {
    }

    public static boolean isPigmee(final ItemStack stack) {
        return stack.is(PigmeeRegistry.PIGMEE_FUMO_ITEM.get())
                || stack.is(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get())
                || stack.is(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get());
    }

    public static boolean isWearingFlyingPigmee(final Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get());
    }
}
