// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Kerllos Blade. On melee hit, chills the target with a powder-snow freeze
 * plus one second of Slowness. Holding right click for two seconds fires a
 * volley of ten snowballs at the nearest living creature. No other behaviour.
 */
public class KerllosBladeItem extends SwordItem {
    /** Freeze progress for an instant full powder-snow freeze; it then thaws over roughly three seconds. */
    private static final int FREEZE_TICKS = 140;
    /** Slowness I applied on hit. */
    private static final int SLOWNESS_DURATION_TICKS = 20;
    /** Right-click hold time required before the snowball volley fires. */
    private static final int CHARGE_TICKS = 40;
    /** Total cooldown after firing. */
    private static final int VOLLEY_COOLDOWN_TICKS = 20;
    private static final int SNOWBALL_COUNT = 10;
    private static final double TARGET_SEARCH_RANGE = 32.0;
    private static final float SNOWBALL_VELOCITY = 1.5f;
    private static final float SNOWBALL_SPREAD = 1.5f;
    /** Total use duration must exceed the charge time so the hold can complete. */
    private static final int USE_DURATION_TICKS = 72000;

    public KerllosBladeItem(final Tier tier, final int attackDamage, final float attackSpeed, final Item.Properties properties) {
        super(tier, attackDamage, attackSpeed, properties);
    }

    @Override
    public boolean hurtEnemy(final ItemStack stack, final LivingEntity target, final LivingEntity attacker) {
        target.setTicksFrozen(FREEZE_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_DURATION_TICKS, 0), attacker);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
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
    public void inventoryTick(final ItemStack stack, final Level level, final Entity entity, final int slot, final boolean selected) {
        if (level instanceof ServerLevel serverLevel
                && entity instanceof ServerPlayer player
                && player.isUsingItem()
                && player.getUseItem() == stack
                && player.getUseItemRemainingTicks() <= USE_DURATION_TICKS - CHARGE_TICKS) {
            player.stopUsingItem();
            player.getCooldowns().addCooldown(this, VOLLEY_COOLDOWN_TICKS);
            fireSnowballVolley(serverLevel, player);
        }
    }

    private void fireSnowballVolley(final ServerLevel level, final ServerPlayer player) {
        final LivingEntity target = findNearestTarget(level, player);
        if (target == null) {
            return;
        }

        final Vec3 from = player.getEyePosition();
        final Vec3 to = target.getBoundingBox().getCenter();
        final Vec3 delta = to.subtract(from);
        final double horizontalDistance = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        final float xRot = -(float) (Math.atan2(delta.y, horizontalDistance) * 180.0 / Math.PI);
        final float yRot = (float) (Math.atan2(delta.z, delta.x) * 180.0 / Math.PI) - 90.0f;

        for (int i = 0; i < SNOWBALL_COUNT; i++) {
            final Snowball snowball = new Snowball(level, player);
            snowball.shootFromRotation(player, xRot, yRot, 0.0f, SNOWBALL_VELOCITY, SNOWBALL_SPREAD);
            level.addFreshEntity(snowball);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    private LivingEntity findNearestTarget(final ServerLevel level, final ServerPlayer player) {
        final AABB searchBox = player.getBoundingBox().inflate(TARGET_SEARCH_RANGE);
        final List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                candidate -> candidate != player && candidate.isAlive());
        return targets.stream()
                .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(player)))
                .orElse(null);
    }
}
