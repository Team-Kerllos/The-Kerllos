// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** One bounded visual description. Duration zero cancels a capacity-evicted domain. */
public record DomainSyncPacket(UUID id, ResourceLocation dimension, Vec3 center, long startTime,
                               int duration, float radius, float height, int expandTicks) {
    public static void encode(final DomainSyncPacket packet, final FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.id);
        buffer.writeResourceLocation(packet.dimension);
        buffer.writeDouble(packet.center.x);
        buffer.writeDouble(packet.center.y);
        buffer.writeDouble(packet.center.z);
        buffer.writeLong(packet.startTime);
        buffer.writeVarInt(packet.duration);
        buffer.writeFloat(packet.radius);
        buffer.writeFloat(packet.height);
        buffer.writeVarInt(packet.expandTicks);
    }

    public static DomainSyncPacket decode(final FriendlyByteBuf buffer) {
        return new DomainSyncPacket(buffer.readUUID(), buffer.readResourceLocation(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readLong(), buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(), buffer.readVarInt());
    }
}
