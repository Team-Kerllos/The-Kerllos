// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 全局配置：Mana 上限、取值范围与指令权限。
 * 玩家与物品的上限分开配置，方便整合包只限制物品而不动玩家池（物品默认无上限）。
 */
public final class TheKerllosConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue MODIFY_PERMISSION = BUILDER
            .comment("修改数值所需的权限等级（0-4）。",
                    "0 = 任何人可改，2 = 需要 OP（默认），4 = 仅最高权限。")
            .defineInRange("modifyPermissionLevel", 2, 0, 4);

    public static final ForgeConfigSpec.IntValue VIEW_PERMISSION = BUILDER
            .comment("查看数值所需的权限等级（0-4）。默认 0，普通玩家也能查看自己的 Mana。")
            .defineInRange("viewPermissionLevel", 0, 0, 4);

    public static final ForgeConfigSpec.IntValue PLAYER_MANA_MIN = BUILDER
            .comment("玩家单个 Mana 变量允许的最小值。")
            .defineInRange("playerMin", 0, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue PLAYER_MANA_MAX = BUILDER
            .comment("玩家四项 Mana 之「总和」的上限（默认 1000）。",
                    "单项可以很高，但四项加起来不能超过这个值。")
            .defineInRange("playerMax", 1000, 1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MIN = BUILDER
            .comment("物品单个 Mana 变量允许的最小值。")
            .defineInRange("itemMin", 0, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MAX = BUILDER
            .comment("物品四项 Mana 之「总和」的上限。",
                    "负数表示无上限（默认 -1），改成 0 或正数即可限制物品。")
            .defineInRange("itemMax", -1, -1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private TheKerllosConfig() {
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC, "thekerllos.toml");
    }
}
