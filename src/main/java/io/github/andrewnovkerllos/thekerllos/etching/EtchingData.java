// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription.Polarity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 蚀刻台 M2 核心数据模型、棋盘极性约束生成器与连通选路校验。
 *
 * <p>核心契约：</p>
 * <ul>
 *     <li>轮次命名：{@code STAGE α / β / γ / ε}（普通 3 轮 α→β→γ，部分第四态武器 4 轮 α→β→γ→ε）。</li>
 *     <li>棋盘极性保障：正负交换（{@code %}）每盘随机刷新 2~4 个；纯正面（{@code +}）与纯负面（{@code -}）的最大四邻域连通块
 *     严格 {@code <= 2}，从而数学保证任意 3 格或 4 格相连选路必定同时包含正面与负面效果。</li>
 *     <li>选格越少代价越高：2 格 = 6 草 + 300 魔力，3 格 = 4 草 + 200 魔力，4 格 = 2 草 + 100 魔力。</li>
 * </ul>
 */
public final class EtchingData {
    public static final String TAG_ROOT = "thekerllos:etching";
    public static final int SCHEMA_VERSION = 2;
    public static final int BOARD_SIZE = 16;
    public static final int MIN_SELECT = 2;
    public static final int MAX_SELECT = 4;

    public static final int REFRESH_GRASS_COST = 1;
    public static final int REFRESH_MANA_COST = 50;

    private static final String[] STAGE_SYMBOLS = {"α", "β", "γ", "ε"};

    private static final String TAG_VERSION = "Version";
    private static final String TAG_USED = "Used";
    private static final String TAG_REFRESH_COUNT = "RefreshCount";
    private static final String TAG_BOARD_IDS = "BoardIds";
    private static final String TAG_APPLIED_IDS = "AppliedIds";

    private EtchingData() {
    }

    /**
     * 返回当前已完成蚀刻对应的 STAGE 标识：
     * 无刻印（0 次）不显示 STAGE（返回空串）；第 1/2/3/4 次蚀刻依次对应 STAGE α / β / γ / ε。
     */
    public static String stageLabel(final int used, final int maxOpportunities) {
        if (used <= 0) {
            return "";
        }
        final int idx = Math.max(0, Math.min(used - 1, STAGE_SYMBOLS.length - 1));
        return "STAGE " + STAGE_SYMBOLS[idx];
    }

    /** 选中 2/3/4 个相连刻印对应的占位草方块消耗：选格越少代价越高。 */
    public static int grassCostForCount(final int count) {
        return switch (count) {
            case 2 -> 6;
            case 3 -> 4;
            case 4 -> 2;
            default -> 0;
        };
    }

    /** 选中 2/3/4 个相连刻印对应的台内魔力消耗：选格越少代价越高。 */
    public static int manaCostForCount(final int count) {
        return switch (count) {
            case 2 -> 300;
            case 3 -> 200;
            case 4 -> 100;
            default -> 0;
        };
    }

    /** 判断 16 位按钮掩码是否构成单一四邻域连通块（空集视为连通）。 */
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
                next |= neighborsOf(idx);
            }
            next &= mask & ~visited;
            visited |= next;
            frontier = next;
        }
        return visited == mask;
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

    /** 检查在当前掩码下是否允许点击切换 {@code index} 刻印格。 */
    public static boolean canToggle(final int currentMask, final int index) {
        if (index < 0 || index >= BOARD_SIZE) {
            return false;
        }
        final int mask = currentMask & 0xFFFF;
        final int bit = 1 << index;
        if ((mask & bit) != 0) {
            return isConnected(mask & ~bit);
        }
        if (Integer.bitCount(mask) >= MAX_SELECT) {
            return false;
        }
        if (mask == 0) {
            return true;
        }
        return (neighborsOf(index) & mask) != 0;
    }

    /** 判断当前掩码是否为合法的确认蚀刻选路（2~4 格且四邻域连通）。 */
    public static boolean isSelectionValid(final int rawMask) {
        final int mask = rawMask & 0xFFFF;
        final int count = Integer.bitCount(mask);
        return count >= MIN_SELECT && count <= MAX_SELECT && isConnected(mask);
    }

    /**
     * 校验 16 格极性布局是否严格满足：
     * 纯正面连通块 <= 2、纯负面连通块 <= 2（保证任意 3/4 格相连选路必含正面与负面效果）。
     */
    public static boolean satisfiesPolarityConstraint(final Polarity[] layout) {
        if (layout == null || layout.length != BOARD_SIZE) {
            return false;
        }
        return maxComponentSize(layout, Polarity.POSITIVE) <= 2
                && maxComponentSize(layout, Polarity.NEGATIVE) <= 2;
    }

    private static int maxComponentSize(final Polarity[] layout, final Polarity target) {
        int seen = 0;
        int best = 0;
        for (int i = 0; i < BOARD_SIZE; i++) {
            if ((seen & (1 << i)) != 0 || layout[i] != target) {
                continue;
            }
            int stack = 1 << i;
            seen |= stack;
            int size = 0;
            while (stack != 0) {
                final int u = Integer.numberOfTrailingZeros(stack);
                stack &= stack - 1;
                size++;
                int adj = neighborsOf(u) & ~seen;
                while (adj != 0) {
                    final int v = Integer.numberOfTrailingZeros(adj);
                    adj &= adj - 1;
                    if (layout[v] == target) {
                        seen |= 1 << v;
                        stack |= 1 << v;
                    }
                }
            }
            if (size > best) {
                best = size;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ NBT 只读查询

    public static int opportunitiesUsed(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        return root == null ? 0 : Math.max(0, root.getInt(TAG_USED));
    }

    public static boolean hasRemainingOpportunities(final ItemStack stack) {
        return EtchingTargets.isEtchable(stack)
                && opportunitiesUsed(stack) < EtchingTargets.maxOpportunities(stack);
    }

    /** 是否已进行过蚀刻或携带已写入刻印（用于萤红结晶砂轮重铸洗净判定）。 */
    public static boolean hasAnyProgress(final ItemStack stack) {
        return opportunitiesUsed(stack) > 0 || !peekAppliedIds(stack).isEmpty();
    }

    public static String[] peekBoardIds(final ItemStack stack) {
        final String[] out = new String[BOARD_SIZE];
        Arrays.fill(out, "");
        final CompoundTag root = peekRoot(stack);
        if (root == null || !root.contains(TAG_BOARD_IDS, Tag.TAG_LIST)) {
            return out;
        }
        final ListTag list = root.getList(TAG_BOARD_IDS, Tag.TAG_STRING);
        if (list.size() != BOARD_SIZE) {
            return out;
        }
        for (int i = 0; i < BOARD_SIZE; i++) {
            final String id = list.getString(i);
            out[i] = EtchingRegistry.get(id) != null ? id : "";
        }
        return out;
    }

    public static boolean hasBoard(final ItemStack stack) {
        final String[] ids = peekBoardIds(stack);
        for (final String id : ids) {
            if (id.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static List<String> peekAppliedIds(final ItemStack stack) {
        final CompoundTag root = peekRoot(stack);
        if (root == null || !root.contains(TAG_APPLIED_IDS, Tag.TAG_LIST)) {
            return List.of();
        }
        final ListTag list = root.getList(TAG_APPLIED_IDS, Tag.TAG_STRING);
        final List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            final String id = list.getString(i);
            if (EtchingRegistry.get(id) != null) {
                out.add(id);
            }
        }
        return out;
    }

    private static CompoundTag peekRoot(final ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        final CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_ROOT, Tag.TAG_COMPOUND)
                ? tag.getCompound(TAG_ROOT) : null;
    }

    private static CompoundTag getOrCreateRoot(final ItemStack stack) {
        final CompoundTag root = stack.getOrCreateTagElement(TAG_ROOT);
        root.putInt(TAG_VERSION, SCHEMA_VERSION);
        return root;
    }

    private static ListTag toStringList(final String[] arr) {
        final ListTag list = new ListTag();
        for (final String s : arr) {
            list.add(StringTag.valueOf(s == null ? "" : s));
        }
        return list;
    }

    private static ListTag toStringList(final List<String> arr) {
        final ListTag list = new ListTag();
        for (final String s : arr) {
            list.add(StringTag.valueOf(s == null ? "" : s));
        }
        return list;
    }

    // ------------------------------------------------------------------ NBT 服务端变更

    public static boolean ensureBoard(final ItemStack stack, final RandomSource random) {
        if (!hasRemainingOpportunities(stack) || hasBoard(stack)) {
            return false;
        }
        final CompoundTag root = getOrCreateRoot(stack);
        root.put(TAG_BOARD_IDS, toStringList(generateBoardIds(peekAppliedIds(stack), random)));
        return true;
    }

    public static boolean refreshBoard(final ItemStack stack, final RandomSource random) {
        if (!hasRemainingOpportunities(stack)) {
            return false;
        }
        final CompoundTag root = getOrCreateRoot(stack);
        final String[] previous = peekBoardIds(stack);
        String[] next = generateBoardIds(peekAppliedIds(stack), random);
        if (Arrays.equals(previous, next)) {
            next = generateBoardIds(peekAppliedIds(stack), random);
        }
        root.put(TAG_BOARD_IDS, toStringList(next));
        root.putInt(TAG_REFRESH_COUNT, Math.max(0, root.getInt(TAG_REFRESH_COUNT)) + 1);
        return true;
    }

    public static boolean applySelection(final ItemStack stack, final int mask, final RandomSource random) {
        if (!hasRemainingOpportunities(stack) || !isSelectionValid(mask) || !hasBoard(stack)) {
            return false;
        }
        final String[] board = peekBoardIds(stack);
        final List<String> merged = new ArrayList<>(peekAppliedIds(stack));
        for (int i = 0; i < BOARD_SIZE; i++) {
            if ((mask & (1 << i)) != 0) {
                if (board[i].isEmpty() || EtchingRegistry.get(board[i]) == null) {
                    return false;
                }
                merged.add(board[i]);
            }
        }
        final CompoundTag root = getOrCreateRoot(stack);
        final int nextUsed = opportunitiesUsed(stack) + 1;
        root.putInt(TAG_USED, nextUsed);
        root.putInt(TAG_REFRESH_COUNT, 0);
        root.put(TAG_APPLIED_IDS, toStringList(merged));
        if (nextUsed < EtchingTargets.maxOpportunities(stack)) {
            root.put(TAG_BOARD_IDS, toStringList(generateBoardIds(merged, random)));
        } else {
            root.remove(TAG_BOARD_IDS);
        }
        return true;
    }

    /** 重铸洗净：完全清除全部刻印并重置蚀刻机会（保留附魔、耐久、名称与物品魔力）。 */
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

    /**
     * 生成满足极性硬约束的 16 格通用刻印棋盘：
     * <ul>
     *     <li>随机刷新 2~4 个正负交换（{@code %}）格（单连通块不超过 2 格）；</li>
     *     <li>纯正面（{@code +}）与纯负面（{@code -}）连通块均严格 {@code <= 2}，确保任何 3/4 格选路必含正负效果；</li>
     *     <li>至少存在一对相邻的纯正面（{@code + +}）格供 2 格高代价精准选路。</li>
     * </ul>
     */
    public static String[] generateBoardIds(final List<String> alreadyApplied, final RandomSource random) {
        final Polarity[] layout = generateValidPolarityLayout(random);
        final Set<String> appliedSet = new HashSet<>(alreadyApplied);
        final String[] result = new String[BOARD_SIZE];

        final List<EtchingInscription> posPool = shuffled(EtchingRegistry.byPolarity(Polarity.POSITIVE), appliedSet, random);
        final List<EtchingInscription> negPool = shuffled(EtchingRegistry.byPolarity(Polarity.NEGATIVE), appliedSet, random);
        final List<EtchingInscription> trdPool = shuffled(EtchingRegistry.byPolarity(Polarity.TRADEOFF), appliedSet, random);

        int pi = 0, ni = 0, ti = 0;
        for (int i = 0; i < BOARD_SIZE; i++) {
            final EtchingInscription chosen = switch (layout[i]) {
                case POSITIVE -> posPool.get(pi++ % posPool.size());
                case NEGATIVE -> negPool.get(ni++ % negPool.size());
                case TRADEOFF -> trdPool.get(ti++ % trdPool.size());
            };
            result[i] = chosen.id();
        }
        return result;
    }

    private static Polarity[] generateValidPolarityLayout(final RandomSource random) {
        final int maxPos = EtchingRegistry.byPolarity(Polarity.POSITIVE).size();
        final int maxNeg = EtchingRegistry.byPolarity(Polarity.NEGATIVE).size();
        final int maxTrd = EtchingRegistry.byPolarity(Polarity.TRADEOFF).size();
        // 基于 2×1 交错砖墙做随机翻转/旋转/反色，并植入 2~4 个 '%'，同时严格保证：
        // 1) 纯 + 与纯 - 最大连通块 <= 2；2) 至少存在一对相邻 ++；3) 各极性格数不超过对应池容量（同盘 16 格互不重复）。
        for (int attempt = 0; attempt < 96; attempt++) {
            final Polarity[] layout = new Polarity[BOARD_SIZE];
            final boolean flip = random.nextBoolean();
            final boolean transpose = random.nextBoolean();
            final boolean mirrorX = random.nextBoolean();
            final boolean mirrorY = random.nextBoolean();
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < 4; c++) {
                    final int rr = mirrorY ? (3 - r) : r;
                    final int cc = mirrorX ? (3 - c) : c;
                    final int a = transpose ? cc : rr;
                    final int b = transpose ? rr : cc;
                    final boolean isPos = (((b / 2) + a) % 2 == 0) ^ flip;
                    layout[r * 4 + c] = isPos ? Polarity.POSITIVE : Polarity.NEGATIVE;
                }
            }
            // 随机替换 2~4 格为正负交换 '%'，优先替换负面格以确保负面数 <= 6 且保留相邻 ++。
            final int wantTradeoff = Math.min(maxTrd, 2 + random.nextInt(3));
            final int[] order = shuffledIndices(random);
            int placed = 0;
            // 先从负面格里挑至少 2 格替换为 '%'，使负面格数由 8 降至 <= 6（<= 负面池容量 6）。
            for (final int idx : order) {
                if (placed >= wantTradeoff) {
                    break;
                }
                if (layout[idx] != Polarity.NEGATIVE) {
                    continue;
                }
                layout[idx] = Polarity.TRADEOFF;
                if (maxComponentSize(layout, Polarity.TRADEOFF) <= 2 && satisfiesPolarityConstraint(layout)) {
                    placed++;
                } else {
                    layout[idx] = Polarity.NEGATIVE;
                }
            }
            for (final int idx : order) {
                if (placed >= wantTradeoff) {
                    break;
                }
                if (layout[idx] == Polarity.TRADEOFF) {
                    continue;
                }
                final Polarity prev = layout[idx];
                layout[idx] = Polarity.TRADEOFF;
                if (maxComponentSize(layout, Polarity.TRADEOFF) <= 2
                        && satisfiesPolarityConstraint(layout)
                        && hasAdjacentPair(layout, Polarity.POSITIVE)
                        && countPolarity(layout, Polarity.POSITIVE) >= 5
                        && countPolarity(layout, Polarity.NEGATIVE) >= 4) {
                    placed++;
                } else {
                    layout[idx] = prev;
                }
            }
            final int posCnt = countPolarity(layout, Polarity.POSITIVE);
            final int negCnt = countPolarity(layout, Polarity.NEGATIVE);
            final int trdCnt = countPolarity(layout, Polarity.TRADEOFF);
            if (trdCnt >= 2 && trdCnt <= maxTrd
                    && posCnt <= maxPos && negCnt <= maxNeg
                    && satisfiesPolarityConstraint(layout)
                    && hasAdjacentPair(layout, Polarity.POSITIVE)) {
                return layout;
            }
        }
        // 兜底：8 正面 + 6 负面 + 2 交换（全池 16 格互不重复、必含相邻 ++、纯 + / 纯 - 连通块 <= 2）
        return new Polarity[]{
                Polarity.POSITIVE, Polarity.POSITIVE, Polarity.NEGATIVE, Polarity.NEGATIVE,
                Polarity.NEGATIVE, Polarity.TRADEOFF, Polarity.POSITIVE, Polarity.POSITIVE,
                Polarity.POSITIVE, Polarity.POSITIVE, Polarity.TRADEOFF, Polarity.NEGATIVE,
                Polarity.NEGATIVE, Polarity.NEGATIVE, Polarity.POSITIVE, Polarity.POSITIVE
        };
    }

    public static boolean hasAdjacentPair(final Polarity[] layout, final Polarity target) {
        if (layout == null || layout.length != BOARD_SIZE) {
            return false;
        }
        for (int i = 0; i < BOARD_SIZE; i++) {
            if (layout[i] != target) {
                continue;
            }
            int adj = neighborsOf(i);
            while (adj != 0) {
                final int v = Integer.numberOfTrailingZeros(adj);
                adj &= adj - 1;
                if (layout[v] == target) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countPolarity(final Polarity[] layout, final Polarity target) {
        int c = 0;
        for (Polarity p : layout) {
            if (p == target) c++;
        }
        return c;
    }

    private static int[] shuffledIndices(final RandomSource random) {
        final int[] arr = new int[BOARD_SIZE];
        for (int i = 0; i < BOARD_SIZE; i++) arr[i] = i;
        for (int i = BOARD_SIZE - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final int tmp = arr[i];
            arr[i] = arr[j];
            arr[j] = tmp;
        }
        return arr;
    }

    private static List<EtchingInscription> shuffled(final List<EtchingInscription> source,
                                                     final Set<String> preferAvoid,
                                                     final RandomSource random) {
        final List<EtchingInscription> fresh = new ArrayList<>();
        final List<EtchingInscription> seen = new ArrayList<>();
        for (EtchingInscription ins : source) {
            if (preferAvoid.contains(ins.id())) seen.add(ins);
            else fresh.add(ins);
        }
        shuffleInPlace(fresh, random);
        shuffleInPlace(seen, random);
        fresh.addAll(seen);
        return fresh;
    }

    private static <T> void shuffleInPlace(final List<T> list, final RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            final int j = random.nextInt(i + 1);
            final T tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }

    // ------------------------------------------------------------------ 脱敏同步快照

    public record ClientSnapshot(boolean hasTarget, int used, int maxOpportunities,
                                 String[] boardIds, String[] appliedIds, int leftGrassCount, boolean tankBound) {
        public static final ClientSnapshot EMPTY =
                new ClientSnapshot(false, 0, EtchingTargets.STANDARD_OPPORTUNITIES,
                        emptyBoard(), new String[0], 0, false);

        private static String[] emptyBoard() {
            final String[] a = new String[BOARD_SIZE];
            Arrays.fill(a, "");
            return a;
        }

        public boolean hasBoard() {
            if (!hasTarget || used >= maxOpportunities || boardIds.length != BOARD_SIZE) {
                return false;
            }
            for (String id : boardIds) {
                if (id == null || id.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        public String encode() {
            final StringBuilder sb = new StringBuilder(192);
            sb.append(hasTarget ? '1' : '0').append('|')
                    .append(used).append('|')
                    .append(maxOpportunities).append('|')
                    .append(leftGrassCount).append('|')
                    .append(tankBound ? '1' : '0').append('|');
            for (int i = 0; i < BOARD_SIZE; i++) {
                if (i > 0) sb.append(',');
                sb.append(i < boardIds.length && boardIds[i] != null ? boardIds[i] : "");
            }
            sb.append('|');
            for (int i = 0; i < appliedIds.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(appliedIds[i] != null ? appliedIds[i] : "");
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
            final String[] board = emptyBoard();
            if (!parts[5].isEmpty()) {
                final String[] bs = parts[5].split(",", -1);
                for (int i = 0; i < Math.min(BOARD_SIZE, bs.length); i++) {
                    board[i] = bs[i];
                }
            }
            final String[] applied;
            if (parts[6].isEmpty()) {
                applied = new String[0];
            } else {
                applied = parts[6].split(",", -1);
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

    public static String encodeClientSnapshot(final ItemStack target, final int leftGrassCount,
                                              final boolean tankBound) {
        if (!EtchingTargets.isEtchable(target)) {
            final String[] empty = new String[BOARD_SIZE];
            Arrays.fill(empty, "");
            return new ClientSnapshot(false, 0, EtchingTargets.STANDARD_OPPORTUNITIES,
                    empty, new String[0], Math.max(0, leftGrassCount), tankBound).encode();
        }
        final int used = opportunitiesUsed(target);
        final int maxOpp = EtchingTargets.maxOpportunities(target);
        final String[] board;
        if (used < maxOpp) {
            board = peekBoardIds(target);
        } else {
            board = new String[BOARD_SIZE];
            Arrays.fill(board, "");
        }
        final List<String> applied = peekAppliedIds(target);
        return new ClientSnapshot(true, used, maxOpp, board, applied.toArray(String[]::new),
                Math.max(0, leftGrassCount), tankBound).encode();
    }
}
