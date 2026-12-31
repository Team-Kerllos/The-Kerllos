// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 虚无魂晶：收割者被动「灵魂摄取」与虚无献祭台的产物，既可作合成材料也可直接食用，
 * 食用后 10 秒内虚无魔力恢复速率翻三倍。
 */
public final class VoidSoulCrystalItem extends Item {
    public VoidSoulCrystalItem() {
        super(new Properties().food(new FoodProperties.Builder()
                .nutrition(2)
                .saturationMod(0.3F)
                .alwaysEat()
                .fast()
                .build()));
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity eater) {
        final ItemStack result = super.finishUsingItem(stack, level, eater);
        if (!level.isClientSide && eater instanceof ServerPlayer serverPlayer) {
            ManaRecovery.activateTripleRecovery(serverPlayer, ManaAttribute.MANA2);
        }
        return result;
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> lines, final TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.thekerllos.void_soul_crystal.effect")
                .withStyle(style -> style.withColor(0xADA7F7)));
    }
}
