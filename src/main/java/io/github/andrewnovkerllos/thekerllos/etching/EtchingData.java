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
import java.util.List;

/**
 * 蚀刻台 M3 核心数据模型、棋盘极性约束生成器与连通选路校验。
 *
 * <p>核心契约：</p>
 * <ul>
 *     <li>轮次命名：{@code STAGE α / β / γ / ε}（普通 3 轮 α→β→γ，部分第四态武器 4 轮 α→β→γ→ε）。</li>
 *     <li>棋盘极性保障：正负交换（{@code %}）每盘随机刷新 若干个；纯正面（{@code +}）与纯负面（{@code -}）的最大四邻域连通块
 *     严格 {@code <= 2}，从而数学保证任意 3 格或 4 格相连选路必定同时包含正面与负面效果。</li>
 *     <li>选格越少代价越高：2、3、4 格分别消耗 24、12、2 枚无序结晶，另按等级加算魔力。</li>
 * </ul>
 */
public final class EtchingData {
    public static final String TAG_ROOT = "thekerllos:etching";
    public static final int SCHEMA_VERSION = 4;
    public static final int BOARD_SIZE = 16;
    public static final int MIN_SELECT = 2;
    public static final int MAX_SELECT = 4;

    public static final int REFRESH_CRYSTAL_COST = 1;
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

    /** 选中 2/3/4 个相连刻印对应的无序结晶消耗：选格越少代价越高。 */
    public static int crystalCostForCount(final int count) {
        return switch (count) {
            case 2 -> 24;
            case 3 -> 12;
            case 4 -> 2;
            default -> 0;
        };
    }

    /** 选中 2/3/4 个相连刻印对应的台内魔力消耗：选格越少代价越高。 */
    public static int manaCostForCount(final int count) {
        return switch (count) {
            case 2 -> 40000;
            case 3 -> 10000;
            case 4 -> 1000;
            default -> 0;
        };
    }

    public record Quote(int crystals, int base, int surcharge) {
        public int total() { return base + surcharge; }
    }

    /** 客户端预览与服务端扣费共用。无等级旧盘和纯负面不加价，交换按整枚计算。 */
    public static Quote quote(String[] board, int selection) {
        if (board.length != BOARD_SIZE || (selection & ~0xFFFF) != 0 || !isSelectionValid(selection)) return null;
        int percent = 0;
        for (int bits = selection; bits != 0; bits &= bits - 1) {
            String token = board[Integer.numberOfTrailingZeros(bits)];
            var ins = EtchingRegistry.get(token);
            if (ins == null) return null;
            if (ins.polarity() != Polarity.NEGATIVE) {
                percent += switch (InscriptionRanks.rank(token)) {
                    case 2 -> 5;
                    case 3 -> 10;
                    case 4 -> 20;
                    case 5 -> 30;
                    default -> 0;
                };
            }
        }
        int count = Integer.bitCount(selection);
        int base = manaCostForCount(count);
        return new Quote(crystalCostForCount(count), base, base * percent / 100);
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
            out[i] = id;
        }
        return out;
    }

    public static boolean hasBoard(final ItemStack stack) {
        CompoundTag root = peekRoot(stack);
        if (root == null || root.getInt(TAG_VERSION) > SCHEMA_VERSION) return false;
        String[] ids = peekBoardIds(stack);
        int holes = 0;
        for (int i=0;i<16;i++) {
            if (ids[i].isEmpty()) holes |= 1 << i;
            else if (EtchingRegistry.get(ids[i]) == null) return false;
        }
        return holes == root.getInt("Holes") && Integer.bitCount(holes) <= 5 && known(stack);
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
            out.add(id);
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

    private static boolean known(ItemStack stack) {
        CompoundTag root = peekRoot(stack);
        if (root != null && (root.getInt(TAG_USED) < 0 || root.contains(TAG_APPLIED_IDS)
                && (!(root.get(TAG_APPLIED_IDS) instanceof ListTag list)
                || !list.isEmpty() && list.getElementType() != Tag.TAG_STRING))) return false;
        return peekAppliedIds(stack).stream().allMatch(id -> EtchingRegistry.get(id) != null);
    }

    private static String[] nextBoard(ItemStack stack, List<String> used, int completed, RandomSource random) {
        CompoundTag root = peekRoot(stack);
        List<String> previous = new ArrayList<>();
        if (root != null) {
            for (Tag tag : root.getList("Previous", Tag.TAG_STRING)) previous.add(tag.getAsString());
        }
        String[] board = InscriptionPool.generate(stack, used, Arrays.asList(peekBoardIds(stack)), previous,
                InscriptionPool.holes(random), random);
        if (board == null) return null;
        for (int i = 0; i < board.length; i++) {
            if (!board[i].isEmpty()) {
                int rank = InscriptionRanks.roll(completed, random.nextInt(1000));
                board[i] = InscriptionPool.ranked(board[i], rank);
            }
        }
        return board;
    }

    private static void installBoard(CompoundTag root, String[] ids) {
        if (root.contains(TAG_BOARD_IDS)) root.put("Previous", root.get(TAG_BOARD_IDS).copy());
        int holes=0;
        for(int i=0;i<16;i++) if(ids[i].isEmpty()) holes |= 1 << i;
        root.putInt("Holes",holes);
        root.putInt("Revision", root.getInt("Revision")+1);
        root.put(TAG_BOARD_IDS,toStringList(ids));
    }

    public static boolean ensureBoard(ItemStack stack, RandomSource random) {
        CompoundTag root=peekRoot(stack);
        if (!hasRemainingOpportunities(stack) || !known(stack) || root != null
                && (root.contains(TAG_BOARD_IDS) || root.getInt(TAG_VERSION)>SCHEMA_VERSION)) return false;
        String[] ids=nextBoard(stack, peekAppliedIds(stack), opportunitiesUsed(stack), random);
        if(ids==null) return false;
        installBoard(getOrCreateRoot(stack),ids);
        return true;
    }

    public static boolean refreshBoard(ItemStack stack, RandomSource random) {
        if (!hasRemainingOpportunities(stack) || !hasBoard(stack)) return false;
        String[] ids=nextBoard(stack, peekAppliedIds(stack), opportunitiesUsed(stack), random);
        if(ids==null || Arrays.equals(ids,peekBoardIds(stack))) return false;
        CompoundTag root=getOrCreateRoot(stack);
        installBoard(root,ids);
        root.putInt(TAG_REFRESH_COUNT,root.getInt(TAG_REFRESH_COUNT)+1);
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
        final int nextUsed = opportunitiesUsed(stack) + 1;
        boolean more = nextUsed < EtchingTargets.maxOpportunities(stack);
        String[] next = more ? nextBoard(stack, merged, nextUsed, random) : null;
        if (more && next==null) return false;
        final CompoundTag root = getOrCreateRoot(stack);
        root.putInt(TAG_USED, nextUsed);
        root.putInt(TAG_REFRESH_COUNT, 0);
        root.put(TAG_APPLIED_IDS, toStringList(merged));
        if (more) {
            installBoard(root,next);
        } else {
            root.remove(TAG_BOARD_IDS);
            root.remove("Holes");
            root.remove("Previous");
            root.putInt("Revision", root.getInt("Revision") + 1);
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

    // ------------------------------------------------------------------ 脱敏同步快照

    public record ClientSnapshot(boolean hasTarget, int used, int maxOpportunities,
                                 String[] boardIds, String[] appliedIds, int leftCrystalCount, boolean tankBound) {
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
            return Arrays.stream(boardIds).filter(id -> id != null && !id.isEmpty()).count() >= 11;
        }

        public String encode() {
            final StringBuilder sb = new StringBuilder(192);
            sb.append(hasTarget ? '1' : '0').append('|')
                    .append(used).append('|')
                    .append(maxOpportunities).append('|')
                    .append(leftCrystalCount).append('|')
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
            final int leftCrystal = Math.max(0, parseIntSafe(parts[3], 0));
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
            return new ClientSnapshot(hasTarget, used, maxOpp, board, applied, leftCrystal, bound);
        }

        private static int parseIntSafe(final String s, final int fallback) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
    }

    public static String encodeClientSnapshot(final ItemStack target, final int leftCrystalCount,
                                              final boolean tankBound) {
        if (!EtchingTargets.isEtchable(target)) {
            final String[] empty = new String[BOARD_SIZE];
            Arrays.fill(empty, "");
            return new ClientSnapshot(false, 0, EtchingTargets.STANDARD_OPPORTUNITIES,
                    empty, new String[0], Math.max(0, leftCrystalCount), tankBound).encode();
        }
        final int used = opportunitiesUsed(target);
        final int maxOpp = EtchingTargets.maxOpportunities(target);
        final String[] board;
        if (used < maxOpp && hasBoard(target)) {
            board = peekBoardIds(target);
        } else {
            board = new String[BOARD_SIZE];
            Arrays.fill(board, "");
        }
        final List<String> applied = peekAppliedIds(target);
        return new ClientSnapshot(true, used, maxOpp, board, applied.toArray(String[]::new),
                Math.max(0, leftCrystalCount), tankBound).encode();
    }
}
