// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pushes the player's own mana and capacities to their client, several times per second.
 *
 * <p>Player persistent data is not part of the vanilla player sync, so the HUD cannot read it on
 * the client; this keeps a cached copy there instead.</p>
 */
public final class ManaSyncService {
    /** Sync interval in ticks: 2 ticks keeps the HUD close to real time at a small packet cost. */
    public static final int SYNC_INTERVAL = 2;
    private static final Map<UUID, ManaSyncPacket> LAST_SENT = new HashMap<>();

    private ManaSyncService() {
    }

    public static void tick(final MinecraftServer server) {
        if (server == null || server.getTickCount() % SYNC_INTERVAL != 0) {
            return;
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendIfChanged(player);
        }
    }

    /** Unconditional push, used on login, respawn and dimension changes. */
    public static void send(final ServerPlayer player) {
        final ManaSyncPacket packet = buildPacket(player);
        DomainNetwork.send(player, packet);
        LAST_SENT.put(player.getUUID(), packet);
    }

    public static void sendIfChanged(final ServerPlayer player) {
        final ManaSyncPacket current = buildPacket(player);
        final ManaSyncPacket previous = LAST_SENT.get(player.getUUID());
        if (!current.equals(previous)) {
            DomainNetwork.send(player, current);
            LAST_SENT.put(player.getUUID(), current);
        }
    }

    public static void forget(final UUID playerId) {
        LAST_SENT.remove(playerId);
    }

    public static void clear() {
        LAST_SENT.clear();
    }

    private static ManaSyncPacket buildPacket(final ServerPlayer player) {
        final boolean showFourth = FourthState.isKnown(player);
        final int[] values = snapshot(player, false, showFourth);
        final int[] caps = snapshot(player, true, showFourth);
        return new ManaSyncPacket(values[0], values[1], values[2], values[3],
                caps[0], caps[1], caps[2], caps[3], EquipmentManaService.rulesFor(player), DayNightCycleItem.balanceUntil(player));
    }

    /** Reads either the current pool or the effective capacity pool, masking MANA4 until unlocked. */
    private static int[] snapshot(final ServerPlayer player, final boolean capacity,
                                  final boolean showFourth) {
        // Both sides are read-only peeks: a snapshot must never create (and dirty) persistent
        // tags for players who have never touched mana.
        if (capacity) {
            final int[] effective = EquipmentManaBonusService.effectiveCapacities(player);
            if (!showFourth) {
                effective[ManaAttribute.MANA4.ordinal()] = 0;
            }
            return effective;
        }
        final CompoundTag tag = ManaStorage.peekPlayerTag(player);
        final int[] values = new int[ManaAttribute.values().length];
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (!showFourth && attribute == ManaAttribute.MANA4) {
                values[attribute.ordinal()] = 0;
            } else {
                values[attribute.ordinal()] = Math.max(0, ManaStorage.get(tag, attribute));
            }
        }
        return values;
    }
}
