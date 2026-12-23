// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.CurseSmokePacket;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SmokeParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Small, target-bound smoke emission independent of server particle packets. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class CurseSmokeParticles {
    private static final int MAX_TARGETS = 128;
    private static final int EMIT_INTERVAL_TICKS = 3;
    private static final int PUFFS_PER_TARGET = 3;
    private static final double VIEW_DISTANCE_SQUARED = 48.0d * 48.0d;
    private static final Map<UUID, CurseSmokePacket> TARGETS = new LinkedHashMap<>();
    private static final List<LivingEntity> VISIBLE = new ArrayList<>(MAX_TARGETS);
    private static ClientLevel currentLevel;

    private CurseSmokeParticles() {
    }

    /** Called from the main mod client-setup hook, which is known to run on both sides. */
    public static void installReceiver() {
        DomainNetwork.setSmokeReceiver(CurseSmokeParticles::accept);
    }

    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.VOID_SMOKE.get(), sprites ->
                (type, level, x, y, z, vx, vy, vz) -> {
                    var puff = new DarkSmoke(level, x, y, z, vx, vy, vz, sprites);
                    puff.setColor(0.12F, 0.10F, 0.78F);
                    puff.setLifetime(14);
                    return puff;
                });
        event.registerSpriteSet(TheKerllos.USURPER_SMOKE.get(), sprites ->
                (type, level, x, y, z, vx, vy, vz) -> {
                    var puff = new DarkSmoke(level, x, y, z, vx, vy, vz, sprites);
                    puff.setColor(0.12F, 0.10F, 0.78F);
                    puff.setLifetime(7);
                    return puff;
                });
        event.registerSpriteSet(TheKerllos.CURSE_SMOKE.get(), sprites ->
                (type, level, x, y, z, vx, vy, vz) -> new DarkSmoke(level, x, y, z, vx, vy, vz, sprites));
    }

    public static void accept(final CurseSmokePacket packet) {
        final ClientLevel level = Minecraft.getInstance().level;
        ensureLevel(level);
        if (level == null || !level.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (packet.expiresAt() == 0) {
            TARGETS.remove(packet.targetUuid());
            return;
        }
        final long now = level.getGameTime();
        // Permit a modest server/client clock offset, while bounding local lifetime to 300 ticks.
        if (packet.entityId() < 0 || packet.expiresAt() <= now || packet.expiresAt() > now + 600) {
            return;
        }
        TARGETS.remove(packet.targetUuid());
        if (TARGETS.size() >= MAX_TARGETS) {
            TARGETS.remove(TARGETS.keySet().iterator().next());
        }
        TARGETS.put(packet.targetUuid(), new CurseSmokePacket(packet.targetUuid(), packet.entityId(),
                packet.dimension(), Math.min(packet.expiresAt(), now + 300)));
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
        final Entity camera = minecraft.getCameraEntity();
        VISIBLE.clear();
        final Iterator<CurseSmokePacket> iterator = TARGETS.values().iterator();
        while (iterator.hasNext()) {
            final CurseSmokePacket packet = iterator.next();
            if (now >= packet.expiresAt()) {
                iterator.remove();
                continue;
            }
            final Entity entity = level.getEntity(packet.entityId());
            // Tracking packets can arrive before an entity spawn. Keep bounded pending state until expiry.
            if (entity == null) {
                continue;
            }
            if (!entity.getUUID().equals(packet.targetUuid()) || !(entity instanceof LivingEntity living)
                    || !living.isAlive() || living.isRemoved()) {
                iterator.remove();
                continue;
            }
            if (camera != null && camera.distanceToSqr(entity) <= VIEW_DISTANCE_SQUARED) {
                VISIBLE.add(living);
            }
        }
        if (now % EMIT_INTERVAL_TICKS != 0 || VISIBLE.isEmpty()) {
            VISIBLE.clear();
            return;
        }
        final ParticleStatus setting = minecraft.options.particles().get();
        final int budget = setting == ParticleStatus.ALL ? 96 : setting == ParticleStatus.DECREASED ? 48 : 12;
        // Several fast-rising puffs per target read as a real plume instead of a faint wisp.
        final int maxTargets = Math.max(1, budget / PUFFS_PER_TARGET);
        final int count = Math.min(maxTargets, VISIBLE.size());
        final int first = (int) Math.floorMod(now / EMIT_INTERVAL_TICKS * (long) maxTargets, (long) VISIBLE.size());
        for (int i = 0; i < count; i++) {
            final LivingEntity target = VISIBLE.get((first + i) % VISIBLE.size());
            for (int puff = 0; puff < PUFFS_PER_TARGET; puff++) {
                final double x = target.getX() + (level.random.nextDouble() - 0.5d) * (target.getBbWidth() + 0.4d);
                final double y = target.getY() + target.getBbHeight() * (0.2d + level.random.nextDouble() * 0.7d);
                final double z = target.getZ() + (level.random.nextDouble() - 0.5d) * (target.getBbWidth() + 0.4d);
                level.addParticle(TheKerllos.CURSE_SMOKE.get(), true, x, y, z,
                        (level.random.nextDouble() - 0.5d) * 0.04d,
                        0.40d + level.random.nextDouble() * 0.25d,
                        (level.random.nextDouble() - 0.5d) * 0.04d);
            }
        }
        VISIBLE.clear();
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
        TARGETS.clear();
        VISIBLE.clear();
        currentLevel = null;
    }

    /** Vanilla animated smoke sprites and upward physics, tinted in varied greens. */
    private static final class DarkSmoke extends SmokeParticle {
        DarkSmoke(final ClientLevel level, final double x, final double y, final double z,
                  final double vx, final double vy, final double vz, final SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz, 1.8f, sprites);
            // Mix deep forest green with brighter leaf green so the plume has depth.
            final float shade = 0.7f + random.nextFloat() * 0.6f;
            setColor(0.08f * shade, 0.55f * shade, 0.14f * shade);
            setLifetime(55 + random.nextInt(26));
            setAlpha(0.85f);
        }

        @Override
        public void tick() {
            super.tick();
            setAlpha(0.85f * Math.max(0.0f, 1.0f - age / (float) lifetime));
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
