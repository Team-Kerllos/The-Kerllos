// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局配置：Mana 上限、取值范围与指令权限。
 * 玩家与物品的上限分开配置，方便整合包只限制物品而不动玩家池（物品默认无上限）。
 */
public final class TheKerllosConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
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
            .comment("玩家四项 Mana 之「总和」的上限（默认 20000）。",
                    "基础上限与穿戴装备固定上限之和不能超过这个值，溢出部分直接抹除。")
            .defineInRange("playerMax", 20000, 1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MIN = BUILDER
            .comment("物品单个 Mana 变量允许的最小值。")
            .defineInRange("itemMin", 0, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_MAX = BUILDER
            .comment("物品四项 Mana 之「总和」的上限。",
                    "负数表示无上限（默认 -1），改成 0 或正数即可限制物品。")
            .defineInRange("itemMax", -1, -1, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.BooleanValue EQUIPMENT_MANA_COST_ENABLED = BUILDER
            .comment("是否启用装备主动技能的魔力消耗（默认 true）。")
            .define("equipmentManaCostEnabled", true);

    public static final ForgeConfigSpec.DoubleValue EQUIPMENT_MANA_COST_MULTIPLIER = BUILDER
            .comment("装备技能魔力消耗的全局倍率（默认 1.0；设为 0 表示免耗）。")
            .defineInRange("equipmentManaCostMultiplier", 1.0d, 0.0d, 10.0d);

    public static final ForgeConfigSpec.DoubleValue TALENT_AFFINITY_DISCOUNT = BUILDER
            .comment("装备与玩家天赋同系时的魔力消耗减免比例（默认 0.2，即八折）。")
            .defineInRange("talentAffinityDiscount", 0.2d, 0.0d, 0.9d);

    public static final ForgeConfigSpec.IntValue ITEM_MANA_COST_HALF_SATURATION = BUILDER
            .comment("物品自身同系魔力降低蓝耗曲线的半饱和点（默认 1000）。")
            .defineInRange("itemManaCostHalfSaturation", 1000, 1, 1_000_000);

    public static final ForgeConfigSpec.DoubleValue ITEM_MANA_COST_MAX_DISCOUNT = BUILDER
            .comment("物品自身同系魔力可提供的最大蓝耗减免比例（默认 0.3，即最多省三成）。")
            .defineInRange("itemManaCostMaxDiscount", 0.3d, 0.0d, 0.9d);

    public static final ForgeConfigSpec.IntValue MANA_RECOVERY_BASE = BUILDER
            .comment("每次自然恢复时，有效上限大于 0 的各属性固定保底恢复点数（默认 1）。")
            .defineInRange("manaRecoveryBase", 1, 0, 10000);

    public static final ForgeConfigSpec.DoubleValue MANA_RECOVERY_PERCENT = BUILDER
            .comment("每次自然恢复时，按各属性有效上限附加的恢复比例（默认 0.0025，即 0.25%）。")
            .defineInRange("manaRecoveryPercent", 0.0025d, 0.0d, 1.0d);

    /** 客户端 HUD 配置：只影响本地显示，不会发给服务器。 */
    private static final ForgeConfigSpec.Builder CLIENT_BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue HUD_X_OFFSET = CLIENT_BUILDER
            .comment("魔力 HUD 相对默认位置（快捷栏正右方、与快捷栏垂直居中）的水平偏移，单位 GUI 像素，正数向右。")
            .defineInRange("hudXOffset", 0, -2000, 2000);

    public static final ForgeConfigSpec.IntValue HUD_Y_OFFSET = CLIENT_BUILDER
            .comment("魔力 HUD 相对默认位置（快捷栏正右方、与快捷栏垂直居中）的垂直偏移，单位 GUI 像素，正数向下。")
            .defineInRange("hudYOffset", 0, -2000, 2000);

    public static final ForgeConfigSpec.BooleanValue HEAD_PIGMEE_SPIN = CLIENT_BUILDER
            .comment("佩戴在头顶的猪咪是否持续原地旋转（猪蜻蜓效果，默认 false），也可在游戏中按快捷键切换。")
            .define("headPigmeeSpin", false);

    private static boolean fallbackHeadPigmeeSpin = false;

    public static final ForgeConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private TheKerllosConfig() {
    }

    public static boolean headPigmeeSpin() {
        return CLIENT_SPEC.isLoaded() ? HEAD_PIGMEE_SPIN.get() : fallbackHeadPigmeeSpin;
    }

    public static boolean toggleHeadPigmeeSpin() {
        final boolean next = !headPigmeeSpin();
        fallbackHeadPigmeeSpin = next;
        if (CLIENT_SPEC.isLoaded()) {
            HEAD_PIGMEE_SPIN.set(next);
            CLIENT_SPEC.save();
        }
        return next;
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC, "thekerllos.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, "thekerllos-client.toml");
        // Cross-field audit once the common spec has actually loaded (values are only final then).
        FMLJavaModLoadingContext.get().getModEventBus().addListener(TheKerllosConfig::onCommonConfigLoaded);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(TheKerllosConfig::onCommonConfigReloaded);
    }

    /**
     * Pure cross-field audit of the mana bounds: a min above its max makes {@code ManaStorage.reject}
     * refuse every write, silently soft-locking mana. Returns a human readable problem per violation.
     */
    public static List<String> auditBounds(final int playerMin, final int playerMax,
                                           final int itemMin, final int itemMax) {
        final List<String> problems = new ArrayList<>();
        if (4L * playerMin > playerMax) {
            problems.add("4 * playerMin (" + (4L * playerMin) + ") 高于 playerMax (" + playerMax
                    + ")，四项均达下限即超出总上限");
        }
        if (itemMax >= 0 && 4L * itemMin > itemMax) {
            problems.add("4 * itemMin (" + (4L * itemMin) + ") 高于 itemMax (" + itemMax
                    + ")，四项均达下限即超出总上限");
        }
        return problems;
    }

    private static void warnIfBoundsInconsistent() {
        for (final String problem : auditBounds(PLAYER_MANA_MIN.get(), PLAYER_MANA_MAX.get(),
                ITEM_MANA_MIN.get(), ITEM_MANA_MAX.get())) {
            LOGGER.warn("[The Kerllos] 配置范围冲突：" + problem);
        }
    }

    private static void onCommonConfigLoaded(final ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) {
            warnIfBoundsInconsistent();
        }
    }

    private static void onCommonConfigReloaded(final ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            warnIfBoundsInconsistent();
        }
    }
}
