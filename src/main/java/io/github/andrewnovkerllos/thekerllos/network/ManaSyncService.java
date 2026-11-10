// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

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
    private static final Map<UUID, Long> LAST_SENT = new HashMap<>();

    private ManaSyncService() {
    }

    public static void tick(final MinecraftServer server) {
        if (server.getTickCount() % SYNC_INTERVAL != 0) {
            return;
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendIfChanged(player);
        }
    }

    /** Unconditional push, used on login, respawn and dimension changes. */
    public static void send(final ServerPlayer player) {
        final int[] values = snapshot(player, false);
        final int[] caps = snapshot(player, true);
        DomainNetwork.send(player, new ManaSyncPacket(values[0], values[1], values[2], values[3],
                caps[0], caps[1], caps[2], caps[3]));
        LAST_SENT.put(player.getUUID(), key(values, caps));
    }

    public static void sendIfChanged(final ServerPlayer player) {
        final int[] values = snapshot(player, false);
        final int[] caps = snapshot(player, true);
        final long current = key(values, caps);
        final Long previous = LAST_SENT.get(player.getUUID());
        if (previous == null || previous != current) {
            send(player);
        }
    }

    public static void forget(final UUID playerId) {
        LAST_SENT.remove(playerId);
    }

    /** Reads either the current pool or the capacity pool, in attribute order. */
    private static int[] snapshot(final Player player, final boolean capacity) {
        // Both sides are read-only peeks: a snapshot must never create (and dirty) persistent
        // tags for players who have never touched mana.
        final CompoundTag tag = capacity ? ManaStorage.peekPlayerMaxTag(player) : ManaStorage.peekPlayerTag(player);
        final int[] values = new int[ManaAttribute.values().length];
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            values[attribute.ordinal()] = Math.max(0, ManaStorage.get(tag, attribute));
        }
        return values;
    }

    private static long key(final int[] values, final int[] caps) {
        long hash = 17;
        for (final int value : values) {
            hash = hash * 31L + value;
        }
        for (final int cap : caps) {
            hash = hash * 31L + cap;
        }
        return hash;
    }
}
