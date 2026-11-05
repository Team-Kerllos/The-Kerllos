// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import io.github.andrewnovkerllos.thekerllos.DomainExpansionManager;

/**
 * Heart of Ancient Plants. Right click unfolds a 20-block domain centered on
 * the user: the user and every non-hostile creature inside keep Regeneration V
 * for ten seconds while hostile creatures get Poison II and Wither II for five
 * seconds. Crops inside are instantly grown. Green particles expand to the
 * boundary, then slowly revolve around it. Fifteen-second cooldown.
 */
public class HeartOfAncientPlantsItem extends Item {
    /** Domain radius in blocks. */
    public static final double DOMAIN_RADIUS = 20.0d;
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
    /** Crop growth scan range below/above the user's feet. */
    private static final int CROP_SCAN_Y_DOWN = 3;
    private static final int CROP_SCAN_Y_UP = 6;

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

    /** Unfolds the domain: hostile creatures are debuffed, everything else is healed. */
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

        growCropsInRange(level, player.position());
        DomainExpansionManager.start(level, new Vec3(player.getX(), player.getY(), player.getZ()));
    }

    /** Instantly grows every non-max-age crop within the domain radius. */
    private void growCropsInRange(final ServerLevel level, final Vec3 center) {
        final BlockPos centerPos = BlockPos.containing(center);
        final Iterable<BlockPos> positions = BlockPos.betweenClosedStream(
                centerPos.offset(-(int) DOMAIN_RADIUS, -CROP_SCAN_Y_DOWN, -(int) DOMAIN_RADIUS),
                centerPos.offset((int) DOMAIN_RADIUS, CROP_SCAN_Y_UP, (int) DOMAIN_RADIUS))::iterator;
        for (final BlockPos pos : positions) {
            final BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                crop.growCrops(level, pos.immutable(), state);
            }
        }
    }
}
