// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.network.ManaSyncPacket;

/** Last known values and capacities of the local player's mana, mirrored from {@link ManaSyncPacket}. */
public final class ClientManaState {
    private static final int[] VALUES = new int[4];
    private static final int[] CAPACITIES = new int[4];

    private static ManaSyncPacket snapshot;

    public static ManaSyncPacket snapshot() {
        return snapshot;
    }

    private ClientManaState() {
    }

    public static void update(final ManaSyncPacket packet) {
        snapshot = packet;
        VALUES[0] = packet.mana1();
        VALUES[1] = packet.mana2();
        VALUES[2] = packet.mana3();
        VALUES[3] = packet.mana4();
        CAPACITIES[0] = packet.max1();
        CAPACITIES[1] = packet.max2();
        CAPACITIES[2] = packet.max3();
        CAPACITIES[3] = packet.max4();
    }

    public static int[] values() {
        return VALUES;
    }

    public static int[] capacities() {
        return CAPACITIES;
    }

    /** Called when leaving a world so stale numbers are not shown on the next one. */
    public static void clear() {
        snapshot = null;
        for (int i = 0; i < VALUES.length; i++) {
            VALUES[i] = 0;
            CAPACITIES[i] = 0;
        }
    }
}
