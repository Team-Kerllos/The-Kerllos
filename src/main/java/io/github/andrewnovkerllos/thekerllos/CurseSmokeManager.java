// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.network.CurseSmokePacket;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Only targets explicitly marked by this skill get smoke; never scans all Wither victims. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class CurseSmokeManager {
    private static final int MAX_TARGETS = 512;
    private static final int MAX_DURATION_TICKS = 300;
    private static final Map<UUID, MarkedTarget> MARKED_TARGETS = new LinkedHashMap<>();

    private CurseSmokeManager() {
    }

    /** Refresh a target's visual duration without retaining a strong reference to the entity. */
    public static void mark(final ServerLevel level, final LivingEntity target, final int durationTicks) {
        if (target.level() != level || !target.isAlive() || target.isRemoved() || durationTicks <= 0) {
            return;
        }
        final UUID uuid = target.getUUID();
        final MarkedTarget previous = MARKED_TARGETS.remove(uuid);
        if (previous != null && previous.level != level) {
            broadcastStop(previous);
        }
        if (MARKED_TARGETS.size() >= MAX_TARGETS) {
            final Iterator<MarkedTarget> iterator = MARKED_TARGETS.values().iterator();
            final MarkedTarget oldest = iterator.next();
            iterator.remove();
            broadcastStop(oldest);
        }
        final MarkedTarget marked = new MarkedTarget(level, uuid, target.getId(),
                level.getGameTime() + Math.min(MAX_DURATION_TICKS, durationTicks));
        MARKED_TARGETS.put(uuid, marked);
        DomainNetwork.sendTracking(target, marked.packet(marked.expiresAt));
    }

    /** Forge tracking events cover late joiners and targets entering the client's entity range. */
    @SubscribeEvent
    public static void onStartTracking(final PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        final Entity target = event.getTarget();
        final MarkedTarget marked = MARKED_TARGETS.get(target.getUUID());
        if (marked != null && target.level() == marked.level && player.level() == marked.level
                && target.getId() == marked.entityId && marked.expiresAt > marked.level.getGameTime()) {
            DomainNetwork.send(player, marked.packet(marked.expiresAt));
        }
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MARKED_TARGETS.isEmpty()) {
            return;
        }
        final Iterator<MarkedTarget> iterator = MARKED_TARGETS.values().iterator();
        while (iterator.hasNext()) {
            final MarkedTarget marked = iterator.next();
            final Entity entity = marked.level.getEntity(marked.uuid);
            if (marked.level.getGameTime() >= marked.expiresAt) {
                iterator.remove();
                // Clients independently expire a marker at the same absolute time; no packet needed.
                continue;
            }
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isRemoved()
                    || living.level() != marked.level || living.getId() != marked.entityId) {
                iterator.remove();
                continue;
            }
            if (!living.hasEffect(MobEffects.POISON) && !living.hasEffect(MobEffects.WITHER)) {
                // Cleared early (milk, another mod, death animation delay): retire the visual once.
                iterator.remove();
                DomainNetwork.sendTracking(living, marked.packet(0));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(final LivingDeathEvent event) {
        if (event.getEntity().level() instanceof ServerLevel) {
            final MarkedTarget removed = MARKED_TARGETS.remove(event.getEntity().getUUID());
            if (removed != null) {
                DomainNetwork.sendTracking(event.getEntity(), removed.packet(0));
            }
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(final EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            final MarkedTarget marked = MARKED_TARGETS.get(event.getEntity().getUUID());
            if (marked != null && marked.level == level) {
                MARKED_TARGETS.remove(marked.uuid);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            MARKED_TARGETS.values().removeIf(marked -> marked.level == level);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        MARKED_TARGETS.clear();
    }

    /** Capacity eviction is rare; include observers that temporarily stopped tracking the entity. */
    private static void broadcastStop(final MarkedTarget marked) {
        final CurseSmokePacket stop = marked.packet(0);
        for (final ServerPlayer player : marked.level.players()) {
            DomainNetwork.send(player, stop);
        }
    }

    private static final class MarkedTarget {
        final ServerLevel level;
        final UUID uuid;
        final int entityId;
        final long expiresAt;

        MarkedTarget(final ServerLevel level, final UUID uuid, final int entityId, final long expiresAt) {
            this.level = level;
            this.uuid = uuid;
            this.entityId = entityId;
            this.expiresAt = expiresAt;
        }

        CurseSmokePacket packet(final long expiry) {
            return new CurseSmokePacket(uuid, entityId, level.dimension().location(), expiry);
        }
    }
}
