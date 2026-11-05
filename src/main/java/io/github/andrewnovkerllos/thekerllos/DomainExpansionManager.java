// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Server-side manager for Heart of Ancient Plants domains. Each domain expands
 * its particle ring from the center to the full radius, then keeps the ring
 * slowly revolving along the boundary at about four blocks of particle height
 * until the domain expires. Green firework-styled particles on a wider ring.
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DomainExpansionManager {
    private DomainExpansionManager() {
    }

    private static final List<ActiveDomain> ACTIVE_DOMAINS = new ArrayList<>();

    /** Ticks for the ring to reach the full radius (40 ticks = 2 s). */
    private static final int EXPAND_TICKS = 40;
    /** Total domain lifetime (300 ticks = 15 s, matching the item cooldown). */
    private static final int DOMAIN_DURATION_TICKS = 300;
    /** Particle sample points sent per tick (denser ring on the 20-block radius). */
    private static final int RING_POINTS_PER_TICK = 32;
    /** Global ring rotation per tick once expanded (slow boundary revolution). */
    private static final float BOUNDARY_ROTATION_PER_TICK = 0.02f;
    /** Particle column height above the center's ground level. */
    private static final double PARTICLE_HEIGHT = 4.0d;
    /** Bright green spark color for the firework-styled particles. */
    private static final Vector3f GREEN_SPARK = new Vector3f(0.25f, 0.9f, 0.4f);
    private static final ParticleOptions GREEN_DUST = new DustParticleOptions(GREEN_SPARK, 1.0f);

    /** Starts a new domain expansion at the given center. */
    public static void start(final ServerLevel level, final Vec3 center) {
        ACTIVE_DOMAINS.add(new ActiveDomain(level, center));
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE_DOMAINS.isEmpty()) {
            return;
        }
        final Iterator<ActiveDomain> iterator = ACTIVE_DOMAINS.iterator();
        while (iterator.hasNext()) {
            final ActiveDomain domain = iterator.next();
            domain.tick++;
            if (domain.tick > DOMAIN_DURATION_TICKS) {
                iterator.remove();
                continue;
            }
            renderRing(domain);
        }
    }

    private static void renderRing(final ActiveDomain domain) {
        final double radius = domain.tick <= EXPAND_TICKS
                ? 20.0d * domain.tick / (double) EXPAND_TICKS
                : 20.0d;
        final double baseAngle = domain.tick * BOUNDARY_ROTATION_PER_TICK;
        for (int i = 0; i < RING_POINTS_PER_TICK; i++) {
            final double angle = baseAngle + i * (Math.PI * 2.0d / RING_POINTS_PER_TICK);
            final double x = domain.center.x + Math.cos(angle) * radius;
            final double z = domain.center.z + Math.sin(angle) * radius;
            final double y = domain.center.y + Math.random() * PARTICLE_HEIGHT;
            // Main ring: colorable green sparks (dust). Every fourth point is a
            // firework spark for the rocket-flash feel.
            final ParticleOptions particle = (i % 4 == 0)
                    ? ParticleTypes.FIREWORK
                    : GREEN_DUST;
            try {
                domain.level.sendParticles(particle, x, y, z, 1, 0.0d, 0.0d, 0.0d, 0.0d);
            } catch (final Exception ignored) {
                // Level unloaded mid-domain; the timeout above removes it anyway.
            }
        }
    }

    /** One active domain instance. */
    private static final class ActiveDomain {
        final ServerLevel level;
        final Vec3 center;
        int tick;

        ActiveDomain(final ServerLevel level, final Vec3 center) {
            this.level = level;
            this.center = center;
        }
    }
}
