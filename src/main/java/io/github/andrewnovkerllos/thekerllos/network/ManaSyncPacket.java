// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import net.minecraft.network.FriendlyByteBuf;

/** Server to client snapshot of the player's own four mana values and the pool cap. */
public record ManaSyncPacket(int mana1, int mana2, int mana3, int mana4, int max) {
    public static void encode(final ManaSyncPacket packet, final FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.mana1);
        buffer.writeVarInt(packet.mana2);
        buffer.writeVarInt(packet.mana3);
        buffer.writeVarInt(packet.mana4);
        buffer.writeVarInt(packet.max);
    }

    public static ManaSyncPacket decode(final FriendlyByteBuf buffer) {
        return new ManaSyncPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt());
    }
}
