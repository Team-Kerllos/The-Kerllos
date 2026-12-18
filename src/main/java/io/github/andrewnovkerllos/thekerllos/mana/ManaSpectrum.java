// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.FastColor;

/** 可见魔力按数值占据环形色带。每个交界处向两侧等距过渡，保留小份额属性的纯色中心。 */
public final class ManaSpectrum {
    private final int[] colors;
    private final double[] ends;

    private ManaSpectrum(int size) {
        colors = new int[size];
        ends = new double[size];
    }

    public static ManaSpectrum from(CompoundTag tag, boolean known) {
        var visible = ManaTooltipText.visibleAttributes(tag, known);
        var spectrum = new ManaSpectrum(visible.size());
        long total = 0;
        for (int i = 0; i < visible.size(); i++) {
            var attribute = visible.get(i);
            total += ManaStorage.get(tag, attribute);
            spectrum.ends[i] = total;
            spectrum.colors[i] = 0xFF000000 | ManaTooltipText.colorOf(attribute.ordinal());
        }
        for (int i = 0; i < visible.size(); i++) spectrum.ends[i] /= total;
        return spectrum;
    }

    public boolean isEmpty() {
        return colors.length == 0;
    }

    private double span(int i) {
        return ends[i] - (i == 0 ? 0 : ends[i - 1]);
    }

    /** 按周长比例采样，允许相位跨越首尾。 */
    public int colorAt(double position) {
        if (isEmpty()) return 0;
        if (colors.length == 1) return colors[0];
        double t = position - Math.floor(position);
        int i = 0;
        while (i < ends.length - 1 && t >= ends[i]) i++;
        double left = t - (i == 0 ? 0 : ends[i - 1]);
        double right = ends[i] - t;
        int neighbor = left < right ? (i + colors.length - 1) % colors.length : (i + 1) % colors.length;
        double blend = Math.min(0.06, 0.35 * Math.min(span(i), span(neighbor)));
        double distance = Math.min(left, right);
        if (distance >= blend) return colors[i];
        return FastColor.ARGB32.lerp((float) (0.5 * (1 - distance / blend)), colors[i], colors[neighbor]);
    }
}
