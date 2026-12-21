// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class FateCrossbowItem extends CrossbowItem {
    private static final float LOAD = 4;

    public FateCrossbowItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isCharged(stack)) {
            if (!level.isClientSide) fire(player, stack, null, 0);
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
        float cost = isCharged(stack) ? 0 : LOAD;
        if (player.getHealth() <= cost) {
            failure(player, "health");
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = player.pick(64, 1, false).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e -> e instanceof LivingEntity target && FateArrow.validTarget(player, target), 0.1F);
        if (hit == null) {
            failure(player, "target");
            return;
        }
        fire(player, stack, (LivingEntity) hit.getEntity(), cost);
    }

    private static void fire(Player player, ItemStack stack, LivingEntity target, float cost) {
        float stake = target == null ? 0 : (player.getHealth() - cost) / 2;
        FateArrow arrow = new FateArrow(player, target, stake);
        if (!player.level().addFreshEntity(arrow)) return;
        setCharged(stack, false);
        if (target != null) {
            if (player.getUseItem() == stack) player.stopUsingItem();
            player.setHealth(stake);
            if (player instanceof ServerPlayer server) DomainNetwork.flashWeapon(server, 0x5050C8);
        }
        player.level().playSound(null, player, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1, 0.7F);
    }
}
