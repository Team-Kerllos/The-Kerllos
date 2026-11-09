// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Client-only registration of the mods-list config button.
 *
 * <p>Kept in its own class with no client types in the method signature so the dedicated server
 * never resolves {@code Screen} while constructing the mod.</p>
 */
public final class ClientConfigScreens {
    private ClientConfigScreens() {
    }

    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, parent) -> new ManaHudConfigScreen(parent)));
    }
}
