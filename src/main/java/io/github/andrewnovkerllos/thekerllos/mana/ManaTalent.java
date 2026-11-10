// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

/** The affinity a player ends up with after using the primal badge. */
public enum ManaTalent {
    NONE(0, "无", 0xFFFFFF),
    SOURCE(1, "本源", 0xFF22E2A2),
    VOID(2, "虚无", 0xFF000080),
    CONSTRUCT(3, "衍构", 0xFFE33D3D);

    private final int id;
    private final String displayName;
    private final int color;

    ManaTalent(final int id, final String displayName, final int color) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
    }

    public int id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public int color() {
        return color;
    }

    public Component coloredName() {
        return Component.literal(displayName)
                .withStyle(style -> style.withColor(TextColor.fromRgb(color)).withBold(true));
    }

    public static ManaTalent byId(final int id) {
        for (final ManaTalent talent : values()) {
            if (talent.id == id) {
                return talent;
            }
        }
        return NONE;
    }

    /** Talent 1/2/3 map to the same order as mana1/mana2/mana3. */
    public static ManaTalent byAttribute(final ManaAttribute attribute) {
        return switch (attribute) {
            case MANA1 -> SOURCE;
            case MANA2 -> VOID;
            case MANA3 -> CONSTRUCT;
            default -> NONE;
        };
    }
}
