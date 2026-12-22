// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService.CostRules;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server to client snapshot of the player's own four mana values and their per-attribute capacities.
 * The HUD draws the capacity as the full bar and the missing part as a pale tint.
 */
public record ManaSyncPacket(int mana1, int mana2, int mana3, int mana4,
                             int max1, int max2, int max3, int max4, CostRules costs, long balanceUntil) {
    public static void encode(final ManaSyncPacket packet, final FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.mana1);
        buffer.writeVarInt(packet.mana2);
        buffer.writeVarInt(packet.mana3);
        buffer.writeVarInt(packet.mana4);
        buffer.writeVarInt(packet.max1);
        buffer.writeVarInt(packet.max2);
        buffer.writeVarInt(packet.max3);
        buffer.writeVarInt(packet.max4);
        buffer.writeDouble(packet.costs.multiplier());
        buffer.writeVarInt(packet.costs.talent().id());
        buffer.writeDouble(packet.costs.affinity());
        buffer.writeDouble(packet.costs.maximum());
        buffer.writeVarInt(packet.costs.half());
        buffer.writeVarLong(packet.balanceUntil);
    }

    public static ManaSyncPacket decode(final FriendlyByteBuf buffer) {
        return new ManaSyncPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), new CostRules(buffer.readDouble(), ManaTalent.byId(buffer.readVarInt()),
                        buffer.readDouble(), buffer.readDouble(), buffer.readVarInt()), buffer.readVarLong());
    }
}
