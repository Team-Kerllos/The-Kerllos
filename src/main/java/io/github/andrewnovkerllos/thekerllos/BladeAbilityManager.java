// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import io.github.andrewnovkerllos.thekerllos.item.KerllosBladeItem;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Logical-server-only transient state. No ability state is written to an item,
 * player or world NBT. All entry points run on the server thread.
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class BladeAbilityManager {
    public static final int FREEZE_VALUE = 140;
    public static final int FREEZE_DURATION_TICKS = 60;
    private static final int ORBIT_COUNT = 4;
    private static final int FOLLOW_UP_COUNT = 10;
    private static final int SHOT_INTERVAL_TICKS = 2;
    private static final int COOLDOWN_TICKS = 30;
    private static final int CHARGE_TIMEOUT_TICKS = 40;
    private static final float BOLT_SPEED = 1.8f;
    private static final float BOLT_SPREAD = 1.0f;

    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final Map<UUID, FrozenTarget> FROZEN_TARGETS = new HashMap<>();

    private BladeAbilityManager() {
    }

    /** Called after startUsingItem, so the first entity tick can validate the charge. */
    public static void beginCharge(final ServerPlayer player, final ItemStack stack) {
        final Cast previous = CASTS.remove(player.getUUID());
        if (previous != null) {
            previous.discardBolts();
        }
        if (!player.isAlive() || player.isRemoved() || player.hasDisconnected()
                || !player.isUsingItem() || player.getUseItem() != stack) {
            return;
        }
        final Cast cast = new Cast(player, stack);
        CASTS.put(player.getUUID(), cast);
        for (int i = 0; i < ORBIT_COUNT; i++) {
            final IceBolt bolt = new IceBolt(cast.level, player);
            bolt.setOrbitPhase((float) (i * Math.PI * 2.0d / ORBIT_COUNT));
            bolt.startOrbiting();
            if (cast.level.addFreshEntity(bolt)) {
                cast.bolts.add(bolt);
            }
        }
    }

    /** Cancels only a charge; stopUsingItem on a successful launch cannot erase it. */
    public static void stopCharging(final ServerPlayer player) {
        final Cast cast = CASTS.get(player.getUUID());
        if (cast != null && cast.player == player && cast.charging) {
            cancel(player);
        }
    }

    /** Exact instance membership prevents old/restored orbiters joining a new volley. */
    public static boolean ownsOrbitingBolt(final ServerPlayer player, final IceBolt bolt) {
        final Cast cast = CASTS.get(player.getUUID());
        return cast != null && cast.player == player && cast.charging && cast.isValid()
                && cast.isChargingStack() && cast.bolts.contains(bolt);
    }

    /** Every hit refreshes a full three-second hold, independently of damage immunity. */
    public static void refreshFreeze(final LivingEntity target) {
        refreshFreeze(target,CastStats.EMPTY);
    }

    public static void refreshFreeze(final LivingEntity target,CastStats stats) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive() || target.isRemoved()
                || !target.canFreeze()) {
            return;
        }
        target.setTicksFrozen(FREEZE_VALUE);
        FROZEN_TARGETS.put(target.getUUID(), new FrozenTarget(target, level,
                level.getGameTime() + stats.ticks("status",FREEZE_DURATION_TICKS)));
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickCasts();
        tickFrozenTargets();
    }

    private static void tickCasts() {
        final Iterator<Cast> iterator = CASTS.values().iterator();
        while (iterator.hasNext()) {
            final Cast cast = iterator.next();
            if (!cast.isValid() || (cast.charging && (!cast.isChargingStack()
                    || cast.level.getGameTime() - cast.startedAt > CHARGE_TIMEOUT_TICKS))) {
                iterator.remove();
                cast.discardBolts();
                continue;
            }
            cast.bolts.removeIf(IceBolt::isRemoved);
            final long now = cast.level.getGameTime();
            if (cast.charging) {
                final int used = cast.stack.getUseDuration() - cast.player.getUseItemRemainingTicks();
                if (used >= KerllosBladeItem.CHARGE_TICKS) {
                    launch(cast, now);
                }
            } else if (cast.remaining > 0 && now >= cast.nextShotAt) {
                final IceBolt bolt = new IceBolt(cast.level, cast.player);
                bolt.shootFromRotation(cast.player, cast.player.getXRot(), cast.player.getYRot(),
                        0.0f, BOLT_SPEED, BOLT_SPREAD);
                cast.stats.launch(bolt,false);
                cast.level.addFreshEntity(bolt);
                cast.level.playSound(null, cast.player.blockPosition(), SoundEvents.SNOWBALL_THROW,
                        SoundSource.PLAYERS, 1.0f, 1.0f);
                cast.remaining--;
                cast.nextShotAt = now + SHOT_INTERVAL_TICKS;
            }
            if (!cast.charging && cast.remaining == 0) {
                iterator.remove();
            }
        }
    }

    private static void launch(final Cast cast, final long now) {
        cast.stats=CastStats.of(cast.stack);
        var blade=cast.stack.getItem();
        if (!EquipmentManaService.tryConsume(cast.player, cast.stack, EquipmentManaRegistry.ICE_BLADE)) {
            cast.charging = false;
            cast.remaining = 0;
            cast.discardBolts();
            cast.player.stopUsingItem();
            cast.stack = ItemStack.EMPTY;
            return;
        }
        // Commit before stopUsingItem: its Forge callback must not cancel a completed charge.
        cast.charging = false;
        final Vec3 look = cast.player.getViewVector(1.0f);
        for (final IceBolt bolt : cast.bolts) {
            if (!bolt.isRemoved() && bolt.isOrbiting()) {
                bolt.launch(look);
                cast.stats.launch(bolt,false);
            }
        }
        // Once launched, projectiles manage their own lifetime; keep them out of cast.bolts so a
        // subsequent cast after cooldown does not destroy airborne bolts from the previous volley.
        cast.bolts.clear();
        cast.player.getCooldowns().addCooldown(blade, cast.stats.ticks("cd",COOLDOWN_TICKS));
        cast.player.stopUsingItem();
        cast.stack = ItemStack.EMPTY;
        cast.remaining = FOLLOW_UP_COUNT;
        cast.nextShotAt = now + 1;
        cast.level.playSound(null, cast.player.blockPosition(), SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS, 1.0f, 0.8f);
        // After launch, changing slots does not cancel the original caster's ten shots.
        // Their times are launch+1,+3,...,+19, never attached to a transferable stack.
    }

    private static void tickFrozenTargets() {
        final Iterator<FrozenTarget> iterator = FROZEN_TARGETS.values().iterator();
        while (iterator.hasNext()) {
            final FrozenTarget frozen = iterator.next();
            final LivingEntity target = frozen.target;
            if (!target.isAlive() || target.isRemoved() || target.level() != frozen.level
                    || frozen.level.getGameTime() >= frozen.expiresAt) {
                iterator.remove();
                // Do not clear other sources of freezing. Vanilla thaw resumes naturally.
                continue;
            }
            // Vanilla aiStep can subtract two earlier in the tick; restore exactly 140
            // at server tick END for the active 60-tick window, without persisting a timer.
            target.setTicksFrozen(FREEZE_VALUE);
        }
    }

    private static void cancel(final ServerPlayer player) {
        final Cast cast = CASTS.get(player.getUUID());
        if (cast != null && cast.player == player) {
            CASTS.remove(player.getUUID());
            cast.discardBolts();
        }
    }

    private static void forget(final LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            cancel(player);
        }
        final FrozenTarget frozen = FROZEN_TARGETS.get(entity.getUUID());
        if (frozen != null && frozen.target == entity) {
            FROZEN_TARGETS.remove(entity.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(final LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide) {
            forget(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event) {
        forget(event.getEntity());
    }

    @SubscribeEvent
    public static void onLeaveLevel(final EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity living) {
            forget(living);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        final Iterator<Cast> iterator = CASTS.values().iterator();
        while (iterator.hasNext()) {
            final Cast cast = iterator.next();
            if (cast.level == level) {
                iterator.remove();
                cast.discardBolts();
            }
        }
        FROZEN_TARGETS.values().removeIf(frozen -> frozen.level == level);
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        for (final Cast cast : CASTS.values()) {
            cast.discardBolts();
        }
        CASTS.clear();
        FROZEN_TARGETS.clear();
    }

    private static final class Cast {
        final ServerPlayer player;
        final ServerLevel level;
        final long startedAt;
        final List<IceBolt> bolts = new ArrayList<>(ORBIT_COUNT + FOLLOW_UP_COUNT);
        ItemStack stack;
        CastStats stats=CastStats.EMPTY;
        boolean charging = true;
        int remaining;
        long nextShotAt;

        Cast(final ServerPlayer player, final ItemStack stack) {
            this.player = player;
            this.level = player.serverLevel();
            this.stack = stack;
            this.startedAt = level.getGameTime();
        }

        boolean isValid() {
            return player.isAlive() && !player.isRemoved() && !player.hasDisconnected()
                    && player.level() == level;
        }

        boolean isChargingStack() {
            return player.isUsingItem() && player.getUseItem() == stack
                    && player.getItemInHand(player.getUsedItemHand()) == stack;
        }

        void discardBolts() {
            for (final IceBolt bolt : bolts) {
                if (!bolt.isRemoved()) {
                    bolt.discard();
                }
            }
            bolts.clear();
        }
    }

    private static final class FrozenTarget {
        final LivingEntity target;
        final ServerLevel level;
        final long expiresAt;

        FrozenTarget(final LivingEntity target, final ServerLevel level, final long expiresAt) {
            this.target = target;
            this.level = level;
            this.expiresAt = expiresAt;
        }
    }
}
