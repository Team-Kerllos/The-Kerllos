// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import io.github.andrewnovkerllos.thekerllos.network.DomainSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded client-only simulation; absolute world time prevents resync from restarting a domain. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class DomainParticles {
    private static final int MAX_DOMAINS = 32;
    private static final double DOMAIN_VIEW_DISTANCE_SQUARED = 96.0d * 96.0d;
    private static final double PARTICLE_VIEW_DISTANCE_SQUARED = 64.0d * 64.0d;
    private static final double ROTATION_PER_TICK = 0.02d;
    /** Several greens so the ring reads as foliage rather than a flat neon line. */
    private static final ParticleOptions[] GREENS = {
            new DustParticleOptions(new Vector3f(0.08f, 0.45f, 0.12f), 1.25f),
            new DustParticleOptions(new Vector3f(0.16f, 0.70f, 0.22f), 1.25f),
            new DustParticleOptions(new Vector3f(0.26f, 0.92f, 0.34f), 1.20f),
            new DustParticleOptions(new Vector3f(0.42f, 1.00f, 0.48f), 1.10f),
    };
    private static final Map<UUID, DomainSyncPacket> DOMAINS = new LinkedHashMap<>();
    private static final List<DomainSyncPacket> VISIBLE = new ArrayList<>(MAX_DOMAINS);
    private static ClientLevel currentLevel;

    private DomainParticles() {
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        private ClientSetup() {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event) {
            event.enqueueWork(() -> DomainNetwork.setClientReceiver(packet -> {
                DomainParticles.accept(packet);
                DomainSigilRenderer.accept(packet);
            }));
        }
    }

    public static void accept(final DomainSyncPacket packet) {
        final ClientLevel level = Minecraft.getInstance().level;
        ensureLevel(level);
        if (level == null || !level.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (packet.duration() == 0) {
            DOMAINS.remove(packet.id());
            return;
        }
        if (!valid(packet) || level.getGameTime() - packet.startTime() >= packet.duration()
                || packet.startTime() - level.getGameTime() > 300) {
            return;
        }
        if (!DOMAINS.containsKey(packet.id()) && DOMAINS.size() >= MAX_DOMAINS) {
            DOMAINS.remove(DOMAINS.keySet().iterator().next());
        }
        DOMAINS.put(packet.id(), packet);
    }

    private static boolean valid(final DomainSyncPacket packet) {
        return Double.isFinite(packet.center().x) && Double.isFinite(packet.center().y)
                && Double.isFinite(packet.center().z)
                && Math.abs(packet.center().x) <= 30_000_000 && Math.abs(packet.center().z) <= 30_000_000
                && Math.abs(packet.center().y) <= 30_000_000
                && packet.duration() > 0 && packet.duration() <= 300
                && Float.isFinite(packet.radius()) && packet.radius() > 0 && packet.radius() <= 20
                && Float.isFinite(packet.height()) && packet.height() > 0 && packet.height() <= 50
                && packet.expandTicks() > 0 && packet.expandTicks() <= packet.duration();
    }

    @SubscribeEvent
    public static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        ensureLevel(level);
        if (level == null || minecraft.isPaused()) {
            return;
        }
        final long now = level.getGameTime();
        DOMAINS.values().removeIf(domain -> now - domain.startTime() >= domain.duration());
        final Entity camera = minecraft.getCameraEntity();
        if (camera == null || DOMAINS.isEmpty()) {
            return;
        }
        VISIBLE.clear();
        for (final DomainSyncPacket domain : DOMAINS.values()) {
            if (camera.distanceToSqr(domain.center().x, domain.center().y + domain.height() * 0.5d,
                    domain.center().z) <= DOMAIN_VIEW_DISTANCE_SQUARED) {
                VISIBLE.add(domain);
            }
        }
        if (VISIBLE.isEmpty()) {
            return;
        }
        final ParticleStatus setting = minecraft.options.particles().get();
        final int budget = setting == ParticleStatus.ALL ? 256 : setting == ParticleStatus.DECREASED ? 96 : 24;
        final int perDomain = Math.min(setting == ParticleStatus.MINIMAL ? 8 : 72,
                Math.max(1, budget / VISIBLE.size()));
        int remaining = budget;
        // Rotate priority when many domains compete for the minimal particle budget.
        final int first = (int) Math.floorMod(now, (long) VISIBLE.size());
        for (int index = 0; index < VISIBLE.size() && remaining > 0; index++) {
            final DomainSyncPacket domain = VISIBLE.get((first + index) % VISIBLE.size());
            final int count = Math.min(perDomain, remaining);
            render(level, camera, domain, now, count);
            remaining -= count;
        }
        VISIBLE.clear();
    }

    private static void render(final ClientLevel level, final Entity camera, final DomainSyncPacket domain,
                               final long now, final int count) {
        final long age = Math.max(0L, now - domain.startTime());
        final double radius = domain.radius() * Math.min(1.0d, age / (double) domain.expandTicks());
        final double rotation = Math.max(0L, age - domain.expandTicks()) * ROTATION_PER_TICK;
        for (int i = 0; i < count; i++) {
            final double angle = rotation + i * Math.PI * 2.0d / count;
            final double x = domain.center().x + Math.cos(angle) * radius;
            final double y = domain.center().y + level.random.nextDouble() * domain.height();
            final double z = domain.center().z + Math.sin(angle) * radius;
            if (camera.distanceToSqr(x, y, z) > PARTICLE_VIEW_DISTANCE_SQUARED) {
                continue;
            }
            // Explicit range and setting budgets above replace the vanilla 32-block particle limiter.
            // Greens only: no white sparks on the boundary.
            final ParticleOptions green = GREENS[(int) Math.floorMod(now + i * 7L, (long) GREENS.length)];
            level.addParticle(green, true, x, y, z, 0.0d, 0.0d, 0.0d);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() == currentLevel) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void ensureLevel(final ClientLevel level) {
        if (level != currentLevel) {
            clear();
            currentLevel = level;
        }
    }

    private static void clear() {
        DOMAINS.clear();
        VISIBLE.clear();
        currentLevel = null;
    }
}
