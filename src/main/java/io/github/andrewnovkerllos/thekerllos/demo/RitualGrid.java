// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

/** LDLib2 与 JEI 共用布局，坐标相对于仪式台面板左上角。 */
public final class RitualGrid {
    /** 7×7 网格里每一行有槽的列号（0..6），其余位置留空。 */
    private static final int[][] SLOT_ROWS = {
            {3},
            {1, 5},
            {2, 3, 4},
            {0, 2, 3, 4, 6},
            {2, 3, 4},
            {1, 5},
            {3}
    };
    private static final int[][] SOURCE_ROWS = {
            {1, 2, 3}, {0, 1, 2, 3, 4}, {0, 1, 2, 3, 4}, {0, 1, 2, 3, 4}, {1, 2, 3}
    };
    public static final int STEP_X = 20;
    private static final RitualGrid SOURCE = new RitualGrid(SOURCE_ROWS, 39, 20, 20);
    private static final RitualGrid VOID = new RitualGrid(SLOT_ROWS, 19, 5, 19);
    private final int[][] rows;
    private final int x, y, stepY;

    private RitualGrid(int[][] rows, int x, int y, int stepY) {
        this.rows = rows;
        this.x = x;
        this.y = y;
        this.stepY = stepY;
    }

    public static RitualGrid of(boolean source) { return source ? SOURCE : VOID; }
    public int columns() { return rows.length; }
    public int x() { return x; }
    public int y() { return y; }
    public int stepY() { return stepY; }

    public boolean inner(int row, int column) {
        int center = columns() / 2;
        return Math.abs(row - center) <= 1 && Math.abs(column - center) <= 1;
    }

    public boolean hasSlot(int row, int column) {
        for (int candidate : rows[row]) if (candidate == column) return true;
        return false;
    }
}
