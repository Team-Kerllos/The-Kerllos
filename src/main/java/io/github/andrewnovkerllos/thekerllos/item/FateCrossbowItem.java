// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

public final class FateCrossbowItem extends CrossbowItem {
    private static final String STAKE = "thekerllos:fate_stake";
    private static final String CASTER = "thekerllos:fate_caster";
    private static final float LOAD = 4;

    public FateCrossbowItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment != Enchantments.MULTISHOT && enchantment != Enchantments.PIERCING
                && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isCharged(stack)) {
            if (!level.isClientSide) fire(player, stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.getHealth() <= LOAD) {
            if (!level.isClientSide) failure(player, "health");
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static void failure(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.thekerllos.fate_crossbow." + key), true);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        if (level.isClientSide || !(user instanceof Player player) || !player.isAlive()
                || getUseDuration(stack) - left < getChargeDuration(stack)) return;
        if (isCharged(stack)) return;
        if (player.getHealth() <= LOAD) {
            failure(player, "health");
            return;
        }
        player.setHealth(player.getHealth() - LOAD);
        setCharged(stack, true);
        level.playSound(null, player, SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS, 1, 0.8F);
    }

    public static void activate(ServerPlayer player, ItemStack stack) {
        if (!player.isAlive() || player.isSpectator() || !(stack.getItem() instanceof FateCrossbowItem)
                || (stack != player.getMainHandItem() && stack != player.getOffhandItem())) return;
        if (!isCharged(stack)) {
            failure(player, "empty");
            return;
        }
        if (isArmed(stack, player)) return;
        float stake = player.getHealth() / 2;
        if (stake <= 0) return;
        player.setHealth(player.getHealth() - stake);
        stack.getOrCreateTag().putFloat(STAKE, stake);
        stack.getOrCreateTag().putUUID(CASTER, player.getUUID());
        player.level().playSound(null, player, SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS, 1, 0.5F);
    }

    public static boolean isArmed(ItemStack stack, Player player) {
        if (!(stack.getItem() instanceof FateCrossbowItem) || !isCharged(stack)) return false;
        var tag = stack.getTag();
        return tag != null && tag.hasUUID(CASTER) && player.getUUID().equals(tag.getUUID(CASTER))
                && tag.getFloat(STAKE) > 0;
    }

    private static void fire(Player player, ItemStack stack) {
        // 献祭随装填保存，转手后不能借用别人的生命结算。
        float stake = isArmed(stack, player) ? stack.getTag().getFloat(STAKE) : 0;
        if (!player.level().addFreshEntity(new FateArrow(player, stake))) return;
        setCharged(stack, false);
        stack.removeTagKey(STAKE);
        stack.removeTagKey(CASTER);
        player.level().playSound(null, player, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1, 0.7F);
    }
}
