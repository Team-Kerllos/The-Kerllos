// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.network.ManaSyncPacket;

/** Last known values of the local player's mana, mirrored from {@link ManaSyncPacket}. */
public final class ClientManaState {
    private static final int[] VALUES = new int[4];
    private static int max = 1000;

    private ClientManaState() {
    }

    public static void update(final ManaSyncPacket packet) {
        VALUES[0] = packet.mana1();
        VALUES[1] = packet.mana2();
        VALUES[2] = packet.mana3();
        VALUES[3] = packet.mana4();
        max = Math.max(1, packet.max());
    }

    public static int[] values() {
        return VALUES;
    }

    public static int max() {
        return max;
    }

    /** Called when leaving a world so stale numbers are not shown on the next one. */
    public static void clear() {
        for (int i = 0; i < VALUES.length; i++) {
            VALUES[i] = 0;
        }
        max = 1000;
    }
}
