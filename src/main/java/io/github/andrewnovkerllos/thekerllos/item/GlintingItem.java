// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Always renders with the enchantment glint while carrying no enchantment data at all.
 * The effect is purely cosmetic, the same idea as the bottle o' enchanting.
 */
public class GlintingItem extends Item {
    public GlintingItem(final Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return true;
    }
}
