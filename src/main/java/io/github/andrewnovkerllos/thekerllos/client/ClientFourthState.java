// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.network.FourthStateSyncPacket;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端持有的「已知晓第四态」标记。JEI 隐藏与悬浮窗乱码都读这里，服务端只负责推送。
 */
public final class ClientFourthState {
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static boolean known;

    private ClientFourthState() {
    }

    public static boolean isKnown() {
        return known;
    }

    public static void update(final FourthStateSyncPacket packet) {
        if (known == packet.known()) {
            return;
        }
        known = packet.known();
        notifyListeners();
    }

    public static void addListener(final Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(final Runnable listener) {
        LISTENERS.remove(listener);
    }

    /** Logout keeps no player-specific knowledge; the next login syncs the real flag again. */
    public static void clear() {
        if (!known) {
            return;
        }
        known = false;
        // Notify too: switching servers must also flip derived UI state (e.g. JEI visibility),
        // otherwise a "known -> unknown" transition is silently swallowed.
        notifyListeners();
    }

    private static void notifyListeners() {
        // Copy first: a listener may attach/detach while we iterate.
        for (final Runnable listener : new ArrayList<>(LISTENERS)) {
            listener.run();
        }
    }
}
