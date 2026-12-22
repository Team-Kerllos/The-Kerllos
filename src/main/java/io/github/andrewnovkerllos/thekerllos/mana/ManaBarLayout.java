// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

/**
 * 魔力 HUD 纯读条排布计算（与渲染框架解耦，便于服务端 GameTest 校验）。
 *
 * <p>排布规则：所有已拥有魔力的色段从左侧起严格紧贴排布（段间零缝隙），
 * 全部已消耗的魔力空缺统一聚合在右侧单侧。</p>
 */
public final class ManaBarLayout {
    public record Segment(int attributeIndex, int start, int width) {
        public int end() {
            return start + width;
        }
    }

    public record Result(Segment[] filled, Segment[] missing, int filledEnd, int totalWidth) {
    }

    private ManaBarLayout() {
    }

    /**
     * 按可见属性数 {@code count} 与总像素宽 {@code barWidth} 计算紧贴的实心色段与右侧空缺段。
     */
    public static Result compute(final int[] values, final int[] capacities,
                                 final int count, final int barWidth) {
        final int safeCount = Math.max(0, Math.min(count, Math.min(values.length, capacities.length)));
        final int safeWidth = Math.max(0, barWidth);
        final Segment[] filled = new Segment[safeCount];
        final Segment[] missing = new Segment[safeCount];
        if (safeCount == 0 || safeWidth == 0) {
            return new Result(filled, missing, 0, safeWidth);
        }

        final int[] clampedCap = new int[safeCount];
        final int[] clampedVal = new int[safeCount];
        long totalCapacity = 0L;
        for (int i = 0; i < safeCount; i++) {
            clampedCap[i] = Math.max(0, capacities[i]);
            clampedVal[i] = Math.min(clampedCap[i], Math.max(0, values[i]));
            totalCapacity += clampedCap[i];
        }
        if (totalCapacity <= 0L) {
            for (int i = 0; i < safeCount; i++) {
                filled[i] = new Segment(i, 0, 0);
                missing[i] = new Segment(i, 0, 0);
            }
            return new Result(filled, missing, 0, safeWidth);
        }

        // 第一段（左侧）：全部实心魔力色段按属性顺序紧贴排布，段间绝无空隙。
        int previous = 0;
        long cumulative = 0L;
        for (int i = 0; i < safeCount; i++) {
            cumulative += clampedVal[i];
            final int end = (int) Math.round(safeWidth * (cumulative / (double) totalCapacity));
            final int width = Math.max(0, end - previous);
            filled[i] = new Segment(i, previous, width);
            previous += width;
        }
        final int filledEnd = previous;

        // 第二段（右侧单侧）：全部缺失魔力紧接在 filledEnd 右侧排布，总宽度精确抵至 safeWidth。
        for (int i = 0; i < safeCount; i++) {
            cumulative += (clampedCap[i] - clampedVal[i]);
            final int end = (int) Math.round(safeWidth * (cumulative / (double) totalCapacity));
            final int width = Math.max(0, end - previous);
            missing[i] = new Segment(i, previous, width);
            previous += width;
        }
        return new Result(filled, missing, filledEnd, safeWidth);
    }
}
