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
    private static final int[] COLORS = {0x22E2A2, 0x000080, 0xE33D3D, 0xFFFFFF};

    private ManaTooltipText() {
    }

    /** Empty when the stack carries no mana, so ordinary items stay clean. */
    public static List<Component> buildLines(final CompoundTag tag) {
        return buildLines(tag, true);
    }

    /** Builds tooltip lines, hiding the fourth attribute when the viewer has not unlocked it. */
    public static List<Component> buildLines(final CompoundTag tag, final boolean showFourthState) {
        final List<Component> lines = new ArrayList<>(ManaAttribute.values().length);
        if (tag.isEmpty() || ManaStorage.total(tag) <= 0L) {
            return lines;
        }
        final ManaAttribute[] attributes = ManaAttribute.values();
        for (int i = 0; i < attributes.length; i++) {
            if (!showFourthState && attributes[i] == ManaAttribute.MANA4) {
                continue;
            }
            final int value = ManaStorage.get(tag, attributes[i]);
            // 只列出物品实际含有的魔力：没有对应魔力的属性不显示该行。
            if (value <= 0) {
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
