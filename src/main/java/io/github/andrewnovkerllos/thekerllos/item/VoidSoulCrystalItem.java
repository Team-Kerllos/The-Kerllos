// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 虚无魂晶：收割者被动「灵魂摄取」的产物，既可作合成材料也可直接食用，
 * 吃下后立即恢复当前虚无魔力上限的 40%。
 */
public final class VoidSoulCrystalItem extends Item {
    public static final double RESTORE_FRACTION = 0.40D;

    public VoidSoulCrystalItem() {
        super(new Properties().food(new FoodProperties.Builder()
                .nutrition(2)
                .saturationMod(0.3F)
                .alwaysEat()
                .fast()
                .build()));
    }

    /** 立即按玩家当前虚无魔力有效上限的 40% 恢复虚无魔力，不超过单系有效上限与全局总上限。 */
    public static int restoreVoidMana(final Player player) {
        final int cap = ManaStorage.capacityOf(player, ManaAttribute.MANA2);
        if (cap <= 0) {
            return 0;
        }
        final int restore = Math.max(1, (int) Math.round(cap * RESTORE_FRACTION));
        final int current = Math.max(0, ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2));
        final long otherTotal = ManaStorage.totalExcept(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2);
        final int maxByGlobal = (int) Math.max(0L, (long) ManaStorage.playerMax() - otherTotal);
        final int targetCap = Math.min(cap, maxByGlobal);
        final int next = Math.min(targetCap, Math.max(current, current + restore));
        if (next <= current) {
            return 0;
        }
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA2, next);
        if (player instanceof ServerPlayer serverPlayer) {
            ManaSyncService.sendIfChanged(serverPlayer);
        }
        return next - current;
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity eater) {
        final ItemStack result = super.finishUsingItem(stack, level, eater);
        if (!level.isClientSide && eater instanceof Player player) {
            restoreVoidMana(player);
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
