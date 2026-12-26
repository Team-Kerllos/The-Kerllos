// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;

import java.util.List;

public final class VoidBladeItem extends SwordItem {
    private static final int COOLDOWN_TICKS = 400;
    private static final int MARK_TICKS = 300;
    private static final int ANNIHILATION_TICKS = 160;
    public static final double RADIUS = 20.0;

    public VoidBladeItem() {
        super(Tiers.DIAMOND, 7, -2.4F, new Properties());
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide && target.isAlive()) {
            target.addEffect(new MobEffectInstance(VoidEffects.VOID_MARK.get(), CastStats.of(stack).ticks("status", MARK_TICKS),
                    0, false, false, true), attacker);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!player.isAlive() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            var stats=CastStats.of(stack);
            double radius=stats.radius(RADIUS);
            final List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(radius),
                    candidate -> candidate.isAlive() && candidate.distanceToSqr(player) <= radius * radius
                            && candidate.hasEffect(VoidEffects.VOID_MARK.get()));
            if (targets.isEmpty()) {
                EquipmentManaService.notifyFailure(player, "message.thekerllos.void_blade.no_target");
                return InteractionResultHolder.fail(stack);
            }
            if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.VOID_BLADE)) {
                return InteractionResultHolder.fail(stack);
            }
            player.getCooldowns().addCooldown(this, stats.ticks("cd", COOLDOWN_TICKS));
            for (final LivingEntity target : targets) {
                if (target.removeEffect(VoidEffects.VOID_MARK.get())) {
                    target.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(),
                            stats.ticks("status", ANNIHILATION_TICKS), 0, false, false, true), player);
                }
            }
            level.playSound(null, player, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.9F, 1.0F);
            if (player instanceof ServerPlayer serverPlayer) {
                DomainNetwork.flashWeapon(serverPlayer, 0x5050C8);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
