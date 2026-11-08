// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 原初徽章：长按 3 秒后重铸玩家的本源/虚无/衍构三项，并确定天赋方向。一次性消耗。
 */
public class PrimalBadgeItem extends Item {
    /** Hold time in ticks (three seconds). */
    public static final int USE_TICKS = 60;

    public PrimalBadgeItem(final Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(final ItemStack stack) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(final ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            if (ManaReforge.reforge(player) && !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Level level,
                                final java.util.List<Component> tooltip, final net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(Component.literal("用来决定玩家资质的物品，看看您更擅长哪个方向吧！")
                .withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
    }
}
