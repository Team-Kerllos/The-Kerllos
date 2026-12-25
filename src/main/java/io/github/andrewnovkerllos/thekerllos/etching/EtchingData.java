// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 蚀刻台 M1 核心数据模型与纯算法校验。
 *
 * <p>职责：</p>
 * <ul>
 *     <li>将 4×4 棋盘候选（M1 为 1..99 占位数字）、已用蚀刻次数与已写入刻印持久化绑定到物品 NBT，防止取放/换台/重载刷盘。</li>
 *     <li>提供 O(1) 四邻域连通选路与撤销连通性检验（2~4 格，对角不连通）。</li>
 *     <li>按「选格越少代价越高」规则计算占位蚀刻代价（草方块 + 台内魔力）与刷新代价。</li>
 *     <li>提供服务端→客户端脱敏同步快照编解码，避免向客户端泄露未揭晓内容。</li>
 * </ul>
 */
public final class EtchingData {
    public static final String TAG_ROOT = "thekerllos:etching";
    public static final int SCHEMA_VERSION = 1;
    public static final int BOARD_SIZE = 16;
    public static final int MIN_SELECT = 2;
    public static final int MAX_SELECT = 4;
    public static final int PLACEHOLDER_MAX_ID = 99;

    /** 刷新 4×4 待选刻印代价（M1 占位）。 */
    public static final int REFRESH_GRASS_COST = 1;
    public static final int REFRESH_MANA_COST = 50;

    private static final String TAG_VERSION = "Version";
    private static final String TAG_USED = "Used";
    private static final String TAG_REFRESH_COUNT = "RefreshCount";
    private static final String TAG_BOARD = "Board";
    private static final String TAG_APPLIED = "Applied";

    private EtchingData() {
    }

    /** 选中 2/3/4 个相连格对应的占位草方块消耗：选格越少代价越高。 */
    public static int grassCostForCount(final int count) {
        return switch (count) {
            case 2 -> 6;
            case 3 -> 4;
            case 4 -> 2;
            default -> 0;
        };
    }

    /** 选中 2/3/4 个相连格对应的台内魔力消耗：选格越少代价越高。 */
    public static int manaCostForCount(final int count) {
        return switch (count) {
            case 2 -> 300;
            case 3 -> 200;
            case 4 -> 100;
            default -> 0;
        };
    }

    /** 判断 16 位按钮掩码所选格点是否构成单一四邻域连通块（空集视为连通）。 */
    public static boolean isConnected(final int rawMask) {
        final int mask = rawMask & 0xFFFF;
        if (mask == 0) {
            return true;
        }
        final int start = Integer.numberOfTrailingZeros(mask);
        int visited = 1 << start;
        int frontier = visited;
        while (frontier != 0) {
            int next = 0;
            int rem = frontier;
            while (rem != 0) {
                final int idx = Integer.numberOfTrailingZeros(rem);
                rem &= rem - 1;
                final int r = idx / 4;
                final int c = idx % 4;
                if (r > 0) next |= 1 << (idx - 4);
                if (r < 3) next |= 1 << (idx + 4);
                if (c > 0) next |= 1 << (idx - 1);
                if (c < 3) next |= 1 << (idx + 1);
            }
            next &= mask & ~visited;
            visited |= next;
            frontier = next;
        }
        return visited == mask;
    }

    /** 检查在当前掩码下是否允许点击切换 {@code index} 按钮。 */
    public static boolean canToggle(final int currentMask, final int index) {
        if (index < 0 || index >= BOARD_SIZE) {
            return false;
        }
        final int mask = currentMask & 0xFFFF;
        final int bit = 1 << index;
        if ((mask & bit) != 0) {
            // 撤销已选按钮：剩余已选部分必须仍然连通。
            return isConnected(mask & ~bit);
        }
        // 选中新按钮：总数不得超过 4，且除首格外必须与至少一个已选格上下左右共边。
        if (Integer.bitCount(mask) >= MAX_SELECT) {
            return false;
        }
        if (mask == 0) {
            return true;
        }
        return (neighborsOf(index) & mask) != 0;
    }

    /** 返回索引 {@code index} 的四邻域位掩码（不含对角线）。 */
    public static int neighborsOf(final int index) {
        final int r = index / 4;
        final int c = index % 4;
        int n = 0;
        if (r > 0) n |= 1 << (index - 4);
        if (r < 3) n |= 1 << (index + 4);
        if (c > 0) n |= 1 << (index - 1);
        if (c < 3) n |= 1 << (index + 1);
        return n;
    }

    /** 判断当前掩码是否为合法的确认蚀刻选路（2~4 格且四邻域连通）。 */
    public static boolean isSelectionValid(final int rawMask) {
        final int mask = rawMask & 0xFFFF;
        final int count = Integer.bitCount(mask);
        return count >= MIN_SELECT && count <= MAX_SELECT && isConnected(mask);
    }

    // ------------------------------------------------------------------ NBT 只读查询

    public static int opportunitiesUsed(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        if (root == null) {
            return 0;
        }
        return Math.max(0, root.getInt(TAG_USED));
    }

    public static boolean hasRemainingOpportunities(final ItemStack stack) {
        return EtchingTargets.isEtchable(stack)
                && opportunitiesUsed(stack) < EtchingTargets.maxOpportunities(stack);
    }

    public static int refreshCount(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        return root == null ? 0 : Math.max(0, root.getInt(TAG_REFRESH_COUNT));
    }

    /** 返回当前 16 格占位刻印数组副本；无棋盘时返回全 0 的 16 长度数组。 */
    public static int[] peekBoard(final ItemStack stack) {
        final int[] out = new int[BOARD_SIZE];
        final CompoundTag root = peekRoot(stack);
        if (root == null) {
            return out;
        }
        final int[] stored = root.getIntArray(TAG_BOARD);
        if (stored.length == BOARD_SIZE) {
            System.arraycopy(stored, 0, out, 0, BOARD_SIZE);
        }
        return out;
    }

    public static boolean hasBoard(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        if (root == null) {
            return false;
        }
        final int[] stored = root.getIntArray(TAG_BOARD);
        if (stored.length != BOARD_SIZE) {
            return false;
        }
        for (int v : stored) {
            if (v > 0) {
                return true;
            }
        }
        return false;
    }

    /** 返回已确认蚀刻写入物品的占位数字列表副本。 */
    public static int[] peekApplied(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        if (root == null) {
            return new int[0];
        }
        final int[] stored = root.getIntArray(TAG_APPLIED);
        return Arrays.copyOf(stored, stored.length);
    }

    private static CompoundTag peekRoot(final ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        final CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_ROOT, CompoundTag.TAG_COMPOUND)
                ? tag.getCompound(TAG_ROOT) : null;
    }

    private static CompoundTag getOrCreateRoot(final ItemStack stack) {
        final CompoundTag root = stack.getOrCreateTagElement(TAG_ROOT);
        root.putInt(TAG_VERSION, SCHEMA_VERSION);
        return root;
    }

    // ------------------------------------------------------------------ NBT 服务端变更

    /**
     * 确保可蚀刻物品拥有本轮 16 格棋盘；若已有棋盘则保持不变（防 S/L）。
     *
     * @return true 表示新生成了棋盘（物品 NBT 有改动）
     */
    public static boolean ensureBoard(final ItemStack stack, final RandomSource random) {
        if (!hasRemainingOpportunities(stack)) {
            return false;
        }
        if (hasBoard(stack)) {
            return false;
        }
        final CompoundTag root = getOrCreateRoot(stack);
        root.putIntArray(TAG_BOARD, generateBoard(peekApplied(stack), random));
        return true;
    }

    /** 刷新本轮 4×4 棋盘并递增刷新计数（要求存在剩余机会）。 */
    public static boolean refreshBoard(final ItemStack stack, final RandomSource random) {
        if (!hasRemainingOpportunities(stack)) {
            return false;
        }
        final CompoundTag root = getOrCreateRoot(stack);
        final int[] previous = peekBoard(stack);
        int[] next = generateBoard(peekApplied(stack), random);
        if (Arrays.equals(previous, next)) {
            next = generateBoard(peekApplied(stack), random);
        }
        root.putIntArray(TAG_BOARD, next);
        root.putInt(TAG_REFRESH_COUNT, Math.max(0, root.getInt(TAG_REFRESH_COUNT)) + 1);
        return true;
    }

    /**
     * 将选中的 2~4 个相连格写入物品的已蚀刻列表，消耗一次蚀刻机会；
     * 若仍有剩余机会则生成下一轮棋盘，否则清空棋盘。
     */
    public static boolean applySelection(final ItemStack stack, final int mask, final RandomSource random) {
        if (!hasRemainingOpportunities(stack) || !isSelectionValid(mask) || !hasBoard(stack)) {
            return false;
        }
        final int[] board = peekBoard(stack);
        final int[] oldApplied = peekApplied(stack);
        final List<Integer> added = new ArrayList<>(MAX_SELECT);
        for (int i = 0; i < BOARD_SIZE; i++) {
            if ((mask & (1 << i)) != 0) {
                if (board[i] <= 0) {
                    return false;
                }
                added.add(board[i]);
            }
        }
        final int[] merged = new int[oldApplied.length + added.size()];
        System.arraycopy(oldApplied, 0, merged, 0, oldApplied.length);
        for (int i = 0; i < added.size(); i++) {
            merged[oldApplied.length + i] = added.get(i);
        }
        final CompoundTag root = getOrCreateRoot(stack);
        final int nextUsed = opportunitiesUsed(stack) + 1;
        root.putInt(TAG_USED, nextUsed);
        root.putInt(TAG_REFRESH_COUNT, 0);
        root.putIntArray(TAG_APPLIED, merged);
        if (nextUsed < EtchingTargets.maxOpportunities(stack)) {
            root.putIntArray(TAG_BOARD, generateBoard(merged, random));
        } else {
            root.remove(TAG_BOARD);
        }
        return true;
    }

    /** 重铸洗净：完全清除物品全部蚀刻刻印并重置蚀刻机会（保留附魔、耐久、名称与物品魔力）。 */
    public static void clearAllForReforge(final ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        final CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_ROOT)) {
            return;
        }
        tag.remove(TAG_ROOT);
        if (tag.isEmpty()) {
            stack.setTag(null);
        }
    }

    private static int[] generateBoard(final int[] excluded, final RandomSource random) {
        final Set<Integer> used = new HashSet<>(excluded.length * 2);
        for (int v : excluded) {
            used.add(v);
        }
        final List<Integer> pool = new ArrayList<>(PLACEHOLDER_MAX_ID);
        for (int n = 1; n <= PLACEHOLDER_MAX_ID; n++) {
            if (!used.contains(n)) {
                pool.add(n);
            }
        }
        // 极端情况下池不足 16 个时放开全池补齐。
        if (pool.size() < BOARD_SIZE) {
            pool.clear();
            for (int n = 1; n <= PLACEHOLDER_MAX_ID; n++) {
                pool.add(n);
            }
        }
        for (int i = pool.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final int tmp = pool.get(i);
            pool.set(i, pool.get(j));
            pool.set(j, tmp);
        }
        final int[] board = new int[BOARD_SIZE];
        for (int i = 0; i < BOARD_SIZE; i++) {
            board[i] = pool.get(i);
        }
        return board;
    }

    // ------------------------------------------------------------------ 脱敏同步快照

    /**
     * 客户端视图快照：仅包含经服务端脱敏后允许查看者看到的信息。
     * （后续引入隐藏格/第四态专属格时，在此处按查看者权限统一脱敏。）
     */
    public record ClientSnapshot(boolean hasTarget, int used, int maxOpportunities,
                                 int[] board, int[] applied, int leftGrassCount, boolean tankBound) {
        public static final ClientSnapshot EMPTY =
                new ClientSnapshot(false, 0, EtchingTargets.STANDARD_OPPORTUNITIES,
                        new int[BOARD_SIZE], new int[0], 0, false);

        public boolean hasBoard() {
            if (!hasTarget || used >= maxOpportunities) {
                return false;
            }
            for (int v : board) {
                if (v > 0) {
                    return true;
                }
            }
            return false;
        }

        public String encode() {
            final StringBuilder sb = new StringBuilder(96);
            sb.append(hasTarget ? '1' : '0').append('|')
                    .append(used).append('|')
                    .append(maxOpportunities).append('|')
                    .append(leftGrassCount).append('|')
                    .append(tankBound ? '1' : '0').append('|');
            for (int i = 0; i < BOARD_SIZE; i++) {
                if (i > 0) sb.append(',');
                sb.append(i < board.length ? board[i] : 0);
            }
            sb.append('|');
            for (int i = 0; i < applied.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(applied[i]);
            }
            return sb.toString();
        }

        public static ClientSnapshot decode(final String encoded) {
            if (encoded == null || encoded.isEmpty()) {
                return EMPTY;
            }
            final String[] parts = encoded.split("\\|", -1);
            if (parts.length < 7) {
                return EMPTY;
            }
            final boolean hasTarget = "1".equals(parts[0]);
            final int used = parseIntSafe(parts[1], 0);
            final int maxOpp = Math.max(1, parseIntSafe(parts[2], EtchingTargets.STANDARD_OPPORTUNITIES));
            final int leftGrass = Math.max(0, parseIntSafe(parts[3], 0));
            final boolean bound = "1".equals(parts[4]);
            final int[] board = new int[BOARD_SIZE];
            if (!parts[5].isEmpty()) {
                final String[] bs = parts[5].split(",");
                for (int i = 0; i < Math.min(BOARD_SIZE, bs.length); i++) {
                    board[i] = Math.max(0, parseIntSafe(bs[i], 0));
                }
            }
            final int[] applied;
            if (parts[6].isEmpty()) {
                applied = new int[0];
            } else {
                final String[] as = parts[6].split(",");
                applied = new int[as.length];
                for (int i = 0; i < as.length; i++) {
                    applied[i] = Math.max(0, parseIntSafe(as[i], 0));
                }
            }
            return new ClientSnapshot(hasTarget, used, maxOpp, board, applied, leftGrass, bound);
        }

        private static int parseIntSafe(final String s, final int fallback) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
    }

    /** 构造脱敏后的客户端快照字符串。 */
    public static String encodeClientSnapshot(final ItemStack target, final int leftGrassCount,
                                              final boolean tankBound) {
        if (!EtchingTargets.isEtchable(target)) {
            return new ClientSnapshot(false, 0, EtchingTargets.STANDARD_OPPORTUNITIES,
                    new int[BOARD_SIZE], new int[0], Math.max(0, leftGrassCount), tankBound).encode();
        }
        final int used = opportunitiesUsed(target);
        final int maxOpp = EtchingTargets.maxOpportunities(target);
        final int[] board = used < maxOpp ? peekBoard(target) : new int[BOARD_SIZE];
        final int[] applied = peekApplied(target);
        return new ClientSnapshot(true, used, maxOpp, board, applied,
                Math.max(0, leftGrassCount), tankBound).encode();
    }
}
