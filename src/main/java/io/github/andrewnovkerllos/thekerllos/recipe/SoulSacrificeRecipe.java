// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** 基座材料转化与 JEI 展示共用的灵魂献祭配方。 */
public enum SoulSacrificeRecipe {
    VOID_SAND;

    public static final int PEDESTAL_RADIUS = 5;

    public ItemStack input() {
        return new ItemStack(Items.SAND);
    }

    public ItemStack output() {
        return new ItemStack(TheKerllos.VOID_SAND_ITEM.get());
    }

    public boolean matchesInput(final ItemStack stack) {
        return stack.is(Items.SAND) && stack.getCount() == 1;
    }

    public boolean matchesSoul(final LivingEntity entity) {
        return entity instanceof Player player && !player.isSpectator()
                || entity instanceof Villager
                || entity.getMobType() == MobType.UNDEAD;
    }

    public ItemStack assemble(final ItemStack stack) {
        return matchesInput(stack)
                ? ManaConservation.assemble(output(), 0, 0, List.of(stack))
                : ItemStack.EMPTY;
    }

    public Component soulExpectation() {
        return Component.translatable("jei.thekerllos.soul_sacrifice.expectation",
                Component.translatable("jei.thekerllos.soul_sacrifice.souls.void_sand"));
    }
}
