// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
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
    private static final String FIRST_LOGIN_HANDLED = TheKerllos.MODID + ":primal_badge_login";

    public static void grantOnFirstLogin(final ServerPlayer player) {
        final var data = player.getPersistentData();
        final var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(FIRST_LOGIN_HANDLED)) {
            return;
        }
        // Forge 在重生时保留此子标签。旧档玩家也只检查一次，不因版本更新补发。
        persisted.putBoolean(FIRST_LOGIN_HANDLED, true);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        if (player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 0
                || player.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) > 0) {
            return;
        }
        final ItemStack badge = new ItemStack(TheKerllos.PRIMAL_BADGE.get());
        if (player.getInventory().getFreeSlot() < 0 || !player.addItem(badge)) {
            player.drop(badge, false);
        }
    }

    public PrimalBadgeItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            // Spend the badge before reforging: a lethal punishment blast triggers LivingDropsEvent
            // synchronously, so shrinking afterwards would leave count=1 in graves or mutate the drop.
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }
            ManaReforge.reforge(serverPlayer);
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
