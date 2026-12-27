// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import io.github.andrewnovkerllos.thekerllos.network.DomainSyncPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Server metadata only: effects re-pulse once per second; all particle simulation lives on the client. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DomainExpansionManager {
    private static final int DOMAIN_DURATION_TICKS = 300;
    /** 法阵与边界扩散刻数：原 40 刻提速 1.5 倍为 27 刻（约 1.35 秒扩散至 20 格半径）。 */
    public static final int EXPAND_TICKS = 27;
    private static final float RADIUS = 20.0f;
    private static final float HEIGHT = 50.0f;
    private static final int MAX_DOMAINS = 128;
    private static final int VISIBILITY_CHECK_INTERVAL = 20;
    /** Effects pulse once per second for three seconds each. */
    private static final int EFFECT_PULSE_INTERVAL = 20;
    // Sphere around the column midpoint includes the full 20-radius, 50-high visual plus viewing margin.
    private static final double VIEW_DISTANCE_SQUARED = 128.0d * 128.0d;
    private static final List<ActiveDomain> ACTIVE_DOMAINS = new ArrayList<>();

    private DomainExpansionManager() {
    }

    public static void start(final ServerLevel level, final Vec3 center) {
        start(level, center, null);
    }

    public static void start(final ServerLevel level, final Vec3 center, @Nullable final UUID casterUuid) {
        start(level,center,casterUuid,CastStats.EMPTY);
    }

    public static void start(ServerLevel level,Vec3 center,@Nullable UUID casterUuid,CastStats stats){
        if(casterUuid!=null)ACTIVE_DOMAINS.removeIf(old->{
            if(!casterUuid.equals(old.casterUuid))return false;
            var stop=old.packet(0);
            for(var observer:old.level.players())DomainNetwork.send(observer,stop);
            return true;
        });
        if (ACTIVE_DOMAINS.size() >= MAX_DOMAINS) {
            final ActiveDomain evicted = ACTIVE_DOMAINS.remove(0);
            final DomainSyncPacket stop = evicted.packet(0);
            // Include players who previously saw this domain but have since left its visible range.
            for (final ServerPlayer player : evicted.level.players()) {
                DomainNetwork.send(player, stop);
            }
        }
        final ActiveDomain domain = new ActiveDomain(level, center, casterUuid,stats);
        ACTIVE_DOMAINS.add(domain);
        syncNewObservers(domain);
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        final Iterator<ActiveDomain> iterator = ACTIVE_DOMAINS.iterator();
        while (iterator.hasNext()) {
            final ActiveDomain domain = iterator.next();
            if (domain.level.getGameTime() - domain.startTime >= domain.duration) {
                iterator.remove();
                continue;
            }
            if (++domain.visibilityTicks >= VISIBILITY_CHECK_INTERVAL) {
                domain.visibilityTicks = 0;
                syncNewObservers(domain);
            }
            domain.pulseTicks += Math.max(0, 100 + domain.stats.get("pulse"));
            if (domain.pulseTicks >= EFFECT_PULSE_INTERVAL*100) {
                domain.pulseTicks -= EFFECT_PULSE_INTERVAL*100;
                final Player caster = domain.casterUuid == null ? null
                        : domain.level.getPlayerByUUID(domain.casterUuid);
                io.github.andrewnovkerllos.thekerllos.item.HeartOfAncientPlantsItem
                        .applyDomainPulse(domain.level, domain.center, domain.casterUuid, caster,domain.stats);
            }
        }
    }

    /** Once per second per active domain, not once per particle/tick. Only newcomers get a packet. */
    private static void syncNewObservers(final ActiveDomain domain) {
        final Set<UUID> visible = new HashSet<>();
        DomainSyncPacket packet = null;
        for (final ServerPlayer player : domain.level.players()) {
            if (player.distanceToSqr(domain.center.x, domain.center.y + HEIGHT * 0.5d, domain.center.z)
                    > VIEW_DISTANCE_SQUARED) {
                continue;
            }
            final UUID id = player.getUUID();
            visible.add(id);
            if (domain.observers.add(id)) {
                if (packet == null) {
                    packet = domain.packet(domain.duration);
                }
                DomainNetwork.send(player, packet);
            }
        }
        domain.observers.retainAll(visible);
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ACTIVE_DOMAINS.removeIf(domain -> domain.level == level);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        ACTIVE_DOMAINS.clear();
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
        forgetObserver(event);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(final PlayerEvent.PlayerLoggedOutEvent event) {
        forgetObserver(event);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(final PlayerEvent.PlayerRespawnEvent event) {
        forgetObserver(event);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event) {
        forgetObserver(event);
    }

    private static void forgetObserver(final PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            for (final ActiveDomain domain : ACTIVE_DOMAINS) {
                domain.observers.remove(player.getUUID());
            }
        }
    }

    private static final class ActiveDomain {
        final UUID id = UUID.randomUUID();
        final ServerLevel level;
        final Vec3 center;
        @Nullable
        final UUID casterUuid;
        final long startTime;
        final Set<UUID> observers = new HashSet<>();
        int visibilityTicks;
        int pulseTicks;
        final int duration;
        final CastStats stats;

        ActiveDomain(final ServerLevel level, final Vec3 center, @Nullable final UUID casterUuid,CastStats stats) {
            this.stats=stats;
            duration=stats.ticks("duration",DOMAIN_DURATION_TICKS);
            this.level = level;
            this.center = center;
            this.casterUuid = casterUuid;
            this.startTime = level.getGameTime();
        }

        DomainSyncPacket packet(final int duration) {
            final int safeDuration = Math.max(1, duration);
            return new DomainSyncPacket(id, level.dimension().location(), center, startTime,
                    safeDuration, stats.radius(RADIUS), HEIGHT, Math.min(EXPAND_TICKS, safeDuration));
        }
    }
}
