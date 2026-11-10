// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Server to client snapshot of the player's own four mana values and their per-attribute capacities.
 * The HUD draws the capacity as the full bar and the missing part as a pale tint.
 */
public record ManaSyncPacket(int mana1, int mana2, int mana3, int mana4,
                             int max1, int max2, int max3, int max4) {
    public static void encode(final ManaSyncPacket packet, final FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.mana1);
        buffer.writeVarInt(packet.mana2);
        buffer.writeVarInt(packet.mana3);
        buffer.writeVarInt(packet.mana4);
        buffer.writeVarInt(packet.max1);
        buffer.writeVarInt(packet.max2);
        buffer.writeVarInt(packet.max3);
        buffer.writeVarInt(packet.max4);
    }

    public static ManaSyncPacket decode(final FriendlyByteBuf buffer) {
        return new ManaSyncPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt());
    }
}
