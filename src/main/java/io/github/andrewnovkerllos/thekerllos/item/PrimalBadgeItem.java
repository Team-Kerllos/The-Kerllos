// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 原初徽章：右键立即重铸玩家的本源/虚无/衍构三项，并确定天赋方向。一次性消耗。
 */
public class PrimalBadgeItem extends Item {
    public PrimalBadgeItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            // Both outcomes spend the badge: a successful reforge, or the punishment blast when the
            // player already has a talent / the pool cannot take the roll.
            ManaReforge.reforge(serverPlayer);
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Level level,
                                final java.util.List<Component> tooltip, final net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(Component.literal("用来决定玩家资质的物品，看看您更擅长哪个方向吧！")
                .withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
    }
}
