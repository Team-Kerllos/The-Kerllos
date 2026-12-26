// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription.Polarity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 蚀刻台通用刻印池注册表（M2：8 正面 + 6 负面 + 4 正负交换，共 18 条通用刻印）。
 *
 * <p>各武器专属刻印由作者后续独立设计并按武器挂接，本注册表仅承载通用刻印池。</p>
 */
public final class EtchingRegistry {
    private static final Map<String, EtchingInscription> BY_ID = new LinkedHashMap<>();
    private static final Map<Polarity, List<EtchingInscription>> BY_POLARITY = new EnumMap<>(Polarity.class);

    static {
        for (Polarity p : Polarity.values()) {
            BY_POLARITY.put(p, new ArrayList<>());
        }
        // 正面刻印（金色 +）
        register(new EtchingInscription("keen_edge", Polarity.POSITIVE,
                0.08, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("swift_strike", Polarity.POSITIVE,
                0.0, 0.10, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("sturdy_frame", Polarity.POSITIVE,
                0.0, 0.0, 0.0, 0.20, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("mana_temperance", Polarity.POSITIVE,
                0.0, 0.0, -0.08, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("executioner", Polarity.POSITIVE,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.18, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("first_strike", Polarity.POSITIVE,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.22, 0.0, 0.0, 0.0));
        register(new EtchingInscription("last_stand", Polarity.POSITIVE,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.20, 0.0, 0.0));
        register(new EtchingInscription("victor_flow", Polarity.POSITIVE,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.02));

        // 负面刻印（银色 -）
        register(new EtchingInscription("dull_edge", Polarity.NEGATIVE,
                -0.10, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("heavy_burden", Polarity.NEGATIVE,
                0.0, -0.12, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("mana_turbulence", Polarity.NEGATIVE,
                0.0, 0.0, 0.20, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("brittle_grain", Polarity.NEGATIVE,
                0.0, 0.0, 0.0, -0.30, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("exposed_flaw", Polarity.NEGATIVE,
                0.0, 0.0, 0.0, 0.0, 0.10, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("fatigue_drain", Polarity.NEGATIVE,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -0.12, 0.0));

        // 正负交换刻印（淡蓝色 %）
        register(new EtchingInscription("overload_surge", Polarity.TRADEOFF,
                0.22, 0.0, 0.35, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("reckless_fury", Polarity.TRADEOFF,
                0.0, 0.22, 0.0, 0.0, 0.12, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("blood_barter", Polarity.TRADEOFF,
                -0.08, 0.0, -0.22, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        register(new EtchingInscription("razor_glass", Polarity.TRADEOFF,
                0.20, 0.0, 0.0, -0.45, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        for (var entry : InscriptionPool.entries()) {
            for (int rank = 1; rank <= 5; rank++) {
                String id = InscriptionPool.ranked(entry.id(), rank);
                BY_ID.put(id, new EtchingInscription(id, entry.polarity(), 0,0,0,0,0,0,0,0,0,0));
            }
            register(new EtchingInscription(entry.id(), entry.polarity(), 0,0,0,0,0,0,0,0,0,0));
        }
    }

    private EtchingRegistry() {
    }

    private static void register(final EtchingInscription inscription) {
        BY_ID.put(inscription.id(), inscription);
        BY_POLARITY.get(inscription.polarity()).add(inscription);
    }

    @Nullable
    public static EtchingInscription get(final String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static List<EtchingInscription> all() {
        return BY_ID.values().stream().filter(ins -> ins.id().indexOf('@') < 0).toList();
    }

    public static List<EtchingInscription> byPolarity(final Polarity polarity) {
        return Collections.unmodifiableList(BY_POLARITY.getOrDefault(polarity, List.of()));
    }
}
