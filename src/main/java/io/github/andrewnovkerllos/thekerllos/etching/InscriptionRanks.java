// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.*;

/** 每格独立抽级。已落盘的等级和数值随 ID 一同保存，同名合并只影响展示。 */
public final class InscriptionRanks {
    private static final int[][] LIMITS = {
            {600, 860, 960, 995}, {480, 770, 920, 985},
            {380, 670, 860, 960}, {320, 590, 800, 930}
    };
    private static final String[] NUMERALS = {"", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ", "Ⅶ", "Ⅷ", "Ⅸ", "Ⅹ"};
    private static final ChatFormatting[] COLORS = {ChatFormatting.GRAY, ChatFormatting.WHITE,
            ChatFormatting.GREEN, ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE, ChatFormatting.GOLD};

    private InscriptionRanks() {}

    public static int roll(int completed, int ticket) {
        if (completed < 0 || completed >= LIMITS.length || ticket < 0 || ticket >= 1000)
            throw new IllegalArgumentException("无效的刻印轮次或抽签值");
        int rank = 1;
        for (int limit : LIMITS[completed]) if (ticket >= limit) rank++;
        return rank;
    }

    public static String numeral(int rank) {
        return rank >= 0 && rank < NUMERALS.length ? NUMERALS[rank] : Integer.toString(rank);
    }

    public static MutableComponent badge(int rank) {
        return Component.literal(numeral(rank)).withStyle(rank > 5 ? ChatFormatting.WHITE : COLORS[rank]);
    }

    public static String base(String token) {
        int sep = token.indexOf('@');
        return sep < 0 ? token : token.substring(0, sep);
    }

    public static int version(String token) {
        int sep = token.indexOf('@');
        return sep < 0 || sep + 2 >= token.length() || InscriptionPool.get(token) == null ? 0 : token.charAt(sep + 1) - '0';
    }

    public static int rank(String token) {
        int sep = token.indexOf('@');
        return sep < 0 || sep + 2 >= token.length() || InscriptionPool.get(token) == null ? 0 : token.charAt(sep + 2) - '0';
    }

    public record Definition(String id, String pattern, Map<String, int[]> levels) {
        String describe(Map<String, Integer> values) {
            String text = pattern;
            for (var field : values.entrySet()) {
                text = text.replace("{" + field.getKey() + "}", Integer.toString(Math.abs(field.getValue())));
            }
            return text;
        }

        InscriptionPool.Entry at(InscriptionPool.Entry original, int version, int rank) {
            var values = new TreeMap<String, Integer>();
            if (!levels.keySet().equals(original.values().keySet())) throw new IllegalArgumentException(id);
            levels.forEach((key, series) -> {
                int old = original.values().get(key);
                if (series.length != 5 || Integer.signum(series[rank-1]) != Integer.signum(old)
                        || Math.abs(series[0]) <= Math.abs(old)
                        || rank > 1 && Math.abs(series[rank-1]) < Math.abs(series[rank-2])
                        || !pattern.contains("{" + key + "}")) throw new IllegalArgumentException(id + "/" + key);
                values.put(key, series[rank-1]);
            });
            // 按效果键排序，保证加载顺序不影响存档。后续调表应保留旧版定义并另开版本。
            StringBuilder token = new StringBuilder(id).append('@').append(version).append(rank);
            values.values().forEach(value -> token.append(':').append(value));
            return new InscriptionPool.Entry(token.toString(), original.name(), describe(values),
                    original.polarity(), original.requires(), Map.copyOf(values));
        }
    }

    public record Group(String base, List<String> members, int level, Map<String, Integer> totals) {
        public int version() {
            return members.isEmpty() ? 0 : InscriptionRanks.version(members.get(0));
        }

        public MutableComponent line() {
            var ins = EtchingRegistry.get(members.get(0));
            if (level == 0 || members.size() == 1)
                return ins.displayName().append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(ins.description());
            var text = Component.literal(InscriptionPool.get(base).name()).withStyle(ins.polarity().chatColor)
                    .append(Component.literal(" " + numeral(level)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("（").withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < members.size(); i++) {
                if (i > 0) text.append(Component.literal("＋").withStyle(ChatFormatting.GRAY));
                text.append(badge(rank(members.get(i))));
            }
            return text.append(Component.literal("） — " + InscriptionPool.describe(version(), base, totals))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    public static List<Group> groups(List<String> tokens) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (String token : tokens) {
            if (EtchingRegistry.get(token) == null) continue;
            // 未分级存档逐条保留；不同数值版本的同名刻印分开显示，避免混算。
            int ver = version(token);
            String key = ver == 0 ? "old:" + grouped.size() : ver + ":" + base(token);
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(token);
        }
        List<Group> result = new ArrayList<>();
        for (var members : grouped.values()) {
            int sum = 0;
            Map<String, Integer> totals = new LinkedHashMap<>();
            for (String token : members) {
                sum += rank(token);
                var entry = InscriptionPool.get(token);
                if (entry != null) entry.values().forEach((key, value) -> totals.merge(key, value, Integer::sum));
            }
            result.add(new Group(base(members.get(0)), List.copyOf(members), sum, Map.copyOf(totals)));
        }
        return result;
    }
}
