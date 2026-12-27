// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.BladeAbilityManager;
import io.github.andrewnovkerllos.thekerllos.etching.CastStats;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Ice blade: melee chill and a server-owned, non-transferable charged volley. */
public class KerllosBladeItem extends SwordItem {
    public static final int CHARGE_TICKS = 16;
    private static final int USE_DURATION_TICKS = 72000;
    private static final int MELEE_FREEZE_TICKS = 140;
    private static final int SLOWNESS_DURATION_TICKS = 20;

    public KerllosBladeItem(final Tier tier, final int attackDamage, final float attackSpeed,
                           final Item.Properties properties) {
        super(tier, attackDamage, attackSpeed, properties);
    }

    /** Charge progress used only for client camera feedback. */
    public static float getChargeProgress(final Player player) {
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof KerllosBladeItem)) {
            return 0.0f;
        }
        final int used = player.getUseItem().getUseDuration() - player.getUseItemRemainingTicks();
        return Math.max(0.0f, Math.min(1.0f, used / (float) CHARGE_TICKS));
    }

    @Override
    public boolean hurtEnemy(final ItemStack stack, final LivingEntity target, final LivingEntity attacker) {
        if (!target.level().isClientSide) {
            target.setTicksFrozen(Math.max(target.getTicksFrozen(), MELEE_FREEZE_TICKS));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    CastStats.of(stack).ticks("status", SLOWNESS_DURATION_TICKS), 0), attacker);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player,
                                                 final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer
                && !EquipmentManaService.canAfford(serverPlayer, stack, EquipmentManaRegistry.ICE_BLADE)) {
            EquipmentManaService.notifyIfInsufficient(serverPlayer, stack, EquipmentManaRegistry.ICE_BLADE);
            return InteractionResultHolder.fail(stack);
        }
        final InteractionResultHolder<ItemStack> result = ItemUtils.startUsingInstantly(level, player, hand);
        if (player instanceof ServerPlayer serverPlayer) {
            BladeAbilityManager.beginCharge(serverPlayer, stack);
        }
        return result;
    }

    @Override
    public int getUseDuration(final ItemStack stack) {
        return USE_DURATION_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(final ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public void releaseUsing(final ItemStack stack, final Level level, final LivingEntity entity,
                             final int timeLeft) {
        if (entity instanceof ServerPlayer player) {
            BladeAbilityManager.stopCharging(player);
        }
    }

    /** Forge also invokes this for slot changes and other non-release interruptions. */
    @Override
    public void onStopUsing(final ItemStack stack, final LivingEntity entity, final int count) {
        if (entity instanceof ServerPlayer player) {
            BladeAbilityManager.stopCharging(player);
        }
    }
}
