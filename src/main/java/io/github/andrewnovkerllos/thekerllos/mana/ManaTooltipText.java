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
        final var visible = visibleAttributes(tag, showFourthState);
        if (visible.isEmpty()) return List.of();
        final List<Component> lines = new ArrayList<>(visible.size());
        for (final ManaAttribute attribute : visible) {
            final int value = ManaStorage.get(tag, attribute);
            final int color = colorOf(attribute.ordinal());
            lines.add(Component.literal(attribute.displayName() + ":" + value)
                    .withStyle(style -> style.withColor(TextColor.fromRgb(color)).withBold(true)));
        }
        return lines;
    }

    /** 数值行和图标共用同一顺序与可见性。隐藏属性不占宽度，也不进入组件快照。 */
    public static List<ManaAttribute> visibleAttributes(final CompoundTag tag, final boolean showFourthState) {
        if (tag.isEmpty()) return List.of();
        final List<ManaAttribute> visible = new ArrayList<>(COLORS.length);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if ((attribute != ManaAttribute.MANA4 || showFourthState) && ManaStorage.get(tag, attribute) > 0) {
                visible.add(attribute);
            }
        }
        return List.copyOf(visible);
    }

    /** Ordered colours, exposed for tests that assert the visual contract. */
    public static int colorOf(final int index) {
        return COLORS[index];
    }
}
