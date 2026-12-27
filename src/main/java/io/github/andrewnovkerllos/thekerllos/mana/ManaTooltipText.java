// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.item.HeartOfAncientPlantsItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the four tooltip lines for an item's mana. Kept common-side so it can be unit tested
 * without a client; the tooltip event handler is client-only.
 */
public final class ManaTooltipText {
    /** Jade green, navy blue, red and white, matching the four attributes in order. */
    private static final int[] COLORS = {0x22E2A2, 0x000080, 0xE33D3D, 0xFFFFFF};
    /** Highlight shimmer peaks used by animated mana tooltip text. */
    private static final int[] SHIMMER_COLORS = {0xB8FFF0, 0x5E6FC9, 0xFFA2A2, 0xB8E2FF};
    private static final long SHIMMER_PERIOD_MS = 2600L;

    private ManaTooltipText() {
    }

    /** 判断物品是否属于应启用魔力值动态流光边框的武器类别。 */
    public static boolean isManaFrameWeapon(final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        final Item item = stack.getItem();
        return item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof TridentItem
                || item instanceof ProjectileWeaponItem
                || item instanceof HeartOfAncientPlantsItem
                || item instanceof io.github.andrewnovkerllos.thekerllos.item.UsurperItem;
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

    /**
     * 按毫秒时间戳生成逐字符流光渐变的动态魔力值文本行。
     * 纯标准 Component 渲染，兼容原版与 Modern UI，且保留加粗与属性主色契约。
     */
    public static List<Component> buildAnimatedLines(final CompoundTag tag, final boolean showFourthState,
                                                     final long millis) {
        final var visible = visibleAttributes(tag, showFourthState);
        if (visible.isEmpty()) return List.of();
        final double phase = (Math.floorMod(millis, SHIMMER_PERIOD_MS)) / (double) SHIMMER_PERIOD_MS;
        final List<Component> lines = new ArrayList<>(visible.size());
        for (int row = 0; row < visible.size(); row++) {
            final ManaAttribute attribute = visible.get(row);
            final String text = attribute.displayName() + ":" + ManaStorage.get(tag, attribute);
            final int base = 0xFF000000 | colorOf(attribute.ordinal());
            final int peak = 0xFF000000 | SHIMMER_COLORS[attribute.ordinal()];
            final MutableComponent line = Component.empty();
            final int length = text.length();
            for (int i = 0; i < length; i++) {
                final double pos = (i / (double) Math.max(1, length)) * 0.65 - phase + row * 0.14;
                final double wave = 0.5 + 0.5 * Math.cos(2.0 * Math.PI * pos);
                final float blend = (float) (wave * wave * wave * wave);
                final int rgb = FastColor.ARGB32.lerp(blend, base, peak) & 0xFFFFFF;
                final String glyph = String.valueOf(text.charAt(i));
                line.append(Component.literal(glyph)
                        .withStyle(style -> style.withColor(TextColor.fromRgb(rgb)).withBold(true)));
            }
            lines.add(line);
        }
        return lines;
    }

    /** 数值行和边框共用同一顺序与可见性，隐藏属性不参与色带分配。 */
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

    /**
     * 返回供悬浮窗只读展示的魔力标签：优先读取物品显式 {@code thekerllos:mana} 标签；
     * 对于无显式标签的普通本源结晶，在内存副本中补显固有本源（25 点），绝不写回物品 NBT，
     * 以同时保持纯净堆叠、显式归零防刷魔与守恒语义。
     */
    public static CompoundTag effectiveDisplayTag(final ItemStack stack) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        final CompoundTag explicit = stack.getTagElement(ManaStorage.TAG_KEY);
        if (explicit != null) {
            return explicit;
        }
        if (stack.is(io.github.andrewnovkerllos.thekerllos.TheKerllos.SOURCE_CRYSTAL.get())) {
            final int inherent = SourceCarrier.inherentSource(stack.getItem());
            if (inherent > 0) {
                final CompoundTag virtual = new CompoundTag();
                ManaStorage.set(virtual, ManaAttribute.MANA1, inherent);
                return virtual;
            }
        }
        return new CompoundTag();
    }
}
