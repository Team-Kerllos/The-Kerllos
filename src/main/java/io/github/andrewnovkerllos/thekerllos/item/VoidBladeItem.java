// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

public final class VoidBladeItem extends SwordItem {
    public static final int CHARGE_TICKS = 20;
    private static final int COOLDOWN_TICKS = 400;
    private static final int MARK_TICKS = 300;
    private static final int ANNIHILATION_TICKS = 160;
    private static final double RADIUS = 10.0;

    public VoidBladeItem() {
        super(Tiers.DIAMOND, 7, -2.4F, new Properties());
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide && target.isAlive()) {
            target.addEffect(new MobEffectInstance(VoidEffects.VOID_MARK.get(), MARK_TICKS,
                    0, false, false, true), attacker);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return CHARGE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof Player player && player.isAlive()
                && !player.getCooldowns().isOnCooldown(this)) {
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(RADIUS),
                    candidate -> candidate.isAlive() && candidate.distanceToSqr(player) <= RADIUS * RADIUS
                            && candidate.hasEffect(VoidEffects.VOID_MARK.get()))) {
                if (target.removeEffect(VoidEffects.VOID_MARK.get())) {
                    target.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(),
                            ANNIHILATION_TICKS, 0, false, false, true), player);
                }
            }
        }
        return stack;
    }
}
