// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Target-bound skill visual state. An expiry of zero removes the marker. */
public record CurseSmokePacket(UUID targetUuid, int entityId, ResourceLocation dimension, long expiresAt) {
    public static void encode(final CurseSmokePacket packet, final FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.targetUuid);
        buffer.writeVarInt(packet.entityId);
        buffer.writeResourceLocation(packet.dimension);
        buffer.writeLong(packet.expiresAt);
    }

    public static CurseSmokePacket decode(final FriendlyByteBuf buffer) {
        return new CurseSmokePacket(buffer.readUUID(), buffer.readVarInt(),
                buffer.readResourceLocation(), buffer.readLong());
    }
}
