// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainSyncPacket;
import io.github.andrewnovkerllos.thekerllos.network.CurseSmokePacket;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class DomainPacketGameTests {
    private DomainPacketGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void domainPacketSuite(final GameTestHelper helper) {
        checkDomainPacketRoundTripsIncludingCancellation(helper);
        checkCurseSmokePacketRoundTripsIncludingRemoval(helper);
        checkDomainWallParticleIsRegistered(helper);
        helper.succeed();
    }

    private static void checkDomainPacketRoundTripsIncludingCancellation(final GameTestHelper helper) {
        final UUID id = UUID.fromString("3b68145b-261c-494b-9f25-76726564e384");
        final DomainSyncPacket active = new DomainSyncPacket(id, new ResourceLocation("minecraft", "the_nether"),
                new Vec3(-123.25, 64.5, 987.75), (1L << 40) + 123, 300, 20.0f, 4.0f, 40);
        final DomainSyncPacket cancelled = new DomainSyncPacket(id, active.dimension(), active.center(),
                active.startTime(), 0, active.radius(), active.height(), active.expandTicks());
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            // Two adjacent messages also catch incomplete reads/extra writes, not only value loss.
            DomainSyncPacket.encode(active, buffer);
            DomainSyncPacket.encode(cancelled, buffer);
            assertPacket(helper, active, DomainSyncPacket.decode(buffer));
            assertPacket(helper, cancelled, DomainSyncPacket.decode(buffer));
            helper.assertFalse(buffer.isReadable(), "Decoder must consume exactly both encoded packets");
        } finally {
            buffer.release();
        }
    }

    private static void checkCurseSmokePacketRoundTripsIncludingRemoval(final GameTestHelper helper) {
        final UUID targetUuid = UUID.fromString("97584880-986f-43ec-9956-6ec12b277bb3");
        final CurseSmokePacket marked = new CurseSmokePacket(targetUuid, 32167,
                new ResourceLocation("minecraft", "the_nether"), (1L << 40) + 300);
        final CurseSmokePacket removed = new CurseSmokePacket(targetUuid, marked.entityId(), marked.dimension(), 0);
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            CurseSmokePacket.encode(marked, buffer);
            CurseSmokePacket.encode(removed, buffer);
            assertSmokePacket(helper, marked, CurseSmokePacket.decode(buffer));
            assertSmokePacket(helper, removed, CurseSmokePacket.decode(buffer));
            helper.assertFalse(buffer.isReadable(), "Smoke decoder must consume exactly both messages");
        } finally {
            buffer.release();
        }
    }

    private static void assertSmokePacket(final GameTestHelper helper, final CurseSmokePacket expected,
                                          final CurseSmokePacket actual) {
        helper.assertTrue(expected.targetUuid().equals(actual.targetUuid()), "Smoke target UUID must round-trip");
        helper.assertTrue(expected.entityId() == actual.entityId(), "Smoke entity ID must round-trip");
        helper.assertTrue(expected.dimension().equals(actual.dimension()), "Smoke dimension must round-trip");
        helper.assertTrue(expected.expiresAt() == actual.expiresAt(), "Smoke expiry/removal zero must round-trip");
    }

    private static void assertPacket(final GameTestHelper helper, final DomainSyncPacket expected,
                                     final DomainSyncPacket actual) {
        helper.assertTrue(expected.id().equals(actual.id()), "Domain UUID must round-trip");
        helper.assertTrue(expected.dimension().equals(actual.dimension()), "Dimension must round-trip");
        helper.assertTrue(expected.center().equals(actual.center()), "Fractional/negative center must round-trip");
        helper.assertTrue(expected.startTime() == actual.startTime(), "64-bit start time must round-trip");
        helper.assertTrue(expected.duration() == actual.duration(), "Duration/cancellation zero must round-trip");
        helper.assertTrue(expected.radius() == actual.radius(), "Radius must round-trip");
        helper.assertTrue(expected.height() == actual.height(), "Height must round-trip");
        helper.assertTrue(expected.expandTicks() == actual.expandTicks(), "Expansion ticks must round-trip");
    }

    private static void checkDomainWallParticleIsRegistered(final GameTestHelper helper) {
        final ResourceLocation id = new ResourceLocation(TheKerllos.MODID, "domain_wall");
        helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES.containsKey(id),
                "thekerllos:domain_wall particle type must be registered");
        helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES.getValue(id)
                        instanceof net.minecraft.core.particles.SimpleParticleType,
                "thekerllos:domain_wall must be a SimpleParticleType");
    }
}
