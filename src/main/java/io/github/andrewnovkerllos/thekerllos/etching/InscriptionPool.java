// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import com.google.gson.Gson;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription.Polarity;

/** 与客户端同包的版本化定义。保留旧 ID，只在生成新盘时使用此池。 */
public final class InscriptionPool {
    public record Entry(String id, String name, String description, Polarity polarity,
                        String requires, Map<String, Integer> values) {
        boolean accepts(String flags) {
            return requires.equals("*") || requires.chars().allMatch(c -> flags.indexOf(c) >= 0);
        }
    }

    // 近战、弹射、耐久、冷却、技能固定伤害、技能时长、半径、周期、目标状态、持续区域。
    private static final Map<String,String> FLAGS = Map.of(
            "ice_blade", "mrdcse", "void_blade", "mdcae", "day_night_cycle", "mdsl",
            "tidal_oath", "mrdcsa", "wind_perch_bow", "rdclaz", "fate_crossbow", "rcsaez",
            "usurper", "rcsae", "reaper", "mdcsa", "heart_of_ancient_plants", "clapez");
    private static final Set<String> EFFECTS = Set.of(
            "mana", "refund", "regen", "speed", "taken", "resist", "heal", "hasteSec", "knock", "slowSec",
            "hpCost", "cd", "melee", "attack", "execute", "first", "high", "shot", "velocity", "far",
            "full", "near5", "near8", "skill", "duration", "absorb", "burst", "pauseSec", "vuln", "radius",
            "pulse", "status", "save", "repair", "wear", "direct");
    private static final Map<String,Entry> ENTRIES = new LinkedHashMap<>();
    private static final Map<String, Entry> RANKED = new HashMap<>();
    private static final Map<String, String[]> TOKENS = new HashMap<>();
    private static final Map<String, InscriptionRanks.Definition> PATTERNS = new HashMap<>();
    private static final Map<String, InscriptionRanks.Definition> VERSIONED_PATTERNS = new HashMap<>();
    private static final List<Group> LAYOUTS = new ArrayList<>();
    private static final int[] WEIGHTS = {5,10,20,30,25,10};
    /** 单盘 %（正负交换）目标格数权重：0 格 25% / 1 格 35% / 2 格 25% / 3 格 12% / 4 格 3%（大幅削减至约 11.8%）。 */
    private static final int[] TRADE_WEIGHTS = {25, 35, 25, 12, 3};

    private static BufferedReader reader(String file) {
        return new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                InscriptionPool.class.getResourceAsStream("/data/thekerllos/etching/" + file), file),
                StandardCharsets.UTF_8));
    }

    private static void loadRankedTable(String file, int version, boolean current) throws IOException {
        int loaded = 0;
        var seen = new HashSet<String>();
        try (var levels = reader(file)) {
            for (var def : new Gson().fromJson(levels, InscriptionRanks.Definition[].class)) {
                Entry original = ENTRIES.get(def.id());
                if (original == null || !seen.add(def.id()))
                    throw new IllegalStateException("重复或未知的刻印等级 " + def.id());
                VERSIONED_PATTERNS.put(version + ":" + def.id(), def);
                if (current) PATTERNS.put(def.id(), def);
                var tokens = new String[5];
                for (int rank = 1; rank <= 5; rank++) {
                    Entry entry = def.at(original, version, rank);
                    RANKED.put(entry.id(), entry);
                    tokens[rank - 1] = entry.id();
                    loaded++;
                }
                if (current) TOKENS.put(def.id(), tokens);
            }
        }
        if (loaded != 360) throw new IllegalStateException("刻印等级表不完整 " + file);
    }

    static {
        try (var definitions = reader("inscriptions.json"); var layouts = reader("layouts.txt")) {
            for (Entry entry : new Gson().fromJson(definitions, Entry[].class)) {
                if (!entry.id.matches("v3_[a-z_]+") || ENTRIES.put(entry.id, entry) != null
                        || entry.polarity == null || entry.name.isBlank() || entry.description.isBlank()
                        || entry.values == null || entry.values.containsValue(0)
                        || entry.requires == null || entry.requires.isBlank()
                        || entry.values.isEmpty() || !EFFECTS.containsAll(entry.values.keySet())
                        || FLAGS.values().stream().noneMatch(entry::accepts)) {
                    throw new IllegalStateException("无效刻印定义 " + entry.id);
                }
            }
            if (ENTRIES.size() != 72) throw new IllegalStateException("通用刻印数量不符");
            loadRankedTable("ranks_v4.json", 4, false);
            loadRankedTable("ranks_v5.json", 5, true);
            // 每行为空缺数、该极性组合的合法布局总数、最多 64 张抽样布局。
            for (String line; (line = layouts.readLine()) != null;) {
                String[] parts = line.split(" ");
                long[] samples = new long[parts.length-2];
                for (int i=0; i<samples.length; i++) samples[i]=Long.parseLong(parts[i+2],16);
                LAYOUTS.add(new Group(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        masks(samples[0]), samples));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static Collection<Entry> entries() { return ENTRIES.values(); }

    static Collection<Entry> allRanked() { return RANKED.values(); }

    public static Entry get(String id) {
        return id != null && id.indexOf('@') >= 0 ? RANKED.get(id) : ENTRIES.get(id);
    }

    static String describe(String base, Map<String, Integer> values) {
        return PATTERNS.get(base).describe(values);
    }

    static String describe(int version, String base, Map<String, Integer> values) {
        final InscriptionRanks.Definition def = VERSIONED_PATTERNS.getOrDefault(version + ":" + base, PATTERNS.get(base));
        return def.describe(values);
    }

    public static String ranked(String base, int rank) {
        return TOKENS.get(base)[rank - 1];
    }

    public static List<Entry> forItem(ItemStack item) {
        if (item.isEmpty()) return List.of();
        var key = ForgeRegistries.ITEMS.getKey(item.getItem());
        String flags = key != null && key.getNamespace().equals("thekerllos")
                ? FLAGS.getOrDefault(key.getPath(), "") : "";
        if (flags.isEmpty()) {
            if (!EtchingTargets.isEtchable(item)) return List.of();
            flags = inferFallbackFlags(item);
        }
        final String resolvedFlags = flags;
        return ENTRIES.values().stream().filter(e -> e.accepts(resolvedFlags)).toList();
    }

    private static String inferFallbackFlags(final ItemStack stack) {
        final StringBuilder sb = new StringBuilder();
        final Item item = stack.getItem();
        if (item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem) sb.append('m');
        if (item instanceof ProjectileWeaponItem || item instanceof TridentItem) sb.append('r');
        if (stack.isDamageableItem()) sb.append('d');
        return sb.toString();
    }

    private static int[] masks(long packed) {
        int empty = (int)(packed >>> 32), positive = (int)(packed >>> 16) & 65535, trade = (int)packed & 65535;
        return new int[]{positive, 65535 ^ empty ^ positive ^ trade, trade};
    }

    private record Group(int holes, int weight, int[] masks, long[] samples) {
        int trades() {
            return Integer.bitCount(masks[2]);
        }

        int deficit(int[] total, int[] fresh) {
            int missing=0;
            for (int k=0;k<3;k++) {
                int need=Integer.bitCount(masks[k]);
                if (need>total[k]) return Integer.MAX_VALUE;
                missing+=Math.max(0,need-fresh[k]);
            }
            return missing;
        }
    }

    static int holes(RandomSource r) {
        int x=r.nextInt(100);
        for(int i=0;i<WEIGHTS.length;i++) if ((x-=WEIGHTS[i])<0) return i;
        throw new AssertionError();
    }

    private static int targetTrades(RandomSource r) {
        int x = r.nextInt(100);
        for (int i = 0; i < TRADE_WEIGHTS.length; i++) if ((x -= TRADE_WEIGHTS[i]) < 0) return i;
        throw new AssertionError();
    }

    public static String[] generate(ItemStack item, List<String> used, List<String> last, List<String> previous,
                                    int holes, RandomSource random) {
        used = used.stream().map(InscriptionRanks::base).toList();
        last = last.stream().map(InscriptionRanks::base).toList();
        previous = previous.stream().map(InscriptionRanks::base).toList();
        List<Entry> pool=new ArrayList<>(forItem(item));
        int[] total=new int[3], fresh=new int[3];
        for (Entry entry:pool) {
            int k=entry.polarity.ordinal();
            total[k]++;
            if (!used.contains(entry.id)) fresh[k]++;
        }
        int targetTrade = targetTrades(random);
        int best=Integer.MAX_VALUE, weight=0;
        Group chosen=null;
        for (Group layout:LAYOUTS) {
            if (layout.holes<holes) continue;
            int shortage=layout.deficit(total,fresh);
            if (shortage==Integer.MAX_VALUE) continue;
            int trades = layout.trades();
            int tradePenalty = Math.abs(trades - targetTrade) * 2 + (trades > targetTrade ? 1 : 0);
            int rank=(shortage*6+layout.holes)*16+tradePenalty;
            if (rank>best) continue;
            if (rank<best) { best=rank; weight=0; }
            weight+=layout.weight;
            if (random.nextInt(weight)<layout.weight) chosen=layout;
        }
        if (chosen==null) return null;
        int[] masks=masks(chosen.samples[random.nextInt(chosen.samples.length)]);
        String[] ids=new String[16];
        Arrays.fill(ids,"");
        for (int k=0;k<3;k++) {
            for (int bits=masks[k];bits!=0;bits&=bits-1) {
                boolean reuse=fresh[k]--<=0;
                int sum=0, pick=-1;
                for (int j=0;j<pool.size();j++) {
                    Entry entry=pool.get(j);
                    if (entry.polarity.ordinal()!=k || used.contains(entry.id)!=reuse) continue;
                    int w=last.contains(entry.id)?35:previous.contains(entry.id)?70:100;
                    sum+=w;
                    if (random.nextInt(sum)<w) pick=j;
                }
                ids[Integer.numberOfTrailingZeros(bits)]=pool.remove(pick).id;
            }
        }
        return ids;
    }
}
