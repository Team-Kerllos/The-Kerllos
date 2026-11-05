// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;

import java.util.List;

/**
 * Kerllos Blade. On melee hit, chills the target with a powder-snow freeze
 * plus one second of Slowness. Holding right click charges for 0.8 seconds,
 * during which four ice bolts orbit the player; on completion the orbiting
 * bolts fire along the crosshair, followed by ten more bolts at two-tick
 * intervals. Short charge releases are cancelled. No other behaviour.
 */
public class KerllosBladeItem extends SwordItem {
    /** Freeze progress for an instant full powder-snow freeze; it then thaws over roughly three seconds. */
    private static final int FREEZE_TICKS = 140;
    /** Slowness I applied on hit. */
    private static final int SLOWNESS_DURATION_TICKS = 20;
    /** Right-click hold time required to fire the volley (0.8 seconds). */
    private static final int CHARGE_TICKS = 16;
    /** Cooldown applied after a successful charge (1.5 seconds). */
    private static final int VOLLEY_COOLDOWN_TICKS = 30;
    /** Orbiting bolts summoned during the charge. */
    private static final int ORBIT_BOLT_COUNT = 4;
    /** Follow-up bolts fired from the hand after the orbiting ones launch. */
    private static final int VOLLEY_SIZE = 10;
    /** Ticks between follow-up volley shots. */
    private static final int VOLLEY_SHOT_INTERVAL_TICKS = 2;
    private static final float BOLT_SPEED = 1.8f;
    private static final float BOLT_SPREAD = 1.0f;
    /** Search box for reclaiming orbiting bolts around the player. */
    private static final double ORBIT_SEARCH_RANGE = 8.0d;
    /** Total use duration must exceed the charge time so the hold can complete. */
    private static final int USE_DURATION_TICKS = 72000;

    private static final String TAG_VOLLEY_REMAINING = "VolleyRemaining";
    private static final String TAG_SHOT_DELAY = "ShotDelay";

    public KerllosBladeItem(final Tier tier, final int attackDamage, final float attackSpeed, final Item.Properties properties) {
        super(tier, attackDamage, attackSpeed, properties);
    }

    /**
     * Charge progress (0..1) when the player is holding this blade in use;
     * zero when not charging. Used by client-side camera effects.
     */
    public static float getChargeProgress(final Player player) {
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof KerllosBladeItem)) {
            return 0.0f;
        }
        final ItemStack stack = player.getUseItem();
        final int used = stack.getUseDuration() - player.getUseItemRemainingTicks();
        return Math.min(1.0f, used / (float) CHARGE_TICKS);
    }

    @Override
    public boolean hurtEnemy(final ItemStack stack, final LivingEntity target, final LivingEntity attacker) {
        target.setTicksFrozen(FREEZE_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_DURATION_TICKS, 0), attacker);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            summonOrbitingBolts(serverLevel, player);
        }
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
    public void releaseUsing(final ItemStack stack, final Level level, final LivingEntity entity, final int timeLeft) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel
                && entity instanceof ServerPlayer player
                && getUseDuration(stack) - timeLeft < CHARGE_TICKS) {
            // Charge released early: the orbiting bolts dissipate without firing.
            for (final IceBolt bolt : findOrbitingBolts(serverLevel, player)) {
                bolt.discard();
            }
        }
    }

    @Override
    public void inventoryTick(final ItemStack stack, final Level level, final Entity entity, final int slot, final boolean selected) {
        if (level instanceof ServerLevel serverLevel && entity instanceof ServerPlayer player) {
            if (player.isUsingItem() && player.getUseItem() == stack
                    && player.getUseItemRemainingTicks() <= USE_DURATION_TICKS - CHARGE_TICKS) {
                fireChargedVolley(serverLevel, player, stack);
            } else {
                tickFollowUpVolley(serverLevel, player, stack);
            }
        }
    }

    /** Summons the orbiting bolts, spread evenly around the player. */
    private void summonOrbitingBolts(final ServerLevel level, final Player player) {
        for (int i = 0; i < ORBIT_BOLT_COUNT; i++) {
            final IceBolt bolt = new IceBolt(level, player);
            bolt.setOrbitPhase((float) (i * (Math.PI * 2.0d / ORBIT_BOLT_COUNT)));
            bolt.startOrbiting();
            level.addFreshEntity(bolt);
        }
    }

    /** Fires the orbiting bolts along the crosshair, then queues the follow-up volley. */
    private void fireChargedVolley(final ServerLevel level, final ServerPlayer player, final ItemStack stack) {
        player.stopUsingItem();
        final Vec3 look = player.getViewVector(1.0f);
        for (final IceBolt bolt : findOrbitingBolts(level, player)) {
            bolt.launch(look);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0f, 0.8f);
        player.getCooldowns().addCooldown(this, VOLLEY_COOLDOWN_TICKS);

        final CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(TAG_VOLLEY_REMAINING, VOLLEY_SIZE);
        tag.putInt(TAG_SHOT_DELAY, 0);
    }

    /** Emits the queued follow-up bolts from the hand at two-tick intervals. */
    private void tickFollowUpVolley(final ServerLevel level, final ServerPlayer player, final ItemStack stack) {
        final CompoundTag tag = stack.getTag();
        if (tag == null || tag.getInt(TAG_VOLLEY_REMAINING) <= 0) {
            return;
        }
        int delay = tag.getInt(TAG_SHOT_DELAY);
        if (delay <= 0) {
            shootIceBolt(level, player);
            tag.putInt(TAG_VOLLEY_REMAINING, tag.getInt(TAG_VOLLEY_REMAINING) - 1);
            delay = VOLLEY_SHOT_INTERVAL_TICKS;
        } else {
            delay--;
        }
        tag.putInt(TAG_SHOT_DELAY, delay);
    }

    private void shootIceBolt(final ServerLevel level, final ServerPlayer player) {
        final IceBolt bolt = new IceBolt(level, player);
        bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, BOLT_SPEED, BOLT_SPREAD);
        level.addFreshEntity(bolt);
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Finds this player's still-orbiting bolts so they can be launched or cancelled. */
    private List<IceBolt> findOrbitingBolts(final ServerLevel level, final ServerPlayer player) {
        return level.getEntitiesOfClass(IceBolt.class,
                player.getBoundingBox().inflate(ORBIT_SEARCH_RANGE),
                bolt -> bolt.isOrbiting() && bolt.getOwner() == player);
    }
}
