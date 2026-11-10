// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the four tooltip lines for an item's mana. Kept common-side so it can be unit tested
 * without a client; the tooltip event handler is client-only.
 */
public final class ManaTooltipText {
    /** Jade green, navy blue, red and white, matching the four attributes in order. */
    private static final int[] COLORS = {0xFF22E2A2, 0xFF000080, 0xFFE33D3D, 0xFFFFFF};

    private ManaTooltipText() {
    }

    /** Empty when the stack carries no mana, so ordinary items stay clean. */
    public static List<Component> buildLines(final CompoundTag tag) {
        final List<Component> lines = new ArrayList<>(ManaAttribute.values().length);
        if (tag.isEmpty() || ManaStorage.total(tag) <= 0) {
            return lines;
        }
        final ManaAttribute[] attributes = ManaAttribute.values();
        for (int i = 0; i < attributes.length; i++) {
            final int value = ManaStorage.get(tag, attributes[i]);
            // The fourth state is rare: only mention it when the item actually carries some.
            if (attributes[i] == ManaAttribute.MANA4 && value <= 0) {
                continue;
            }
            final int color = COLORS[i];
            lines.add(Component.literal(attributes[i].displayName() + ":" + value)
                    .withStyle(style -> style.withColor(TextColor.fromRgb(color)).withBold(true)));
        }
        return lines;
    }

    /** Ordered colours, exposed for tests that assert the visual contract. */
    public static int colorOf(final int index) {
        return COLORS[index];
    }
}
