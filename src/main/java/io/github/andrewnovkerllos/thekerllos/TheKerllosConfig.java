// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Server-visible tuning for the mana system. Player and item pools are configured separately so a
 * pack author can cap items without touching the player pool (or leave items uncapped, the default).
 */
public final class TheKerllosConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue MODIFY_PERMISSION = BUILDER
            .comment("Permission level required for /mana commands that change values (0-4).")
            .defineInRange("modifyPermissionLevel", 2, 0, 4);

    public static final ForgeConfigSpec.IntValue VIEW_PERMISSION = BUILDER
            .comment("Permission level required to read values with /mana.")
            .defineInRange("viewPermissionLevel", 0, 0, 4);

    public static final ForgeConfigSpec.IntValue PLAYER_MANA_MIN = BUILDER
            .comment("Lowest value a single player mana attribute may hold.")
            .defineInRange("playerMin", 0, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue PLAYER_MANA_MAX = BUILDER
            .comment("Upper bound for the SUM of a player's four mana attributes.")
            .defineInRange("playerMax", 1000, 1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MIN = BUILDER
            .comment("Lowest value a single item mana attribute may hold.")
            .defineInRange("itemMin", 0, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MAX = BUILDER
            .comment("Upper bound for the SUM of an item's four mana attributes.",
                    "Negative means uncapped (the default).")
            .defineInRange("itemMax", -1, -1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private TheKerllosConfig() {
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC, "thekerllos-mana.toml");
    }
}
