// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import io.github.andrewnovkerllos.thekerllos.DomainExpansionManager;

/**
 * Heart of Ancient Plants. Right click unfolds a 40-block domain centered on
 * the user: allies inside keep Regeneration V for ten seconds while hostile
 * creatures get Poison II and Wither II for five seconds. Green particles
 * expand to the boundary, then slowly revolve around it for the domain's
 * lifetime. Fifteen-second cooldown.
 */
public class HeartOfAncientPlantsItem extends Item {
    /** Domain radius in blocks. */
    public static final double DOMAIN_RADIUS = 40.0d;
    /** Regeneration V duration (10 seconds). */
    private static final int REGEN_DURATION_TICKS = 200;
    /** Regeneration amplifier 4 = level V. */
    private static final int REGEN_AMPLIFIER = 4;
    /** Poison II / Wither II duration (5 seconds). */
    private static final int DEBUFF_DURATION_TICKS = 100;
    /** Amplifier 1 = level II. */
    private static final int DEBUFF_AMPLIFIER = 1;
    /** Item cooldown (15 seconds). */
    private static final int COOLDOWN_TICKS = 300;

    public HeartOfAncientPlantsItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            unfoldDomain(serverLevel, player);
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void unfoldDomain(final ServerLevel level, final Player player) {
        final AABB area = player.getBoundingBox().inflate(DOMAIN_RADIUS);
        // The user always receives Regeneration V.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_DURATION_TICKS, REGEN_AMPLIFIER));

        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate != player && candidate.isAlive())) {
            if (target instanceof Enemy) {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, DEBUFF_DURATION_TICKS, DEBUFF_AMPLIFIER));
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, DEBUFF_DURATION_TICKS, DEBUFF_AMPLIFIER));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_DURATION_TICKS, REGEN_AMPLIFIER));
            }
        }

        DomainExpansionManager.start(level, new Vec3(player.getX(), player.getY(), player.getZ()));
    }
}
