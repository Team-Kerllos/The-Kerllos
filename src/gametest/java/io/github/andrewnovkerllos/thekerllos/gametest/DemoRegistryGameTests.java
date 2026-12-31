// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.etching.EtchingData;
import io.github.andrewnovkerllos.thekerllos.etching.InscriptionRanks;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingRuntimeEvents;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.etching.InscriptionPool;
import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * 虚无与本源仪式台注册、强制前置依赖（ldlib2 + lodestone）、双仪式阵多方块校验、
 * 调试工具无破坏空间校验与旧多槽存档迁移测试。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class DemoRegistryGameTests {
    private static void selectCells(io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity table, int count) {
        for (int n = 0; n < count; n++) {
            for (int i = 0; i < 16; i++) {
                if ((table.getButtonMask() & (1 << i)) == 0 && table.tryToggleEtchingSlot(i)) break;
            }
        }
    }

    private static ItemStack etchedSample(net.minecraft.world.item.Item item, String... ids) {
        var stack = new ItemStack(item);
        var root = stack.getOrCreateTagElement(EtchingData.TAG_ROOT);
        var list = new net.minecraft.nbt.ListTag();
        for (String id : ids) list.add(net.minecraft.nbt.StringTag.valueOf(id));
        root.put("AppliedIds", list);
        root.putInt("Used", 1);
        root.putInt("Version", 2);
        return stack;
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void rankedEtchingAndManaSync(GameTestHelper helper) {
        int[][] expected = {{600,260,100,35,5}, {480,290,150,65,15},
                {380,290,190,100,40}, {320,270,210,130,70}};
        for (int stage = 0; stage < 4; stage++) {
            int[] counts = new int[5];
            for (int ticket = 0; ticket < 1000; ticket++) counts[InscriptionRanks.roll(stage, ticket)-1]++;
            helper.assertTrue(java.util.Arrays.equals(counts, expected[stage]), "各阶段分布必须精确匹配");
        }
        String one = InscriptionPool.ranked("v3_sharp", 1);
        String four = InscriptionPool.ranked("v3_sharp", 4);
        String five = InscriptionPool.ranked("v3_sharp", 5);
        String crush = InscriptionPool.ranked("v3_crush", 3);
        var group = InscriptionRanks.groups(java.util.List.of(one, one)).get(0);
        helper.assertTrue(group.level() == 2 && group.line().getString().contains("Ⅱ")
                && group.line().getString().contains("+30%"), "同级叠加必须用两枚 v5 Ⅰ的实值");
        helper.assertTrue(InscriptionRanks.groups(java.util.List.of(four, five)).get(0).line()
                .getString().contains("Ⅸ") && InscriptionRanks.numeral(10).equals("Ⅹ"), "罗马等级显示异常");
        var sample = etchedSample(TheKerllos.KERLLOS_BLADE.get(), five, five, one, crush, crush);
        var groups = InscriptionRanks.groups(EtchingData.peekAppliedIds(sample));
        helper.assertTrue(groups.size() == 2 && groups.get(0).line().getString().contains("11")
                && groups.get(0).totals().get("melee") == 105 && groups.get(1).level() == 6
                && CastStats.of(sample).get("melee") == 245 && CastStats.of(sample).get("attack") == -62,
                "叠加显示与双参数实值必须匹配");
        var legacy = etchedSample(TheKerllos.KERLLOS_BLADE.get(), "v3_sharp", "v3_sharp@41:10", one, "blood_barter");
        helper.assertTrue(InscriptionRanks.groups(EtchingData.peekAppliedIds(legacy)).size() == 4
                && CastStats.of(legacy).get("melee") == 33 && CastStats.of(legacy).get("hpCost") == 0,
                "旧未分级与 v4/v5 刻印须保留各自原值且按版本分开显示");
        var wear = etchedSample(TheKerllos.KERLLOS_BLADE.get(), InscriptionPool.ranked("v3_brittle", 5),
                InscriptionPool.ranked("v3_glass", 5));
        int damage = EtchingRuntimeEvents.adjustDurabilityDamage(wear, 100, net.minecraft.util.RandomSource.create(435));
        helper.assertTrue(damage > 200 && damage < 300, "185% 额外磨损应包含整点和不足整点的部分");

        // 抽样校验 %（正负交换）大幅降频效果：单盘上限 4 格，综合占比应显著低于旧版 40.5%。
        var tradeRng = net.minecraft.util.RandomSource.create(20261226L);
        var testSword = new ItemStack(TheKerllos.VOID_BLADE.get());
        int totalTradeCells = 0, totalLiveCells = 0;
        for (int i = 0; i < 200; i++) {
            var b = InscriptionPool.generate(testSword, java.util.List.of(), java.util.List.of(),
                    java.util.List.of(), 3 + (i % 3), tradeRng);
            int tCount = 0;
            for (String id : b) {
                if (id.isEmpty()) continue;
                totalLiveCells++;
                if (InscriptionPool.get(id).polarity() == io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription.Polarity.TRADEOFF) {
                    tCount++;
                    totalTradeCells++;
                }
            }
            helper.assertTrue(tCount <= 4, "单盘 % 刻印不得超过 4 格，实际 " + tCount);
        }
        helper.assertTrue(totalTradeCells * 100 < totalLiveCells * 20,
                "% 刻印占比应压低至 20% 以下，实际 " + totalTradeCells + "/" + totalLiveCells);

        var state = TheKerllos.FOUR_PHASE_ETCHING_TABLE.get().defaultBlockState();
        var server = new TableEntity(BlockPos.ZERO, state);
        var client = new TableEntity(BlockPos.ZERO, state);
        for (var attr : ManaAttribute.values()) {
            helper.assertTrue(server.injectMana(attr, 2000) == 2000, "两槽充满");
            var tag = server.getUpdateTag();
            client.load(tag);
            helper.assertTrue(!tag.contains("Items") && client.getTotalMana() == 2000
                    && client.getStoredAttribute() == (attr == ManaAttribute.MANA4 ? null : attr),
                    "关窗后普通属性保色，隐藏属性不能出现在公开同步中");
            server.consumeTableMana(2000);
            client.load(server.getUpdateTag());
            helper.assertTrue(client.getStoredAttribute() == null && client.getTotalMana() == 0, "耗尽清色");
        }
        helper.succeed();
    }

    private static void verifyEtchingPool(GameTestHelper helper) {
        String[] sampleBoard = new String[16];
        sampleBoard[0] = InscriptionPool.ranked("v3_sharp", 5);
        sampleBoard[1] = InscriptionPool.ranked("v3_swift", 5);
        sampleBoard[2] = InscriptionPool.ranked("v3_crush", 4);
        sampleBoard[3] = InscriptionPool.ranked("v3_brittle", 5);
        helper.assertTrue(EtchingData.quote(sampleBoard, 3).total() == 64000
                && EtchingData.quote(sampleBoard, 7).total() == 18000
                && EtchingData.quote(sampleBoard, 15).total() == 1800, "正面、交换加价，纯负面免费");
        var sword = etchedSample(TheKerllos.DAY_NIGHT_CYCLE.get(), "v3_fury", "v3_flurry", "v3_swift");
        helper.assertTrue(Math.abs(io.github.andrewnovkerllos.thekerllos.etching.EtchingProfile.of(sword)
                .attackSpeedDelta() - 0.62) < 1e-6, "攻速应加算至 62%");
        var domain = etchedSample(TheKerllos.HEART_OF_ANCIENT_PLANTS.get(),
                "v3_extend", "v3_growth", "v3_prolong", "v3_burn", "v3_lasting");
        helper.assertTrue(CastStats.of(domain).ticks("duration", 300) == 636, "领域时长应为 31.8 秒");
        var bolt = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), 0, 0, 0);
        var bow = etchedSample(TheKerllos.FATE_CROSSBOW.get(), "v3_pierce");
        CastStats.of(bow).launch(bolt, false);
        EtchingData.clearAllForReforge(bow);
        helper.assertTrue(CastStats.from(bolt).projectile(bolt, 15, true) == 16.5F, "发射后沿用原固定伤害");
        // P0-1 回归：极端负弹射物速度（<=-100%）须保底 10% 初速而非 discard 吞毁潮汐之誓/逆命之弩。
        var slowTrident = etchedSample(TheKerllos.TIDAL_OATH.get(),
                InscriptionPool.ranked("v3_heavy_arrow", 5),
                InscriptionPool.ranked("v3_headwind", 5),
                InscriptionPool.ranked("v3_headwind", 1));
        var slowArrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), 0, 0, 0);
        slowArrow.setDeltaMovement(1.0D, 0.0D, 0.0D);
        CastStats.of(slowTrident).launch(slowArrow, false);
        helper.assertTrue(!slowArrow.isRemoved() && Math.abs(slowArrow.getDeltaMovement().x - 0.1D) < 1e-6,
                "极端负速度刻印不得提前销毁弹射物，应保底 10% 初速");
        // P2-1 / P2-2 回归：回流受实扣与全局 playerMax 双重封顶；法护Ⅳ精确赋予 22 点伤害吸收。
        var refundProbe = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "etch-refund-probe"));
        try {
            var pTag = ManaStorage.playerTag(refundProbe);
            ManaStorage.set(ManaStorage.playerMaxTag(refundProbe), ManaAttribute.MANA1, 20000);
            ManaStorage.set(pTag, ManaAttribute.MANA1, 19950);
            var overRefund = etchedSample(TheKerllos.VOID_BLADE.get(),
                    InscriptionPool.ranked("v3_refund", 5), InscriptionPool.ranked("v3_refund", 5),
                    InscriptionPool.ranked("v3_refund", 5), InscriptionPool.ranked("v3_refund", 5),
                    InscriptionPool.ranked("v3_ward", 4));
            CastStats.of(overRefund).paid(refundProbe, overRefund, ManaAttribute.MANA1, 100);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(refundProbe), ManaAttribute.MANA1) == 20000,
                    "回流刻印不得超实扣且不得突破全局 playerMax 上限");
            helper.assertTrue(Math.abs(refundProbe.getAbsorptionAmount() - 22.0F) < 1e-4F,
                    "法护Ⅳ（absorb=22）应精确赋予 22 点伤害吸收，实际=" + refundProbe.getAbsorptionAmount());
            // P2-3 回归：SoulVortexEntity 须持久化 EXTENT 半径。
            var vortex = new io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity(refundProbe);
            vortex.configure(CastStats.of(etchedSample(TheKerllos.REAPER.get(), InscriptionPool.ranked("v3_spread", 5))));
            float expectedExtent = vortex.extent();
            var vortexTag = new net.minecraft.nbt.CompoundTag();
            vortex.saveWithoutId(vortexTag);
            var restoredVortex = new io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity(
                    TheKerllos.SOUL_VORTEX.get(), helper.getLevel());
            restoredVortex.load(vortexTag);
            helper.assertTrue(Math.abs(restoredVortex.extent() - expectedExtent) < 1e-4F && expectedExtent > 15.0F,
                    "掌魂漩涡读档后必须保留刻印半径 Extent");
        } finally {
            refundProbe.discard();
        }
        // P2-6 回归：瓶装源质果汁配方必须接入魔力守恒。
        var juiceRecipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "source_fruit_juice"))
                .orElse(null);
        helper.assertTrue(juiceRecipe instanceof io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingShapelessRecipe,
                "瓶装源质果汁必须使用 ManaInheritingShapelessRecipe 接入魔力守恒");
        var old = etchedSample(TheKerllos.KERLLOS_BLADE.get(), "blood_barter", "last_stand", "victor_flow");
        var rng = net.minecraft.util.RandomSource.create(367);
        helper.assertTrue(EtchingData.ensureBoard(old, rng) && CastStats.of(old).get("hpCost") == 0,
                "旧血契不得扣血");
        var saved = old.save(new net.minecraft.nbt.CompoundTag());
        helper.assertFalse(EtchingData.ensureBoard(ItemStack.of(saved), rng), "读档不得自动换盘");
        var unknown = etchedSample(TheKerllos.REAPER.get(), "unknown_test");
        var before = unknown.copy();
        helper.assertTrue(!EtchingData.ensureBoard(unknown, rng) && !EtchingData.refreshBoard(unknown, rng)
                && ItemStack.matches(before, unknown), "未知刻印不得覆盖");
        var weapons = java.util.List.of(TheKerllos.KERLLOS_BLADE, TheKerllos.VOID_BLADE, TheKerllos.DAY_NIGHT_CYCLE,
                TheKerllos.TIDAL_OATH, TheKerllos.WIND_PERCH_BOW, TheKerllos.FATE_CROSSBOW, TheKerllos.USURPER,
                TheKerllos.REAPER, TheKerllos.HEART_OF_ANCIENT_PLANTS);
        int[] sizes = {59, 49, 43, 59, 52, 48, 46, 49, 43};
        var all = new java.util.HashSet<String>();
        var paths = new java.util.ArrayList<Integer>();
        for (int m = 1; m < 65536; m++) if (EtchingData.isSelectionValid(m)) paths.add(m);
        helper.assertTrue(paths.size() == 189, "选路数量异常");
        for (int w = 0; w < weapons.size(); w++) {
            var weapon = new ItemStack(weapons.get(w).get());
            var pool = InscriptionPool.forItem(weapon);
            helper.assertTrue(pool.size() == sizes[w], "能力过滤错误 " + weapon);
            for (var entry : pool) {
                if (all.add(entry.id())) {
                    for (int rank = 1; rank <= 5; rank++) {
                        var token = InscriptionPool.ranked(entry.id(), rank);
                        var ranked = InscriptionPool.get(token);
                        var copy = etchedSample(weapon.getItem(), token);
                        var restored = ItemStack.of(copy.save(new net.minecraft.nbt.CompoundTag()));
                        helper.assertTrue(InscriptionRanks.rank(token) == rank && !ranked.description().contains("{"),
                                "等级或描述异常 " + token);
                        ranked.values().forEach((k, v) -> helper.assertTrue(CastStats.of(restored).get(k) == v,
                                "等级实值读档错误 " + token));
                    }
                }
                var sample = weapon.copy();
                var root = sample.getOrCreateTagElement(EtchingData.TAG_ROOT);
                var list = new net.minecraft.nbt.ListTag();
                list.add(net.minecraft.nbt.StringTag.valueOf(entry.id()));
                root.put("AppliedIds", list);
                root.putInt("Used", 1);
                var stats = CastStats.of(sample);
                entry.values().forEach((k, v) -> helper.assertTrue(stats.get(k) == v, "未聚合 " + entry.id()));
            }
            for (int holes = 0; holes <= 5; holes++) {
                var empty = java.util.List.<String>of();
                var board = InscriptionPool.generate(weapon, empty, empty, empty, holes,
                        net.minecraft.util.RandomSource.create(w * 6L + holes));
                int live = 0, positive = 0, trade = 0;
                var seen = new java.util.HashSet<String>();
                for (int i = 0; i < 16; i++) {
                    if (board[i].isEmpty()) continue;
                    var entry = InscriptionPool.get(board[i]);
                    helper.assertTrue(pool.contains(entry) && seen.add(board[i]), "无效或重复候选 " + board[i]);
                    live |= 1 << i;
                    switch (entry.polarity()) {
                        case POSITIVE -> positive |= 1 << i;
                        case TRADEOFF -> trade |= 1 << i;
                        default -> { }
                    }
                }
                helper.assertTrue(seen.size() == 16 - holes && EtchingData.isConnected(live)
                        && Integer.bitCount(trade) <= 4, "空缺、连通性或 % 格数上限错误");
                int guaranteed = 0;
                for (int path : paths) {
                    if ((path & live) != path) continue;
                    int n = Integer.bitCount(path), p = Integer.bitCount(path & positive), t = Integer.bitCount(path & trade);
                    helper.assertTrue(n == 2 || (p < n && p + t > 0), "三四格出现纯正或纯负");
                    helper.assertTrue(n < 4 || p <= 2, "四格纯正面不得超过 2 格");
                    if (p == 2) guaranteed |= 1 << n;
                }
                helper.assertTrue(guaranteed == 28, "三档保底不足 " + weapon + " / " + holes);
            }
        }
        helper.assertTrue(all.size() == 72, "存在不可用刻印");
    }

    private static void clearCompactArena(final GameTestHelper helper) {
        final AABB box = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(5, 6, 5))).inflate(2);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y < 6; y++) {
                for (int z = 0; z < 5; z++) {
                    helper.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR);
                }
            }
        }
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void demoCompactTablesSuite(final GameTestHelper helper) {
        checkReforgingTables(helper); clearCompactArena(helper);
        checkReforgingTableGuiAndState(helper); clearCompactArena(helper);
        checkRitualTableOffhandBypassAndNoTileDropSafety(helper); clearCompactArena(helper);
        checkRitualTableDropsContainedItemsWhenBroken(helper); clearCompactArena(helper);
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void demoTinyRegistryAndRecipeSuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkSourcePedestalHoldsOneItem(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkMandatoryPrerequisitesAreLoadedAndRitualTableIsRegistered(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkRitualTableLoadClampsSizeAndSupportsReviveCaps(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkVoidRitualTableCraftingRecipeRequiresVoidObsidian(helper);
        helper.succeed();
    }

    private static void checkReforgingTables(final GameTestHelper helper) {
        var level = helper.getLevel();
        var rel = new BlockPos(2, 2, 2);
        var pos = helper.absolutePos(rel);
        for (var entry : java.util.List.of(TheKerllos.THREE_PHASE_ETCHING_TABLE, TheKerllos.FOUR_PHASE_ETCHING_TABLE)) {
            var block = entry.get();
            helper.setBlock(rel, block);
            var state = level.getBlockState(pos);
            var entity = level.getBlockEntity(pos);
            helper.assertTrue(entity != null && entity.getType() == TheKerllos.ETCHING_TABLE_BE.get()
                    && entity.getType().isValid(state), "蚀刻台方块实体不匹配：" + entry.getId());
            var boxes = state.getCollisionShape(level, pos).toAabbs();
            helper.assertTrue(boxes.stream().noneMatch(b -> b.intersects(new AABB(0.25, 3 / 16d, 0.25, 0.75, 10 / 16d, 0.75)))
                    && boxes.stream().anyMatch(b -> b.contains(0.5, 0.75, 0.5)), "蚀刻台中空或台面碰撞错误");
            boolean westRodPresent = boxes.stream().anyMatch(b -> b.contains(3 / 16d, 6 / 16d, 8 / 16d));
            boolean expectWestRod = entry == TheKerllos.FOUR_PHASE_ETCHING_TABLE;
            helper.assertTrue(westRodPresent == expectWestRod, "蚀刻台西侧柱身碰撞与款式不匹配：" + entry.getId());
            helper.assertTrue(boxes.stream().anyMatch(b -> b.contains(2.5 / 16d, 1.5 / 16d, 8 / 16d))
                    && boxes.stream().anyMatch(b -> b.contains(2.5 / 16d, 10 / 16d, 8 / 16d)),
                    "蚀刻台西侧柱脚与柱帽必须保留：" + entry.getId());
            var drops = net.minecraft.world.level.block.Block.getDrops(state, level, pos, entity);
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)
                    && drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1,
                    "蚀刻台采集或掉落款式错误：" + entry.getId());
        }
    }

    private static void checkReforgingTableGuiAndState(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var rel = new BlockPos(2, 2, 2);
        final var pos = helper.absolutePos(rel);
        final var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "etching-gui"));
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), player) {
            @Override
            public void send(final net.minecraft.network.protocol.Packet<?> packet) {
                // 无客户端连接，仅验证真实服务端菜单。
            }
        };
        player.setPos(Vec3.atCenterOf(pos.above()));
        try {
            // 统一后的三相与四相蚀刻台均使用双无色魔力槽与 3+36=39 槽 GUI。
            final var tables = java.util.List.of(
                    TheKerllos.THREE_PHASE_ETCHING_TABLE,
                    TheKerllos.FOUR_PHASE_ETCHING_TABLE);
            final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
            for (final var entry : tables) {
                helper.setBlock(rel, entry.get());
                final var state = level.getBlockState(pos);
                final var table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, pos);
                helper.assertTrue(table != null, "蚀刻台方块实体必须存在：" + entry.getId());
                final var variant = table.variant();
                final boolean four = entry == TheKerllos.FOUR_PHASE_ETCHING_TABLE;
                helper.assertTrue(variant.fourPhase == four,
                        "蚀刻台三相/四相标题分类错误：" + entry.getId());

                final var useResult = state.use(level, player, InteractionHand.MAIN_HAND, hit);
                final var menu = player.containerMenu;
                helper.assertTrue(useResult.consumesAction()
                                && io.github.andrewnovkerllos.thekerllos.block.EtchingTableGuiBridge.isEtchingTableMenu(menu)
                                && menu.stillValid(player)
                                && menu.slots.size() == 39,
                        "蚀刻台右键必须打开 3+36=39 槽 GUI：" + entry.getId());
                player.closeContainer();
            }

            // 验证 4×4 按钮位掩码、左右魔力槽钳制、3 槽库存持久化、防伪造 Size 与拆毁无条件掉落。
            helper.setBlock(rel, TheKerllos.FOUR_PHASE_ETCHING_TABLE.get());
            final var state = level.getBlockState(pos);
            final var table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, pos);
            helper.assertTrue(table != null, "四相蚀刻台实体必须存在");

            helper.assertTrue(table.toggleButton(0) && table.isButtonPressed(0), "第 0 号按钮应可按下");
            helper.assertTrue(table.toggleButton(15) && table.isButtonPressed(15), "第 15 号按钮应可按下");
            helper.assertFalse(table.toggleButton(0) || table.isButtonPressed(0), "再次切换第 0 号按钮应抬起");
            table.setButtonMask(0xFFFF_FFFF);
            helper.assertTrue(table.getButtonMask() == 0xFFFF, "按钮掩码必须限制在低 16 位");

            table.setManaCapacity(500);
            table.setLeftMana(999);
            table.setRightMana(-10);
            helper.assertTrue(table.getLeftMana() == 500 && table.getRightMana() == 0, "魔力读条必须钳制在 0..容量");
            table.setRightMana(234);

            table.getItems().setStackInSlot(0, new ItemStack(Items.GRASS_BLOCK, 2));
            table.getItems().setStackInSlot(1, new ItemStack(TheKerllos.KERLLOS_BLADE.get()));
            table.getItems().setStackInSlot(2, new ItemStack(Items.EMERALD, 1));
            table.setButtonMask(0b1010_0101_0000_1111);

            final var saved = table.saveWithoutMetadata();
            final var restored = new io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity(pos, state);
            restored.load(saved);
            helper.assertTrue(restored.getButtonMask() == 0b1010_0101_0000_1111
                            && restored.getManaCapacity() == 500
                            && restored.getLeftMana() == 500
                            && restored.getRightMana() == 234
                            && restored.getItems().getStackInSlot(0).is(Items.GRASS_BLOCK)
                            && restored.getItems().getStackInSlot(0).getCount() == 2
                            && restored.getItems().getStackInSlot(1).is(TheKerllos.KERLLOS_BLADE.get())
                            && restored.getItems().getStackInSlot(2).getCount() == 1,
                    "蚀刻台按钮、魔力槽与 3 槽物品必须完整持久化");

            final var forged = new net.minecraft.nbt.CompoundTag();
            final var forgedItems = new net.minecraft.nbt.CompoundTag();
            forgedItems.putInt("Size", 1);
            forged.put("Items", forgedItems);
            restored.load(forged);
            helper.assertTrue(restored.getItems().getSlots() == 3, "伪造 Size 不得缩减蚀刻台 3 槽库存");
            restored.invalidateCaps();
            restored.reviveCaps();
            helper.assertTrue(restored.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).isPresent(),
                    "reviveCaps 必须恢复蚀刻台物品能力");

            state.use(level, player, InteractionHand.MAIN_HAND, hit);
            final var openedMenu = player.containerMenu;
            helper.assertTrue(io.github.andrewnovkerllos.thekerllos.block.EtchingTableGuiBridge.isEtchingTableMenu(openedMenu)
                    && openedMenu.stillValid(player), "蚀刻台菜单应保持有效");

            final var dropBox = new AABB(pos).inflate(2.0D);
            level.getEntitiesOfClass(ItemEntity.class, dropBox).forEach(ItemEntity::discard);
            final var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
            final boolean prevRule = rule.get();
            try {
                rule.set(false, level.getServer());
                level.removeBlock(pos, false);
            } finally {
                rule.set(prevRule, level.getServer());
            }
            helper.assertFalse(openedMenu.stillValid(player), "拆毁蚀刻台后旧菜单必须失效");
            final var drops = level.getEntitiesOfClass(ItemEntity.class, dropBox);
            helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.GRASS_BLOCK) && e.getItem().getCount() == 2)
                            && drops.stream().anyMatch(e -> e.getItem().is(TheKerllos.KERLLOS_BLADE.get()))
                            && drops.stream().anyMatch(e -> e.getItem().is(Items.EMERALD) && e.getItem().getCount() == 1),
                    "doTileDrops=false 下拆毁蚀刻台必须无条件掉落 3 个槽内物品");
            drops.forEach(ItemEntity::discard);

            // 验证 M1 蚀刻核心闭环：目标判定、通用本源供能、引力法杖绑储罐、连通选路、选少更贵、刷新与机会上限。
            checkEtchingTableM1Mechanics(helper, player);
        } finally {
            player.closeContainer();
            player.discard();
        }
    }

    private static void checkEtchingTableM1Mechanics(final GameTestHelper helper,
                                                     final net.minecraft.server.level.ServerPlayer player) {
        final var level = helper.getLevel();
        final var tableRel = new BlockPos(2, 2, 2);
        final var tankRel = new BlockPos(4, 2, 2);
        final var tablePos = helper.absolutePos(tableRel);
        final var tankPos = helper.absolutePos(tankRel);
        helper.setBlock(tableRel, TheKerllos.THREE_PHASE_ETCHING_TABLE.get());
        helper.setBlock(tankRel, TheKerllos.VOID_MANA_TANK.get());
        final var table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, tablePos);
        final var tank = (io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity) level.getBlockEntity(tankPos);
        helper.assertTrue(table != null && tank != null, "蚀刻台与外部储罐必须就绪");

        // 1. 全部 9 件本模组武器（含古植之心）均可蚀刻，普通物品拒绝进入中槽。
        for (final var item : java.util.List.of(
                TheKerllos.KERLLOS_BLADE.get(), TheKerllos.VOID_BLADE.get(),
                TheKerllos.DAY_NIGHT_CYCLE.get(), TheKerllos.TIDAL_OATH.get(),
                TheKerllos.WIND_PERCH_BOW.get(), TheKerllos.FATE_CROSSBOW.get(),
                TheKerllos.USURPER.get(), TheKerllos.REAPER.get(),
                TheKerllos.HEART_OF_ANCIENT_PLANTS.get())) {
            helper.assertTrue(io.github.andrewnovkerllos.thekerllos.etching.EtchingTargets.isEtchable(new ItemStack(item)),
                    "本模组武器必须可蚀刻：" + item);
        }
        helper.assertFalse(table.getItems().isItemValid(1, new ItemStack(Items.DIAMOND_SWORD)),
                "非本模组武器不得放入中槽");

        // 2. 通用本源供能物标签左槽供能（武器不得作为左槽供能物被误吞）。
        final var crystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 4);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier.isSourceEnergyProvider(crystal),
                "本源结晶必须属于通用本源供能物");
        helper.assertFalse(table.getItems().isItemValid(0, RitualRecipe.ICE_BLADE.baseResult()),
                "带魔武器不得作为左槽供能物");
        table.getItems().setStackInSlot(0, crystal);
        for (int i = 0; i < 4; i++) {
            table.tickLeftSlotFuel();
        }
        helper.assertTrue(table.getTotalMana() == 100
                        && table.getStoredAttribute() == ManaAttribute.MANA1
                        && table.getItems().getStackInSlot(0).isEmpty(),
                "4 颗本源结晶必须向左槽充入 100 本源魔力并锁定单属性");

        // 3. 魔力归零后允许切换属性；引力法杖潜行绑定虚无储罐并安全输魔。
        table.consumeTableMana(100);
        helper.assertTrue(table.getTotalMana() == 0 && table.getStoredAttribute() == null,
                "台内魔力归零后应清空已锁定魔力种类");
        tank.fill(new net.minecraftforge.fluids.FluidStack(
                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get(), 500),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(tankPos), net.minecraft.core.Direction.UP, tankPos, false)));
        staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(tablePos), net.minecraft.core.Direction.UP, tablePos, false)));
        helper.assertTrue(tankPos.equals(table.getBoundTank()), "引力法杖潜行右键必须绑定外部魔力储罐");
        table.tickBoundTankTransfer();
        helper.assertTrue(table.getTotalMana() == 500
                        && table.getStoredAttribute() == ManaAttribute.MANA2
                        && tank.getFluid().isEmpty(),
                "绑定储罐后应在一秒批量供能内直接导入全部可用虚无魔力 500 mB");
        staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(tablePos), net.minecraft.core.Direction.UP, tablePos, false)));
        helper.assertFalse(table.hasBoundTank(), "无选定储罐时潜行右键蚀刻台应解除绑定");
        player.setShiftKeyDown(false);

        // 3b. 错误属性不得损坏机器、余额和武器。
        final var boomRel = new BlockPos(6, 2, 2);
        final var boomPos = helper.absolutePos(boomRel);
        helper.setBlock(boomRel, TheKerllos.THREE_PHASE_ETCHING_TABLE.get());
        final var boomTable = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, boomPos);
        helper.assertTrue(boomTable != null && boomTable.injectMana(ManaAttribute.MANA1, 50) == 50,
                "单属性初次注入本源应成功");
        boomTable.getItems().setStackInSlot(1, new ItemStack(TheKerllos.VOID_BLADE.get()));
        helper.assertTrue(boomTable.injectMana(ManaAttribute.MANA2, 25) == -1
                        && boomTable.injectMana(ManaAttribute.MANA4, 10) == -1
                        && boomTable.getTotalMana() == 50 && !boomTable.isRemoved()
                        && boomTable.getTargetStack().is(TheKerllos.VOID_BLADE.get()),
                "异种输入必须无损拒绝");
        boomTable.getItems().extractItem(1, 1, false);
        helper.setBlock(boomRel, net.minecraft.world.level.block.Blocks.AIR);

        // 3c. 漏斗自动化包装仅开放左槽输入且禁止抽走中槽武器；未选罐且未绑定时法杖潜行右键返回 PASS 防假挥手。
        final var cap = table.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER,
                net.minecraft.core.Direction.DOWN).orElseThrow(AssertionError::new);
        helper.assertTrue(cap.getSlots() == 1 && cap.extractItem(0, 1, false).isEmpty(),
                "蚀刻台对外 IItemHandler 必须仅开放左槽且禁止漏斗自动提取");
        final var freshStaff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, freshStaff);
        player.setShiftKeyDown(true);
        table.unbindTank();
        final var noopLink = freshStaff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(tablePos), net.minecraft.core.Direction.UP, tablePos, false)));
        helper.assertTrue(noopLink == net.minecraft.world.InteractionResult.PASS,
                "法杖未选罐且蚀刻台未绑定时潜行右键必须返回 PASS 避免客户端空挥手");

        // 3d. 非本源抽魔分支不得销毁含液虚无魔力储罐。
        table.setLeftMana(0);
        table.setRightMana(0);
        final var filledTankItem = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        final var tankNbt = new net.minecraft.nbt.CompoundTag();
        tankNbt.putString("FluidName", io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.getId().toString());
        tankNbt.putInt("Amount", 200);
        filledTankItem.getOrCreateTagElement("BlockEntityTag").put("Tank", tankNbt);
        ManaStorage.set(ManaStorage.itemTag(filledTankItem), ManaAttribute.MANA2, 25);
        table.getItems().setStackInSlot(0, filledTankItem);
        table.tickLeftSlotFuel();
        helper.assertTrue(table.getTotalMana() == 25
                        && table.getItems().getStackInSlot(0).is(TheKerllos.VOID_MANA_TANK_ITEM.get())
                        && table.getItems().getStackInSlot(0).getTagElement(ManaStorage.TAG_KEY) == null
                        && io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem.storedMana(
                                table.getItems().getStackInSlot(0)) == 200,
                "抽取含液虚无储罐附带的显式虚无魔力后不得销毁储罐本体且须清理归零的 thekerllos:mana 标签");
        // P1-2 回归：衍构魔力储罐与衍构魔力单元不得作为蚀刻台左槽一次性燃料被误吞销毁。
        var chargedTank = new ItemStack(TheKerllos.CONSTRUCTION_TANK_ITEM.get());
        ManaStorage.set(ManaStorage.itemTag(chargedTank), ManaAttribute.MANA3, 125);
        helper.assertFalse(table.getItems().isItemValid(0, chargedTank), "衍构魔力储罐不得作为左槽一次性燃料");
        helper.assertFalse(table.getItems().isItemValid(0,
                io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock.chargedCell()),
                "衍构魔力单元不得作为左槽一次性燃料");
        table.getItems().setStackInSlot(0, ItemStack.EMPTY);
        table.setLeftMana(0);
        table.setRightMana(0);

        // 4. 放入古植之心，验证 STAGE 命名（无刻印不上 STAGE，第 1/2/3/4 次依次对应 α/β/γ/ε）、棋盘极性约束、取放不重抽与连通选路规则。
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.stageLabel(0, 3).isEmpty()
                        && "STAGE α".equals(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.stageLabel(1, 3))
                        && "STAGE β".equals(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.stageLabel(2, 3))
                        && "STAGE γ".equals(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.stageLabel(3, 3))
                        && "STAGE ε".equals(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.stageLabel(4, 4)),
                "无刻印不得显示 STAGE，第 1/2/3/4 次蚀刻必须依次对应 STAGE α / β / γ / ε");
        verifyEtchingPool(helper);

        final var heart = new ItemStack(TheKerllos.HEART_OF_ANCIENT_PLANTS.get());
        ManaStorage.set(ManaStorage.itemTag(heart), ManaAttribute.MANA1, 200);
        heart.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, 2);
        table.getItems().setStackInSlot(1, heart);
        final String[] initialBoard = io.github.andrewnovkerllos.thekerllos.etching.EtchingData.peekBoardIds(table.getTargetStack());
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.hasBoard(table.getTargetStack()),
                "放入古植之心后必须立即生成 16 格通用刻印棋盘");
        var menu = EtchingData.ClientSnapshot.decode(EtchingData.encodeClientSnapshot(table.getTargetStack(), 0, false));
        helper.assertTrue(java.util.Arrays.equals(initialBoard, menu.boardIds())
                && java.util.Arrays.stream(initialBoard).allMatch(id -> id.isEmpty() || InscriptionRanks.rank(id) > 0),
                "每枚新刻印有级别且菜单同步无损");
        final var removedHeart = table.getItems().extractItem(1, 1, false);
        table.getItems().setStackInSlot(1, removedHeart);
        helper.assertTrue(java.util.Arrays.equals(initialBoard,
                        io.github.andrewnovkerllos.thekerllos.etching.EtchingData.peekBoardIds(table.getTargetStack())),
                "取出再放回不得重抽棋盘");

        helper.assertFalse(EtchingData.canToggle(1, 5) || EtchingData.canToggle(7, 1), "拒绝对角及断连撤销");
        final var other = table.new Draft();
        for (int i = 0; i < 16; i++) {
            if (initialBoard[i].isEmpty()) helper.assertFalse(other.toggle(i), "空格不可选");
        }
        selectCells(table, 2);
        helper.assertTrue(other.mask() == 0, "两份草稿必须独立");
        for (int i = 0; i < 16; i++) {
            if (table.isButtonPressed(i)) helper.assertTrue(other.toggle(i), "第二份草稿选中失败");
        }

        // 5. 满配下严格校验结晶和魔力。报价取当前真实盘，不能依赖随机等级。
        table.setManaCapacity(33000);
        var crystals = TheKerllos.DISORDER_CRYSTAL.get();
        var price = EtchingData.quote(initialBoard, table.getButtonMask());
        helper.assertTrue(price.crystals() == 24 && price.base() == 40000, "两格基础报价错误");
        table.addTableMana(price.total() - 1);
        table.getItems().setStackInSlot(0, new ItemStack(crystals, 24));
        helper.assertFalse(table.tryConfirmEtching(player), "差 1 魔力必须拒绝蚀刻");
        helper.assertTrue(table.getTotalMana() == price.total() - 1 && table.getLeftCrystalCount() == 24
                        && EtchingData.opportunitiesUsed(table.getTargetStack()) == 0, "失败不得扣费");
        table.addTableMana(51);
        table.getItems().setStackInSlot(0, new ItemStack(crystals, 23));
        helper.assertFalse(table.tryConfirmEtching(player), "差 1 枚结晶必须拒绝蚀刻");
        table.getItems().setStackInSlot(0, new ItemStack(crystals, 24));
        helper.assertTrue(table.tryConfirmEtching(player), "两格应按预览总价成功");
        helper.assertFalse(other.confirm(player) || other.mask() != 0, "旧盘草稿必须作废");
        helper.assertTrue(table.getTotalMana() == 50 && table.getLeftCrystalCount() == 0
                        && table.getButtonMask() == 0 && EtchingData.opportunitiesUsed(table.getTargetStack()) == 1
                        && EtchingData.peekAppliedIds(table.getTargetStack()).size() == 2, "两格精确扣费");

        // 6. 刷新固定一枚无序结晶与 50 魔力，不能再用草方块。
        final String[] round2Board = EtchingData.peekBoardIds(table.getTargetStack());
        helper.assertFalse(table.getItems().isItemValid(0, new ItemStack(Items.GRASS_BLOCK)), "草方块不能刷新");
        table.getItems().setStackInSlot(0, new ItemStack(crystals, 1));
        helper.assertTrue(table.tryRefreshBoard(player), "固定价刷新失败");
        helper.assertTrue(table.getTotalMana() == 0 && table.getLeftCrystalCount() == 0
                        && !java.util.Arrays.equals(round2Board, EtchingData.peekBoardIds(table.getTargetStack())),
                "刷新后必须扣费并更换棋盘");

        // 7. 三格与四格逐档验证恰好支付。
        for (int n = 3; n <= 4; n++) {
            selectCells(table, n);
            var next = EtchingData.quote(EtchingData.peekBoardIds(table.getTargetStack()), table.getButtonMask());
            helper.assertTrue(next.crystals() == (n == 3 ? 12 : 2) && next.base() == (n == 3 ? 10000 : 1000),
                    "三格或四格基础价错误");
            table.getItems().setStackInSlot(0, new ItemStack(crystals, next.crystals()));
            table.addTableMana(next.total());
            helper.assertTrue(table.tryConfirmEtching(player) && table.getTotalMana() == 0
                    && table.getLeftCrystalCount() == 0, "余额恰好支付时应全部扣尽");
        }
        helper.assertTrue(EtchingData.opportunitiesUsed(table.getTargetStack()) == 3
                        && EtchingData.peekAppliedIds(table.getTargetStack()).size() == 9,
                "三轮应写入 2+3+4 枚刻印");
        helper.assertFalse(table.tryToggleEtchingSlot(0), "机会耗尽后不得继续选格");

        // 8. 萤红结晶砂轮：方块注册/GUI/原版合并修复与去附魔/武器+果汁洗净全部刻印并重置机会/本源仪式配方核验。
        final var gsRel = new BlockPos(3, 2, 4);
        final var gsPos = helper.absolutePos(gsRel);
        helper.setBlock(gsRel, TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE.get());
        final var gsState = level.getBlockState(gsPos);
        helper.assertTrue(gsState.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE),
                "萤红结晶砂轮必须可用镐采集");
        final var gsHit = new BlockHitResult(Vec3.atCenterOf(gsPos), net.minecraft.core.Direction.UP, gsPos, false);
        final var gsUse = gsState.use(level, player, InteractionHand.MAIN_HAND, gsHit);
        helper.assertTrue(gsUse.consumesAction()
                        && io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneGuiBridge.isGrindstoneMenu(player.containerMenu)
                        && player.containerMenu.slots.size() == 39,
                "萤红结晶砂轮右键必须打开 3+36=39 槽 GUI");
        player.closeContainer();

        // 8a. 砂轮洗净刻印：保留附魔与原物品魔力 200，清零刻印与蚀刻机会。
        final var etchedWeapon = table.getTargetStack().copy();
        final var cleanse = io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(
                etchedWeapon, new ItemStack(TheKerllos.SOURCE_FRUIT_JUICE.get(), 3));
        helper.assertTrue(!cleanse.isEmpty() && cleanse.cleansing()
                        && cleanse.consumeTop() == 1 && cleanse.consumeBottom() == 1
                        && io.github.andrewnovkerllos.thekerllos.etching.EtchingData.opportunitiesUsed(cleanse.output()) == 0
                        && io.github.andrewnovkerllos.thekerllos.etching.EtchingData.peekAppliedIds(cleanse.output()).isEmpty()
                        && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                                net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, cleanse.output()) == 2
                        && ManaStorage.get(ManaStorage.peekItemTag(cleanse.output()), ManaAttribute.MANA1) == 200,
                "萤红结晶砂轮洗净刻印必须重置蚀刻机会并完整保留附魔与物品魔力");

        var inputs = new net.minecraft.world.SimpleContainer(new ItemStack(TheKerllos.SOURCE_FRUIT_JUICE.get(), 3),
                etchedWeapon.copy());
        var reversed = io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(
                inputs.getItem(0), inputs.getItem(1));
        int bottles = player.getInventory().countItem(Items.GLASS_BOTTLE);
        reversed.consumeInputs(inputs, player);
        helper.assertTrue(reversed.cleansing() && inputs.getItem(0).getCount() == 2 && inputs.getItem(1).isEmpty()
                && player.getInventory().countItem(Items.GLASS_BOTTLE) == bottles + 1, "洗净一次只扣一瓶并返一个空瓶");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(
                etchedWeapon, new ItemStack(Items.GRASS_BLOCK)).isEmpty(), "草方块不得再洗净");
        // 8b. 砂轮原版功能：合并两把受损冰之刃（+5% 耐久奖励）并剔除非诅咒附魔返还经验；
        //     校验禁止空耗两把满耐久白板、魔力超上限拦截、双蚀刻拦截/单侧保留与带诅咒附魔书结构+魔力保持。
        final var bladeA = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
        final var bladeB = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(bladeA, bladeB).isEmpty(),
                "两把满耐久无附魔同类武器不得在砂轮中空耗合并");
        bladeA.setDamageValue(150);
        bladeB.setDamageValue(160);
        bladeA.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 3);
        final var merged = io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(bladeA, bladeB);
        helper.assertTrue(!merged.isEmpty() && !merged.cleansing()
                        && merged.output().getDamageValue() < 150
                        && merged.experience() > 0
                        && net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(merged.output()).isEmpty(),
                "萤红结晶砂轮必须支持合并本模组武器耐久并剔除非诅咒附魔返还经验");

        // 魔力超上限时合并必须拦截而非静默丢魔。
        try {
            ManaStorage.setTestItemMaxOverride(100);
            final var capA = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
            final var capB = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
            capA.setDamageValue(50);
            capB.setDamageValue(50);
            ManaStorage.set(ManaStorage.itemTag(capA), ManaAttribute.MANA1, 80);
            ManaStorage.set(ManaStorage.itemTag(capB), ManaAttribute.MANA1, 80);
            helper.assertTrue(io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(capA, capB).isEmpty(),
                    "合并后总魔力超过 itemMax 时必须拦截，不得静默丢失副件魔力");
        } finally {
            ManaStorage.setTestItemMaxOverride(null);
        }

        // 带普通附魔 + 诅咒 + 魔力的附魔书：必须保留为 ENCHANTED_BOOK（StoredEnchantments）并保留魔力。
        final var cursedBook = new ItemStack(Items.ENCHANTED_BOOK);
        net.minecraft.world.item.EnchantedBookItem.addEnchantment(cursedBook,
                new net.minecraft.world.item.enchantment.EnchantmentInstance(
                        net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 4));
        net.minecraft.world.item.EnchantedBookItem.addEnchantment(cursedBook,
                new net.minecraft.world.item.enchantment.EnchantmentInstance(
                        net.minecraft.world.item.enchantment.Enchantments.VANISHING_CURSE, 1));
        ManaStorage.set(ManaStorage.itemTag(cursedBook), ManaAttribute.MANA1, 50);
        final var strippedBook = io.github.andrewnovkerllos.thekerllos.block.RedglowGrindstoneLogic.compute(
                cursedBook, ItemStack.EMPTY);
        helper.assertTrue(!strippedBook.isEmpty()
                        && strippedBook.output().is(Items.ENCHANTED_BOOK)
                        && net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(strippedBook.output())
                                .containsKey(net.minecraft.world.item.enchantment.Enchantments.VANISHING_CURSE)
                        && net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(strippedBook.output()).size() == 1
                        && ManaStorage.get(ManaStorage.peekItemTag(strippedBook.output()), ManaAttribute.MANA1) == 50,
                "带诅咒的附魔书去附魔后必须保持为附魔书、仅留诅咒并完整保留魔力");

        // 8c. 萤红结晶砂轮放置/挖回全生命周期保留 2050 点本源魔力 + 本源仪式配方校验。
        final var ritualGrindstone = RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE.baseResult();
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(ritualGrindstone), ManaAttribute.MANA1) == 2050,
                "萤红结晶砂轮仪式标准成品应携带 2050 本源");
        gsState.getBlock().setPlacedBy(level, gsPos, gsState, player, ritualGrindstone);
        final var gsBe = level.getBlockEntity(gsPos);
        helper.assertTrue(gsBe instanceof io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneBlock.GrindstoneEntity gbe
                        && ManaStorage.get(gbe.getItemMana(), ManaAttribute.MANA1) == 2050,
                "放置萤红结晶砂轮后方块实体必须记录 2050 本源");
        final var lootDrops = gsState.getDrops(new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(gsPos))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, new ItemStack(Items.DIAMOND_PICKAXE))
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, gsBe));
        helper.assertTrue(lootDrops.size() == 1
                        && lootDrops.get(0).is(TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(lootDrops.get(0)), ManaAttribute.MANA1) == 2050,
                "挖回萤红结晶砂轮必须通过战利品表完整还原 2050 点本源魔力");

        // 8d. 耐久 Mixin 校验：坚固框架只在真实 hurt 时减免（绝不反向修复已有损耗）。
        final var sturdySword = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
        sturdySword.setDamageValue(50);
        final var etchTag = sturdySword.getOrCreateTagElement(io.github.andrewnovkerllos.thekerllos.etching.EtchingData.TAG_ROOT);
        final var appliedList = new net.minecraft.nbt.ListTag();
        appliedList.add(net.minecraft.nbt.StringTag.valueOf("sturdy_frame"));
        appliedList.add(net.minecraft.nbt.StringTag.valueOf("sturdy_frame"));
        appliedList.add(net.minecraft.nbt.StringTag.valueOf("sturdy_frame"));
        etchTag.put("AppliedIds", appliedList);
        etchTag.putInt("Used", 1);
        for (int k = 0; k < 20; k++) {
            final int adj = io.github.andrewnovkerllos.thekerllos.etching.EtchingRuntimeEvents
                    .adjustDurabilityDamage(sturdySword, 1, level.random);
            helper.assertTrue(adj == 0 || adj == 1, "坚固框架耐久调整结果只能为 0 或 1，不得为负值回修耐久");
        }
        sturdySword.hurt(1, level.random, null);
        helper.assertTrue(sturdySword.getDamageValue() >= 50, "坚固框架调用 ItemStack.hurt 不得使损伤值低于初始值 50");

        helper.assertTrue(RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE.source()
                        && RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE.cost() == 50
                        && RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE.result() == TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get()
                        && RitualRecipe.ALL.contains(RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE),
                "萤红结晶砂轮本源仪式配方必须注册且耗魔 50（2 颗本源结晶）");

        // 8e. 萤红结晶砂轮三态放置（地板/贴墙/吸顶）与旋转碰撞箱校验。
        final var gsBlock = TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE.get();
        helper.assertTrue(gsState.getValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE)
                        == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR
                        && gsState.getValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING)
                        == net.minecraft.core.Direction.NORTH,
                "萤红结晶砂轮默认状态必须保持 FLOOR + NORTH 以兼容旧存档");
        for (final var attachFace : net.minecraft.world.level.block.state.properties.AttachFace.values()) {
            for (final var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                final var variantState = gsBlock.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE, attachFace)
                        .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING, dir);
                helper.assertTrue(variantState.canSurvive(level, gsPos),
                        "萤红结晶砂轮在 " + attachFace + "/" + dir + " 形态下必须可悬空存活（与原版砂轮一致）");
                final var bounds = variantState.getShape(level, gsPos).bounds();
                helper.assertTrue(bounds.getXsize() > 0.5d && bounds.getYsize() > 0.5d && bounds.getZsize() > 0.5d,
                        "萤红结晶砂轮在 " + attachFace + "/" + dir + " 形态下必须具有有效碰撞箱");
            }
        }
        final var wallNorthBounds = gsBlock.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                        net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                        net.minecraft.core.Direction.NORTH)
                .getShape(level, gsPos).bounds();
        final var wallEastBounds = gsBlock.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                        net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                        net.minecraft.core.Direction.EAST)
                .getShape(level, gsPos).bounds();
        final var ceilingBounds = gsBlock.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                        net.minecraft.world.level.block.state.properties.AttachFace.CEILING)
                .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                        net.minecraft.core.Direction.NORTH)
                .getShape(level, gsPos).bounds();
        helper.assertTrue(Math.abs(wallNorthBounds.maxZ - 1.0d) < 1e-6 && Math.abs(wallNorthBounds.minZ) < 1e-6
                        && Math.abs(wallEastBounds.minX) < 1e-6 && Math.abs(wallEastBounds.maxX - 1.0d) < 1e-6
                        && Math.abs(ceilingBounds.maxY - 1.0d) < 1e-6 && Math.abs(ceilingBounds.minY) < 1e-6,
                "萤红结晶砂轮贴墙/吸顶碰撞箱旋转边界必须与方块模型严格对齐");
        final var wallSupportRel = gsRel.west();
        final var ceilingSupportRel = gsRel.above();
        helper.setBlock(wallSupportRel, net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(ceilingSupportRel, net.minecraft.world.level.block.Blocks.STONE);
        final var wallPlaceCtx = new net.minecraft.world.item.context.BlockPlaceContext(
                player, InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get()),
                new BlockHitResult(Vec3.atCenterOf(gsPos), net.minecraft.core.Direction.EAST, gsPos.west(), false));
        final var wallPlaced = gsBlock.getStateForPlacement(wallPlaceCtx);
        final var ceilingPlaceCtx = new net.minecraft.world.item.context.BlockPlaceContext(
                player, InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get()),
                new BlockHitResult(Vec3.atCenterOf(gsPos), net.minecraft.core.Direction.DOWN, gsPos.above(), false));
        final var ceilingPlaced = gsBlock.getStateForPlacement(ceilingPlaceCtx);
        helper.assertTrue(wallPlaced != null
                        && wallPlaced.getValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE)
                        == net.minecraft.world.level.block.state.properties.AttachFace.WALL
                        && wallPlaced.getValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING)
                        == net.minecraft.core.Direction.EAST
                        && ceilingPlaced != null
                        && ceilingPlaced.getValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE)
                        == net.minecraft.world.level.block.state.properties.AttachFace.CEILING,
                "点击实心侧墙应放置为 WALL 形态，点击实心方块底面应放置为 CEILING 形态");
        helper.setBlock(wallSupportRel, net.minecraft.world.level.block.Blocks.AIR);
        helper.setBlock(ceilingSupportRel, net.minecraft.world.level.block.Blocks.AIR);

        helper.setBlock(gsRel, net.minecraft.world.level.block.Blocks.AIR);
        helper.setBlock(tankRel, net.minecraft.world.level.block.Blocks.AIR);
        helper.setBlock(tableRel, net.minecraft.world.level.block.Blocks.AIR);
    }

    private DemoRegistryGameTests() {
    }

    @GameTest(template = "small_arena", timeoutTicks = 25)
    public static void sourceBladeRitual(final GameTestHelper helper) {
        runBladeRitual(helper, false);
    }

    @GameTest(template = "small_arena", timeoutTicks = 25)
    public static void replacedPedestalCancelsRitual(final GameTestHelper helper) {
        runBladeRitual(helper, true);
    }

    private static void checkRitualTableOffhandBypassAndNoTileDropSafety(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        helper.setBlock(rel, DemoRegistry.SOURCE_TABLE.get());
        final var table = DemoCraftingBlockEntity.at(level, pos);
        helper.assertTrue(table != null, "本源仪式台方块实体必须存在");

        // 通过 NBT 置入已完成成品与中央槽原料，验证副手持物不阻断取物且主手持法杖不被误劫持。
        final var tag = table.saveWithoutMetadata();
        tag.put("Product", new ItemStack(TheKerllos.KERLLOS_BLADE.get()).save(new net.minecraft.nbt.CompoundTag()));
        tag.putInt("Remaining", 0);
        table.load(tag);
        table.getItems().setStackInSlot(4, new ItemStack(Items.DIAMOND_SWORD));
        helper.assertTrue(table.getResult().is(TheKerllos.KERLLOS_BLADE.get()), "仪式台应持有待取成品");

        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ritual-offhand"));
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);

        final var emptyMainEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        MinecraftForge.EVENT_BUS.post(emptyMainEvent);
        helper.assertTrue(emptyMainEvent.getUseBlock() == Event.Result.ALLOW,
                "主手空手且副手持盾牌潜行右键已有成品的仪式台时，必须放行方块交互");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.GRAVITY_STAFF.get()));
        final var staffMainEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        MinecraftForge.EVENT_BUS.post(staffMainEvent);
        helper.assertTrue(staffMainEvent.getUseBlock() != Event.Result.ALLOW,
                "主手持引力法杖潜行右键仪式台不得被取物事件劫持");

        // 同步关闭 doTileDrops 并拆毁仪式台，确认槽内物品与待取成品均正常掉落。
        final var dropBox = new AABB(pos).inflate(2.0d);
        level.getEntitiesOfClass(ItemEntity.class, dropBox).forEach(ItemEntity::discard);
        final var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        final boolean previous = rule.get();
        try {
            rule.set(false, level.getServer());
            level.removeBlock(pos, false);
        } finally {
            rule.set(previous, level.getServer());
        }
        final var drops = level.getEntitiesOfClass(ItemEntity.class, dropBox);
        helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(TheKerllos.KERLLOS_BLADE.get()))
                        && drops.stream().anyMatch(e -> e.getItem().is(Items.DIAMOND_SWORD)),
                "doTileDrops=false 下拆毁仪式台必须完整掉出中央槽物品与成品");
        drops.forEach(ItemEntity::discard);
    }

    @GameTest(template = "small_arena", timeoutTicks = 25)
    public static void sourceCarrierAndIngredientManaConservation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建本源阵");
        var table = DemoCraftingBlockEntity.at(level, pos);
        var grid = table.getItems();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ritual-mana"));
        player.setShiftKeyDown(true);
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA1, 25);
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA3, 17);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var ring = SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS;
        for (int i = 0; i < ring.length; i++) {
            var shard = new ItemStack(TheKerllos.ICE_SHARD.get());
            if (i == 0) ManaStorage.set(ManaStorage.itemTag(shard), ManaAttribute.MANA3, 7);
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(ring[i])).setHeld(shard);
        }
        for (int slot : new int[]{1, 3, 5, 7}) grid.setStackInSlot(slot, new ItemStack(Items.BLUE_ICE, 2));
        for (int slot : new int[]{0, 2, 6, 8}) {
            grid.setStackInSlot(slot, new ItemStack(TheKerllos.FROST_STEEL_INGOT.get(), 2));
        }
        ManaStorage.set(ManaStorage.itemTag(grid.getStackInSlot(1)), ManaAttribute.MANA1, 6);
        ManaStorage.set(ManaStorage.itemTag(grid.getStackInSlot(0)), ManaAttribute.MANA1, 100);
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        ManaStorage.set(ManaStorage.itemTag(sword), ManaAttribute.MANA2, 13);
        ManaStorage.set(ManaStorage.itemTag(sword), ManaAttribute.MANA4, 3);
        grid.setStackInSlot(4, sword);
        var corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
        var type = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get();
        var excluded = type.getBlockEntity(level, pos.offset(corners[0]));
        var spare = staff.copy();
        ManaStorage.set(ManaStorage.itemTag(spare), ManaAttribute.MANA1, 30);
        excluded.setHeld(spare.copy());
        var totals = new long[4];
        ManaConservation.addItemMana(totals, spare);
        helper.assertTrue(java.util.Arrays.equals(totals, new long[4]), "法杖余额与附带属性均不参与材料继承");
        var a = type.getBlockEntity(level, pos.offset(corners[1]));
        var b = type.getBlockEntity(level, pos.offset(corners[2]));
        var c = type.getBlockEntity(level, pos.offset(corners[3]));
        var apple = new ItemStack(Items.APPLE);
        ManaStorage.set(ManaStorage.itemTag(apple), ManaAttribute.MANA1, 40);
        a.setHeld(apple);
        var tool = new ItemStack(Items.IRON_PICKAXE);
        ManaStorage.set(ManaStorage.itemTag(tool), ManaAttribute.MANA1, 30);
        ManaStorage.set(ManaStorage.itemTag(tool), ManaAttribute.MANA2, 90);
        b.setHeld(tool);
        use.run();
        helper.assertTrue(!table.isBusy() && !a.isLocked() && ItemStack.matches(a.getHeld(), apple)
                && ItemStack.matches(b.getHeld(), tool) && ItemStack.matches(excluded.getHeld(), spare)
                && ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA1) == 25,
                "异属性与四角法杖的 30 本源均不能补差，预检失败不扣费");
        var dust = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
        ManaStorage.set(ManaStorage.itemTag(dust), ManaAttribute.MANA1, 500);
        c.setHeld(dust);
        ManaStorage.set(ManaStorage.itemTag(sword), ManaAttribute.MANA1, Integer.MAX_VALUE);
        use.run();
        helper.assertTrue(!table.isBusy() && ItemStack.matches(c.getHeld(), dust), "产物溢出须在扣费前拒绝");
        ManaStorage.set(ManaStorage.itemTag(sword), ManaAttribute.MANA1, 2);
        use.run();
        helper.assertTrue(table.isBusy() && ItemStack.matches(c.getHeld(), dust)
                && ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA1) == 20
                && ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA3) == 17
                && grid.getStackInSlot(1).getCount() == 1
                && ManaStorage.get(ManaStorage.peekItemTag(grid.getStackInSlot(1)), ManaAttribute.MANA1) == 6
                && grid.getStackInSlot(0).getCount() == 1
                && ManaStorage.get(ManaStorage.peekItemTag(grid.getStackInSlot(0)), ManaAttribute.MANA1) == 100,
                "三座即可供魔，余料保持原值");
        table.load(table.saveWithoutMetadata());
        c.load(c.saveWithoutMetadata());
        io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            var output = ManaStorage.peekItemTag(table.getResult());
            helper.assertTrue(table.getResult().is(TheKerllos.KERLLOS_BLADE.get())
                    && ManaStorage.get(output, ManaAttribute.MANA1) == 208
                    && ManaStorage.get(output, ManaAttribute.MANA2) == 13
                    && ManaStorage.get(output, ManaAttribute.MANA3) == 7
                    && ManaStorage.get(output, ManaAttribute.MANA4) == 3, "供魔与实际消耗的材料逐属性转入成品");
            helper.assertTrue(ManaStorage.total(output) == 231 && ItemStack.matches(excluded.getHeld(), spare),
                    "四角实付 100 加材料 131，启动费、两根法杖余额和余料均不计入成品");
            var visible = ManaTooltipText.visibleAttributes(output, false);
            var lines = ManaTooltipText.buildLines(output, false);
            helper.assertTrue(visible.equals(java.util.List.of(ManaAttribute.MANA1, ManaAttribute.MANA2, ManaAttribute.MANA3))
                    && lines.size() == 3 && lines.get(0).getString().equals("本源之力:208")
                    && lines.get(1).getString().equals("虚无之力:13") && lines.get(2).getString().equals("衍构之力:7")
                    && ManaTooltipText.visibleAttributes(output, true).size() == 4
                    && ManaTooltipText.buildLines(output, true).get(3).getString().equals("第四态之力:3"),
                    "冰之刃的边框与数值必须按相同顺序过滤第四态");
            helper.assertTrue(a.getHeld().isEmpty() && b.getHeld().is(Items.IRON_PICKAXE)
                    && ManaStorage.get(ManaStorage.peekItemTag(b.getHeld()), ManaAttribute.MANA1) == 0
                    && ManaStorage.get(ManaStorage.peekItemTag(b.getHeld()), ManaAttribute.MANA2) == 90
                    && ManaStorage.get(ManaStorage.peekItemTag(c.getHeld()), ManaAttribute.MANA1) == 470,
                    "耗尽销毁，混合属性与余量保留");
            helper.succeed();
        });
    }

    private static void runBladeRitual(GameTestHelper helper, boolean replace) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "应能搭建本源阵");
        var table = DemoCraftingBlockEntity.at(level, pos);
        var grid = table.getItems();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ritual"));
        player.setShiftKeyDown(true);
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var mana = ManaStorage.itemTag(staff);
        ManaStorage.set(mana, ManaAttribute.MANA1, 10);
        for (var offset : SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset))
                    .setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        }
        for (int slot : new int[]{1, 3, 5, 7}) grid.setStackInSlot(slot, new ItemStack(Items.BLUE_ICE, 2));
        for (int slot : new int[]{0, 2, 6, 8}) {
            grid.setStackInSlot(slot, new ItemStack(TheKerllos.FROST_STEEL_INGOT.get(), 2));
        }
        grid.setStackInSlot(4, new ItemStack(Items.DIAMOND_SWORD));
        use.run();
        helper.assertTrue(!table.isBusy() && grid.getStackInSlot(4).is(Items.DIAMOND_SWORD), "四角供魔不足不得启动");
        for (var offset : SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset))
                    .setHeld(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        }
        var steel = grid.extractItem(0, 2, false);
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(mana, ManaAttribute.MANA1) == 10,
                "缺少一格冰霜钢锭时不得启动或扣费");
        grid.setStackInSlot(0, grid.extractItem(4, 1, false));
        grid.setStackInSlot(4, steel);
        use.run();
        helper.assertTrue(!table.isBusy(), "剑与冰霜钢锭互换位置不得启动");
        final var sword = grid.extractItem(0, 1, false);
        grid.setStackInSlot(0, grid.extractItem(4, 2, false));
        grid.setStackInSlot(4, sword);
        ManaStorage.set(mana, ManaAttribute.MANA2, 25);
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(mana, ManaAttribute.MANA1) == 10, "虚无法杖不得启动");
        mana.remove(ManaAttribute.MANA2.id());
        use.run();
        use.run();
        helper.assertTrue(table.isBusy() && table.getResult().isEmpty()
                && ManaStorage.get(mana, ManaAttribute.MANA1) == 5 && GravityStaffItem.modelForm(staff) == 0.5F
                && grid.getStackInSlot(4).isEmpty() && grid.getStackInSlot(1).getCount() == 1, "只结算一次");
        for (int slot : new int[]{0, 2, 6, 8}) {
            helper.assertTrue(grid.getStackInSlot(slot).is(TheKerllos.FROST_STEEL_INGOT.get())
                    && grid.getStackInSlot(slot).getCount() == 1, "四个核心斜角各消耗一枚冰霜钢锭");
        }
        for (var offsets : new BlockPos[][]{SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS,
                SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS}) {
            for (var offset : offsets) {
                var target = pos.offset(offset);
                var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, target);
                pedestal.load(pedestal.saveWithoutMetadata());
                level.getBlockState(target).use(level, player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(target), net.minecraft.core.Direction.UP, target, false));
                helper.assertTrue(pedestal.isLocked() && pedestal.getHeld().is(offsets ==
                        SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS
                        ? TheKerllos.ICE_SHARD.get() : TheKerllos.SOURCE_CRYSTAL.get()), "仪式期间不得取下基座材料");
            }
        }
        io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 48);
        helper.runAfterDelay(2, () -> {
            table.load(table.saveWithoutMetadata());
            helper.assertTrue(table.isBusy() && table.getResult().isEmpty(), "重载后应继续计时");
            if (replace) {
                var target = pos.offset(SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS[0]);
                level.removeBlock(target, false);
                level.setBlockAndUpdate(target, TheKerllos.SOURCE_RITUAL_PEDESTAL.get().defaultBlockState());
            }
            io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 46);
            helper.runAfterDelay(6, () -> {
                if (replace) {
                    var corner = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level,
                            pos.offset(SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS[0]));
                    helper.assertTrue(!table.isBusy() && table.getResult().isEmpty()
                            && !corner.isLocked() && corner.getHeld().is(TheKerllos.SOURCE_CRYSTAL.get()),
                            "拆换基座应取消合成，保留并解锁其余材料");
                    helper.succeed();
                    return;
                }
                for (var offsets : new BlockPos[][]{SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS,
                        SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS}) {
                    for (var offset : offsets) {
                        var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                        helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "完成时消耗材料并解锁");
                    }
                }
                helper.assertTrue(table.getResult().is(TheKerllos.KERLLOS_BLADE.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(table.getResult()), ManaAttribute.MANA1) == 100,
                        "五秒后展示带 100 本源魔力的冰之刃");
                helper.assertTrue(ItemStack.matches(table.getResult(), RitualRecipe.ICE_BLADE.baseResult()),
                        "创造栏与 JEI 的冰之刃样品应与普通材料的仪式成品一致");
                var expected = table.getResult().copy();
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit);
                helper.assertTrue(table.getResult().isEmpty()
                        && player.getInventory().contains(expected), "潜行空手取回");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void dayNightCycleSourceRitualChecksLayoutAndCost(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "应能搭建本源阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var grid = table.getItems();
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "daynight-ritual"));
        player.setShiftKeyDown(true);
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        final Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        final var mana = ManaStorage.itemTag(staff);
        ManaStorage.set(mana, ManaAttribute.MANA1, 10);

        // 中央九宫格：左下钻石剑，正中与右上同辉锭，其余六格本源结晶。
        grid.setStackInSlot(0, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(1, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(2, RitualRecipe.displayIngredient(TheKerllos.CONFLUENCE_INGOT.get()));
        grid.setStackInSlot(3, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(4, RitualRecipe.displayIngredient(TheKerllos.CONFLUENCE_INGOT.get()));
        grid.setStackInSlot(5, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(6, new ItemStack(Items.DIAMOND_SWORD));
        grid.setStackInSlot(7, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(8, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));

        // 外围四向各两个时钟、一个阳光传感器（阳光传感器位于三格中间第 2 格）。
        final var outerOffsets = SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS;
        final int[] detectorIndices = {1, 5, 6, 10};
        for (int i = 0; i < outerOffsets.length; i++) {
            final int idx = i;
            final boolean isDetector = java.util.Arrays.stream(detectorIndices).anyMatch(d -> d == idx);
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[i]))
                    .setHeld(new ItemStack(isDetector ? Items.DAYLIGHT_DETECTOR : Items.CLOCK));
        }

        // 先放 3 枚充能萤红混合粉 + 1 件 499 本源载体，共 1999，不足 2000 必须拒绝启动。
        final var corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
        for (int i = 0; i < 3; i++) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[i]))
                    .setHeld(io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity.createChargedDust());
        }
        final var almostDust = new ItemStack(Items.STICK);
        ManaStorage.set(ManaStorage.itemTag(almostDust), ManaAttribute.MANA1, 499);
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[3])).setHeld(almostDust);
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(mana, ManaAttribute.MANA1) == 10,
                "四角本源不足 2000 时不得启动或扣费");

        // 补满第 4 枚充能萤红混合粉（共 2000 本源）。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[3]))
                .setHeld(io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity.createChargedDust());

        // 先将传感器换成时钟，验证数量错误会拒绝。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[1]))
                .setHeld(new ItemStack(Items.CLOCK));
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(mana, ManaAttribute.MANA1) == 10,
                "外围材料数量不符时不得启动或扣费");

        // 在另一格补回阳光传感器，偏离 JEI 的示例摆法也应成功。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[0]))
                .setHeld(new ItemStack(Items.DAYLIGHT_DETECTOR));
        use.run();
        helper.assertTrue(table.isBusy() && ManaStorage.get(mana, ManaAttribute.MANA1) == 5,
                "昼夜轮生本源仪式应成功启动并仅扣除法杖 5 点本源");

        io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            for (var offset : outerOffsets) {
                var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "完成时消耗外围材料并解锁");
            }
            for (var offset : corners) {
                var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "4 个充能萤红混合粉耗尽销毁");
            }
            final var result = table.getResult();
            helper.assertTrue(result.is(TheKerllos.DAY_NIGHT_CYCLE.get())
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA1) == 3150,
                    "昼夜轮生成品应携带 2000 供魔 + 2×500 同辉锭 + 6×25 本源结晶 = 3150 本源");
            helper.assertTrue(ItemStack.matches(result, RitualRecipe.DAY_NIGHT_CYCLE.baseResult())
                            && ManaTooltipText.isManaFrameWeapon(result)
                            && ManaTooltipText.buildLines(ManaStorage.peekItemTag(result)).get(0).getString().endsWith("3150"),
                    "昼夜轮生样品与实际成品一致，悬浮窗应显示 3150 本源");
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void sourceTableRequiresFormedArrayAndMapsCardinalPedestals(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos local = new BlockPos(7, 4, 7);
        final BlockPos pos = helper.absolutePos(local);
        helper.setBlock(local, DemoRegistry.SOURCE_TABLE.get());
        final var state = level.getBlockState(pos);
        final var table = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(level, pos);
        helper.assertTrue(table != null && table.isSource() && table.getItems().getSlots() == 9,
                "本源台自身存储应为中央 9 格");
        final var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "source-table"));
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), player) {
            @Override
            public void send(final net.minecraft.network.protocol.Packet<?> packet) {
                // 无客户端连接，仅检查真实服务端菜单。
            }
        };
        player.setPos(Vec3.atCenterOf(pos.above()));
        try {
            // 未成阵时拒绝打开 GUI。
            final var unformedUse = state.use(level, player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
            helper.assertTrue(unformedUse == InteractionResult.CONSUME
                            && !io.github.andrewnovkerllos.thekerllos.demo.DemoGuiBridge.isRitualTableMenu(player.containerMenu),
                    "未成阵时本源仪式台必须拒绝打开 GUI");

            // 搭建完整本源仪式阵并放入 12 座十字轴基座物品与 4 座角落基座物品。
            final var build = io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                    .buildInWorld(level, pos);
            helper.assertTrue(build.success(), "空旷空间搭建本源仪式阵应成功");

            final BlockPos[] mapped = io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                    .MAPPED_PEDESTAL_OFFSETS;
            final BlockPos[] corners = io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                    .CORNER_PEDESTAL_OFFSETS;
            for (int i = 0; i < mapped.length; i++) {
                final var ped = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get()
                        .getBlockEntity(level, pos.offset(mapped[i]));
                helper.assertTrue(ped != null, "十字轴基座方块实体必须存在");
                ped.setHeld(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, i + 1));
            }
            for (final BlockPos corner : corners) {
                final var ped = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get()
                        .getBlockEntity(level, pos.offset(corner));
                helper.assertTrue(ped != null, "角落基座方块实体必须存在");
                ped.setHeld(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 1));
            }

            state.use(level, player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
            final var menu = player.containerMenu;
            helper.assertTrue(io.github.andrewnovkerllos.thekerllos.demo.DemoGuiBridge.isRitualTableMenu(menu)
                    && menu.stillValid(player) && menu.slots.size() == 57, "成阵后应打开 21 格与玩家背包（共 57 槽）");

            // 3/5/5/5/3 行序中，中央 9 格槽号为 {4,5,6,9,10,11,14,15,16}，其余 12 格为只读映射槽。
            final int[] innerMenuSlots = {4, 5, 6, 9, 10, 11, 14, 15, 16};
            final int[] outerMenuSlots = {0, 1, 2, 3, 7, 8, 12, 13, 17, 18, 19, 20};
            for (int i = 0; i < outerMenuSlots.length; i++) {
                final var slot = menu.getSlot(outerMenuSlots[i]);
                helper.assertTrue(slot.getItem().is(net.minecraft.world.item.Items.AMETHYST_SHARD)
                                && slot.getItem().getCount() == i + 1,
                        "外圈只读槽 " + outerMenuSlots[i] + " 应精确镜像对应十字轴基座物品");
                helper.assertFalse(slot.mayPlace(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)),
                        "外圈映射槽必须禁止放入");
                helper.assertFalse(slot.mayPickup(player), "外圈映射槽必须禁止拿取");
                helper.assertFalse(slot.allowModification(player), "外圈映射槽必须禁止交互修改");
                slot.set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
                helper.assertTrue(slot.getItem().is(net.minecraft.world.item.Items.AMETHYST_SHARD),
                        "写入外圈只读槽必须被忽略且不影响基座");
            }
            // 四角基座的金锭不得出现在 21 格中。
            for (int i = 0; i < 21; i++) {
                helper.assertFalse(menu.getSlot(i).getItem().is(net.minecraft.world.item.Items.GOLD_INGOT),
                        "四角基座物品不应映射到 GUI 任何槽位");
            }
            // 中央 9 格可正常存取与存档持久化。
            for (int i = 0; i < innerMenuSlots.length; i++) {
                menu.getSlot(innerMenuSlots[i]).set(
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.QUARTZ, i + 1));
            }
            final var saved = table.saveWithoutMetadata();
            final var restored = new io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity(pos, state);
            restored.load(saved);
            for (int i = 0; i < 9; i++) {
                helper.assertTrue(restored.getItems().getStackInSlot(i).getCount() == i + 1, "中央 9 格存档错位 " + i);
            }
            // 拆除仪式台后旧界面失效并返还中央 9 格（1+..+9 = 45）。
            level.removeBlock(pos, false);
            helper.assertTrue(!menu.stillValid(player), "拆除后旧界面必须失效");
            final var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(1.5d),
                    e -> e.getItem().is(net.minecraft.world.item.Items.QUARTZ));
            helper.assertTrue(drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 45, "应返还全部中央 9 格物品");
            drops.forEach(net.minecraft.world.entity.Entity::discard);
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.succeed();
    }

    private static void checkSourcePedestalHoldsOneItem(final GameTestHelper helper) {
        final BlockPos local = new BlockPos(0, 1, 0);
        final BlockPos pos = helper.absolutePos(local);
        helper.setBlock(local, TheKerllos.SOURCE_RITUAL_PEDESTAL.get());
        final var level = helper.getLevel();
        final var state = level.getBlockState(pos);
        final var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos);
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "source-pedestal"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.EMERALD, 2));
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        state.use(level, player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(pedestal != null && pedestal.getHeld().getCount() == 1
                && player.getMainHandItem().getCount() == 1, "本源基座应只取一件物品");
        player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        state.use(level, player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(pedestal.getHeld().isEmpty() && player.getInventory().countItem(
                net.minecraft.world.item.Items.EMERALD) == 1, "潜行取回基座物品");
        player.discard();
    }

    private static void checkMandatoryPrerequisitesAreLoadedAndRitualTableIsRegistered(final GameTestHelper helper) {
        helper.assertTrue(ModList.get().isLoaded("ldlib2"),
                "Mandatory prerequisite ldlib2 must be loaded");
        helper.assertTrue(ModList.get().isLoaded("lodestone"),
                "Mandatory prerequisite lodestone must be loaded");

        final var modInfo = ModList.get().getModContainerById(TheKerllos.MODID)
                .orElseThrow().getModInfo();
        final boolean ldlibMandatory = modInfo.getDependencies().stream()
                .anyMatch(dep -> "ldlib2".equals(dep.getModId()) && dep.isMandatory());
        final boolean lodestoneMandatory = modInfo.getDependencies().stream()
                .anyMatch(dep -> "lodestone".equals(dep.getModId()) && dep.isMandatory());
        helper.assertTrue(ldlibMandatory, "mods.toml must declare ldlib2 as a mandatory dependency");
        helper.assertTrue(lodestoneMandatory, "mods.toml must declare lodestone as a mandatory dependency");

        helper.assertTrue(ForgeRegistries.BLOCKS.containsKey(
                        new ResourceLocation(TheKerllos.MODID, "void_ritual_table")),
                "The ritual table block must be registered");
        helper.assertTrue(ForgeRegistries.ITEMS.containsKey(
                        new ResourceLocation(TheKerllos.MODID, "void_ritual_table")),
                "The ritual table item must be registered");

        // Unformed ritual table must reject GUI opening cleanly.
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), DemoRegistry.DEMO_BLOCK.get());
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "demo-registry-test"));
        final InteractionResult result = DemoRegistry.DEMO_BLOCK.get().use(
                helper.getBlockState(new BlockPos(0, 1, 0)), helper.getLevel(), pos, player,
                InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(pos.getX() + 0.5d,
                        pos.getY() + 0.5d, pos.getZ() + 0.5d),
                        net.minecraft.core.Direction.UP, pos, false));
        helper.assertTrue(result == InteractionResult.CONSUME,
                "Unformed ritual table must return CONSUME and refuse to open GUI");
        player.discard();
    }

    private static void checkRitualTableDropsContainedItemsWhenBroken(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), DemoRegistry.DEMO_BLOCK.get());
        final var be = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), pos);
        helper.assertTrue(be != null, "Ritual table must expose its block entity");
        be.getItems().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        be.getItems().setStackInSlot(8, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 2));

        helper.getLevel().removeBlock(pos, false);

        final var drops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0d));
        helper.assertTrue(drops.stream().anyMatch(e ->
                        e.getItem().is(net.minecraft.world.item.Items.DIAMOND) && e.getItem().getCount() == 3),
                "Breaking the ritual table must drop slot 0 items");
        helper.assertTrue(drops.stream().anyMatch(e ->
                        e.getItem().is(net.minecraft.world.item.Items.EMERALD) && e.getItem().getCount() == 2),
                "Breaking the ritual table must drop slot 8 items");
        drops.forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static void checkRitualTableLoadClampsSizeAndSupportsReviveCaps(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), DemoRegistry.DEMO_BLOCK.get());
        final var be = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), pos);
        helper.assertTrue(be != null, "Ritual table must expose its block entity");

        final net.minecraft.nbt.CompoundTag forged = new net.minecraft.nbt.CompoundTag();
        final net.minecraft.nbt.CompoundTag itemsTag = new net.minecraft.nbt.CompoundTag();
        itemsTag.putInt("Size", 2);
        forged.put("items", itemsTag);
        be.load(forged);
        helper.assertTrue(be.getItems().getSlots() == 9,
                "Forged Size must never shrink the 9-slot ritual table center inventory");

        be.invalidateCaps();
        be.reviveCaps();
        helper.assertTrue(be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER)
                .isPresent(), "reviveCaps must restore item handler capability");
    }

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void voidRitualArrayMultiblockValidationAndStrictStates(final GameTestHelper helper) {
        final var entries = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.entries();
        helper.assertTrue(entries.size() == 218, "Void ritual array must contain 218 non-air blocks");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PEDESTAL_OFFSETS.length == 8,
                "Void ritual array must map 8 pedestals");
        final var ingredients = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.ingredients();
        helper.assertTrue(ingredients.size() == 9,
                "JEI ingredient summary must list 9 block types");
        helper.assertTrue(ingredients.stream().anyMatch(s -> s.is(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get()) && s.getCount() == 36)
                        && ingredients.stream().anyMatch(s -> s.is(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB_ITEM.get()) && s.getCount() == 44)
                        && ingredients.stream().anyMatch(s -> s.is(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS_ITEM.get()) && s.getCount() == 76)
                        && ingredients.stream().anyMatch(s -> s.is(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()) && s.getCount() == 29)
                        && ingredients.stream().anyMatch(s -> s.is(TheKerllos.VOID_OBSIDIAN_BRICK_WALL_ITEM.get()) && s.getCount() == 4),
                "Void ritual array must use 17x7x17 void obsidian brick counts (76 stairs, 44 slabs, 36 polished, 29 bricks, 4 walls)");
        helper.assertTrue(ingredients.stream()
                        .filter(stack -> stack.is(TheKerllos.VOID_MANA_TANK_ITEM.get()))
                        .mapToInt(net.minecraft.world.item.ItemStack::getCount)
                        .sum() == io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.MIN_VOID_TANKS,
                "JEI ingredient summary must require MIN_VOID_TANKS (1) void mana tank");

        final BlockPos centerRel = new BlockPos(16, 4, 16);
        final BlockPos center = helper.absolutePos(centerRel);
        helper.setBlock(centerRel, DemoRegistry.DEMO_BLOCK.get());
        final var incomplete = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                .check(helper.getLevel(), center);
        helper.assertFalse(incomplete.formed(), "Bare ritual table must not count as formed");
        helper.assertTrue(!incomplete.failureMessage().getString().isBlank(),
                "Incomplete check must provide a user-facing hint");

        // Build the exact 218-block multiblock around center.
        for (final var entry : entries) {
            helper.getLevel().setBlock(entry.worldPos(center), entry.previewState().get(), 2);
        }
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Complete 218-block void ritual array must validate as formed");

        // Extra blocks in air spaces must be ignored.
        helper.getLevel().setBlock(center.offset(0, 1, 0), net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState(), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Air slots inside the multiblock must be ignored");

        // Strict void sand check: unembedded sand must break formation.
        final BlockPos sandPos = center.offset(0, -1, -1);
        final var validSand = helper.getLevel().getBlockState(sandPos);
        helper.getLevel().setBlock(sandPos, validSand.setValue(
                io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE, Boolean.FALSE), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Void sand without embedded core must invalidate formation");
        helper.getLevel().setBlock(sandPos, validSand, 2);

        // Strict polished void obsidian axis check: horizontal axis must break formation.
        final BlockPos pillarPos = center.offset(-3, 1, -3);
        final var validPillar = helper.getLevel().getBlockState(pillarPos);
        helper.getLevel().setBlock(pillarPos, validPillar.setValue(
                net.minecraft.world.level.block.RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Horizontal polished void obsidian must invalidate formation");
        helper.getLevel().setBlock(pillarPos, validPillar, 2);

        // Strict slab check: top slab must break formation.
        final BlockPos slabPos = center.offset(-1, 0, -1);
        final var validSlab = helper.getLevel().getBlockState(slabPos);
        helper.getLevel().setBlock(slabPos, validSlab.setValue(
                net.minecraft.world.level.block.SlabBlock.TYPE,
                net.minecraft.world.level.block.state.properties.SlabType.TOP), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Top slab instead of bottom slab must invalidate formation");
        helper.getLevel().setBlock(slabPos, validSlab, 2);

        // Strict stairs check: flipped half or wrong facing must break formation.
        final BlockPos stairsPos = center.offset(-2, -1, -1);
        final var validStairs = helper.getLevel().getBlockState(stairsPos);
        helper.getLevel().setBlock(stairsPos, validStairs.setValue(
                net.minecraft.world.level.block.StairBlock.HALF,
                net.minecraft.world.level.block.state.properties.Half.TOP), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Upside-down stairs where bottom stairs are required must invalidate formation");
        helper.getLevel().setBlock(stairsPos, validStairs, 2);

        // 底层 16 处拐角楼梯兼容校验：外拐角 (-8,-2,-1) 接受 SOUTH/EAST、拒绝 WEST；内拐角 (-4,-2,-1) 接受 EAST/SOUTH、拒绝 NORTH。
        final BlockPos outerCornerPos = center.offset(-8, -2, -1);
        final var validOuterCorner = helper.getLevel().getBlockState(outerCornerPos);
        helper.getLevel().setBlock(outerCornerPos, validOuterCorner.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.EAST), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Outer corner stair must accept visually equivalent alternate facing");
        helper.getLevel().setBlock(outerCornerPos, validOuterCorner.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.WEST), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Outer corner stair must reject wrong facing");
        helper.getLevel().setBlock(outerCornerPos, validOuterCorner, 2);

        final BlockPos innerCornerPos = center.offset(-4, -2, -1);
        final var validInnerCorner = helper.getLevel().getBlockState(innerCornerPos);
        helper.getLevel().setBlock(innerCornerPos, validInnerCorner.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.SOUTH), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Inner corner stair must accept visually equivalent alternate facing");
        helper.getLevel().setBlock(innerCornerPos, validInnerCorner.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Inner corner stair must reject wrong facing");
        helper.getLevel().setBlock(innerCornerPos, validInnerCorner, 2);

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Restoring all strict states must re-form the multiblock");

        // Void mana tanks are optional as long as at least 1 remains on the 16 pillar-ring positions.
        final BlockPos[] tankOffsets = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.TANK_OFFSETS;
        for (int i = 1; i < tankOffsets.length; i++) {
            helper.getLevel().setBlock(center.offset(tankOffsets[i]),
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Multiblock must remain formed with only 1 void mana tank");
        helper.getLevel().setBlock(center.offset(tankOffsets[0]),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        final var noTankCheck = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                .check(helper.getLevel(), center);
        helper.assertFalse(noTankCheck.formed(), "Multiblock must fail with 0 void mana tanks");
        helper.assertTrue(noTankCheck.missingVoidTank(), "CheckResult must flag missingVoidTank");

        // Debug tool: sneak right-clicking the controller in survival mode with no building materials
        // builds the full multiblock and preserves existing controller items, tank mana, and pedestal items.
        for (final var entry : entries) {
            if (entry.dx() != 0 || entry.dy() != 0 || entry.dz() != 0) {
                helper.getLevel().setBlock(entry.worldPos(center),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
        }
        final var tableBe = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), center);
        helper.assertTrue(tableBe != null, "Controller BE must exist before debug build");
        tableBe.getItems().setStackInSlot(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHER_STAR));

        // 预先在 1 座储罐位放入含 500 mB 虚无魔力的储罐，以及在 1 座基座放上钻石，验证调试工具重搭不覆盖。
        final BlockPos preTankPos = center.offset(tankOffsets[0]);
        helper.getLevel().setBlock(preTankPos, TheKerllos.VOID_MANA_TANK.get().defaultBlockState(), 3);
        final var preTankBe = (io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity)
                helper.getLevel().getBlockEntity(preTankPos);
        helper.assertTrue(preTankBe != null, "Pre-placed void mana tank BE must exist");
        preTankBe.fill(new net.minecraftforge.fluids.FluidStack(
                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get(), 500),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);

        final BlockPos prePedestalPos = center.offset(
                io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PEDESTAL_OFFSETS[0]);
        helper.getLevel().setBlock(prePedestalPos, TheKerllos.VOID_RITUAL_PEDESTAL.get().defaultBlockState(), 3);
        final var prePedestalBe = (io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity)
                helper.getLevel().getBlockEntity(prePedestalPos);
        helper.assertTrue(prePedestalBe != null, "Pre-placed pedestal BE must exist");
        prePedestalBe.setHeld(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));

        final FakePlayer builder = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "multiblock-debug-test"));
        builder.setItemInHand(InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get()));
        builder.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);
        builder.setShiftKeyDown(true);
        final var useResult = builder.getMainHandItem().onItemUseFirst(
                new net.minecraft.world.item.context.UseOnContext(
                        builder, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false)));
        helper.assertTrue(useResult.consumesAction(), "Sneak-using debug tool on ritual table must succeed");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Debug tool must assemble a fully formed void ritual array");
        helper.assertTrue(tableBe.getItems().getStackInSlot(4).is(net.minecraft.world.item.Items.NETHER_STAR),
                "Debug tool must preserve existing items in the controller block entity");
        final var tankAfter = (io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity)
                helper.getLevel().getBlockEntity(preTankPos);
        helper.assertTrue(tankAfter != null && tankAfter.getFluid().getAmount() == 500,
                "Debug tool must preserve stored void mana in pre-existing tanks");
        final var pedestalAfter = (io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity)
                helper.getLevel().getBlockEntity(prePedestalPos);
        helper.assertTrue(pedestalAfter != null && pedestalAfter.getHeld().is(net.minecraft.world.item.Items.DIAMOND),
                "Debug tool must preserve held item in pre-existing pedestals");

        // 已成型且已加载强制前置 ldlib2 时，右键仪式台服务端应走 LDLib2 打开逻辑并返回 CONSUME（sidedSuccess(false)）。
        final InteractionResult formedUse = DemoRegistry.DEMO_BLOCK.get().use(
                helper.getLevel().getBlockState(center), helper.getLevel(), center, builder,
                InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(center),
                        net.minecraft.core.Direction.UP, center, false));
        helper.assertTrue(formedUse == InteractionResult.CONSUME,
                "Formed ritual table with mandatory ldlib2 must consume use and open GUI");

        builder.discard();
        helper.succeed();
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void ritualTableMigratesLegacy17SlotOverflowWithoutLosingItems(final GameTestHelper helper) {
        final BlockPos hotPos = helper.absolutePos(new BlockPos(2, 3, 2));
        final BlockPos diskPos = helper.absolutePos(new BlockPos(6, 3, 6));
        final var hotBox = new net.minecraft.world.phys.AABB(hotPos).inflate(2.0d);
        final var diskBox = new net.minecraft.world.phys.AABB(diskPos).inflate(2.0d);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, hotBox)
                .forEach(net.minecraft.world.entity.Entity::discard);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, diskBox)
                .forEach(net.minecraft.world.entity.Entity::discard);

        // 1. 热加载路径（BE 已挂载到 ServerLevel 后调用 load）：
        // 旧中央 3×3 为 {3,4,5,7,8,9,11,12,13} -> 新槽 0..8；旧外圈 {0,1,2,6,10,14,15,16} -> 立即弹出。
        helper.setBlock(new BlockPos(2, 3, 2), DemoRegistry.DEMO_BLOCK.get());
        final var hotBe = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), hotPos);
        helper.assertTrue(hotBe != null, "Hot ritual table BE must exist");

        final var hotLegacyTag = new net.minecraft.nbt.CompoundTag();
        final var hotItems = new net.minecraft.nbt.CompoundTag();
        hotItems.putInt("Size", 17);
        final var hotList = new net.minecraft.nbt.ListTag();
        final var oldCenter0 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 1)
                .save(new net.minecraft.nbt.CompoundTag());
        oldCenter0.putInt("Slot", 3); // 旧中央第 0 格 -> 新槽 0
        hotList.add(oldCenter0);
        final var oldCenter7 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 2)
                .save(new net.minecraft.nbt.CompoundTag());
        oldCenter7.putInt("Slot", 12); // 旧中央第 7 格 -> 新槽 7
        hotList.add(oldCenter7);
        final var oldOuter0 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 4)
                .save(new net.minecraft.nbt.CompoundTag());
        oldOuter0.putInt("Slot", 0); // 旧外圈北格 -> 弹出
        hotList.add(oldOuter0);
        final var oldOuter16 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI, 5)
                .save(new net.minecraft.nbt.CompoundTag());
        oldOuter16.putInt("Slot", 16); // 旧外圈南格 -> 弹出
        hotList.add(oldOuter16);
        hotItems.put("Items", hotList);
        hotLegacyTag.put("items", hotItems);
        final var dropsRule = helper.getLevel().getGameRules().getRule(
                net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
        final boolean previousDrops = dropsRule.get();
        try {
            dropsRule.set(false, helper.getLevel().getServer());
            hotBe.load(hotLegacyTag);
        } finally {
            dropsRule.set(previousDrops, helper.getLevel().getServer());
        }
        helper.assertTrue(!hotBe.saveWithoutMetadata().contains("legacy_drops"),
                "Delivered legacy stacks must not be saved for a second drop");

        helper.assertTrue(hotBe.getItems().getSlots() == 9,
                "Legacy 17-slot NBT must still clamp handler size to 9");
        helper.assertTrue(hotBe.getItems().getStackInSlot(0).is(net.minecraft.world.item.Items.GOLD_INGOT),
                "Legacy center slot 3 must map to new center slot 0");
        helper.assertTrue(hotBe.getItems().getStackInSlot(7).is(net.minecraft.world.item.Items.DIAMOND)
                        && hotBe.getItems().getStackInSlot(7).getCount() == 2,
                "Legacy center slot 12 must map to new center slot 7");
        final var hotIronDrops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, hotBox,
                e -> e.getItem().is(net.minecraft.world.item.Items.IRON_INGOT));
        final var hotLapisDrops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, hotBox,
                e -> e.getItem().is(net.minecraft.world.item.Items.LAPIS_LAZULI));
        helper.assertTrue(hotIronDrops.size() == 1 && hotIronDrops.get(0).getItem().getCount() == 4,
                "Hot-loaded legacy outer slot 0 iron ingots must be popped without loss");
        helper.assertTrue(hotLapisDrops.size() == 1 && hotLapisDrops.get(0).getItem().getCount() == 5,
                "Hot-loaded legacy outer slot 16 lapis must be popped without loss");
        hotIronDrops.forEach(net.minecraft.world.entity.Entity::discard);
        hotLapisDrops.forEach(net.minecraft.world.entity.Entity::discard);

        // 2. 真实区块从磁盘加载路径（load 时 level == null，随后 setLevel + onLoad 才挂上 ServerLevel）。
        final var diskBe = new io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity(
                diskPos, DemoRegistry.DEMO_BLOCK.get().defaultBlockState());
        final var diskLegacyTag = new net.minecraft.nbt.CompoundTag();
        final var diskItems = new net.minecraft.nbt.CompoundTag();
        diskItems.putInt("Size", 17);
        final var diskList = new net.minecraft.nbt.ListTag();
        final var diskCenter3 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.REDSTONE, 6)
                .save(new net.minecraft.nbt.CompoundTag());
        diskCenter3.putInt("Slot", 7); // 旧中央第 3 格 -> 新槽 3
        diskList.add(diskCenter3);
        final var diskOuter = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 3)
                .save(new net.minecraft.nbt.CompoundTag());
        diskOuter.putInt("Slot", 15); // 旧外圈东南格 -> 延迟安全弹出
        diskList.add(diskOuter);
        diskItems.put("Items", diskList);
        diskLegacyTag.put("items", diskItems);

        diskBe.load(diskLegacyTag);
        helper.assertTrue(diskBe.getItems().getStackInSlot(3).is(net.minecraft.world.item.Items.REDSTONE)
                        && diskBe.getItems().getStackInSlot(3).getCount() == 6,
                "Disk-loaded legacy center slot 7 must map to new center slot 3");
        diskBe.setLevel(helper.getLevel());
        diskBe.onLoad();

        helper.runAfterDelay(2, () -> {
            final var diskDrops = helper.getLevel().getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, diskBox,
                    e -> e.getItem().is(net.minecraft.world.item.Items.EMERALD));
            helper.assertTrue(diskDrops.size() == 1 && diskDrops.get(0).getItem().getCount() == 3,
                    "Disk-loaded legacy outer slot 15 emeralds must be popped after onLoad injects ServerLevel");
            diskDrops.forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void voidRitualArrayLodestoneParticleLifecycle(final GameTestHelper helper) {
        final ResourceLocation sigilId = new ResourceLocation(TheKerllos.MODID, "void_ritual_array_sigil");
        helper.assertTrue(ForgeRegistries.PARTICLE_TYPES.containsKey(sigilId),
                "void_ritual_array_sigil particle type must be registered");
        helper.assertTrue(ForgeRegistries.PARTICLE_TYPES.getValue(sigilId)
                        instanceof team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType,
                "void_ritual_array_sigil must be a LodestoneWorldParticleType");

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PARTICLE_TOP_OFFSET_Y
                        == io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock.PARTICLE_TOP_OFFSET_Y,
                "Void ritual array particle top offset must match sacrifice circle (6.0 blocks above center top)");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PARTICLE_RADIUS == 4.5f,
                "Void ritual array particle radius must be 4.5 blocks");

        final BlockPos centerRel = new BlockPos(16, 4, 16);
        final BlockPos center = helper.absolutePos(centerRel);
        final Vec3 expectedCrown = new Vec3(center.getX() + 0.5d, center.getY() + 7.0d, center.getZ() + 0.5d);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.crownCenter(center)
                        .equals(expectedCrown),
                "crownCenter must sit at (x+0.5, y+7.0, z+0.5)");

        helper.setBlock(centerRel, DemoRegistry.DEMO_BLOCK.get());
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Unformed ritual array must not emit crown particles");

        // Build complete 118-block array -> must activate crown particles.
        for (final var entry : io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.entries()) {
            helper.getLevel().setBlock(entry.worldPos(center), entry.previewState().get(), 2);
        }
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Formed ritual array must activate crown particles");

        // Remove all 16 tanks -> isFormed must return false; restore only the last tank -> short-circuit returns true.
        final var tankOffsets = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.TANK_OFFSETS;
        for (final BlockPos offset : tankOffsets) {
            helper.getLevel().setBlock(center.offset(offset), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center),
                "Ritual array with 0 tanks must not be formed");
        helper.getLevel().setBlock(center.offset(tankOffsets[tankOffsets.length - 1]),
                TheKerllos.VOID_MANA_TANK.get().defaultBlockState(), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .isFormed(helper.getLevel(), center)
                        && io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .check(helper.getLevel(), center).formed(),
                "Short-circuit isFormed must match check() when only 1 tank sits at the last pillar slot");

        // Break a required core sand block -> must stop emitting immediately.
        final BlockPos sandPos = center.offset(0, -1, -1);
        helper.getLevel().setBlock(sandPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Breaking a required block must immediately deactivate crown particles");
        helper.succeed();
    }

    private static void checkVoidRitualTableCraftingRecipeRequiresVoidObsidian(final GameTestHelper helper) {
        final var menu = new net.minecraft.world.inventory.AbstractContainerMenu(null, -1) {
            @Override
            public net.minecraft.world.item.ItemStack quickMoveStack(
                    final net.minecraft.world.entity.player.Player player, final int index) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final net.minecraft.world.entity.player.Player player) {
                return true;
            }
        };
        final var grid = new net.minecraft.world.inventory.TransientCraftingContainer(menu, 3, 3);
        grid.setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        grid.setItem(4, new net.minecraft.world.item.ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        grid.setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        grid.setItem(6, new net.minecraft.world.item.ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        grid.setItem(7, new net.minecraft.world.item.ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        grid.setItem(8, new net.minecraft.world.item.ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));

        final var manager = helper.getLevel().getRecipeManager();
        final var matched = manager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel());
        helper.assertTrue(matched.isPresent(), "Void ritual table recipe must match valid layout without book");
        helper.assertTrue(new ResourceLocation(TheKerllos.MODID, "void_ritual_table").equals(matched.get().getId()),
                "Matched recipe id must be thekerllos:void_ritual_table");
        final var result = matched.get().assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(result.is(DemoRegistry.DEMO_ITEM.get()) && result.getCount() == 1,
                "Recipe output must be 1 void_ritual_table");

        // Replacing any void obsidian with vanilla obsidian must not craft the void ritual table.
        grid.setItem(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OBSIDIAN));
        helper.assertTrue(manager.getRecipeFor(
                        net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel()).isEmpty(),
                "Mixing vanilla obsidian into the pattern must not match any recipe");

        // Extra book must not match now that book is removed from the recipe.
        grid.setItem(4, new net.minecraft.world.item.ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        grid.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK));
        helper.assertTrue(manager.getRecipeFor(
                        net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel()).isEmpty(),
                "Recipe with book must no longer match void_ritual_table");
    }

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void sourceRitualArrayMultiblockValidationAndNonDestructiveDebugTool(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var entries = io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.entries();
        helper.assertTrue(entries.size() == 246, "Source ritual array must contain 246 non-air blocks");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS.length == 12,
                "Source ritual array must map 12 cardinal pedestals");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS.length == 4,
                "Source ritual array must include 4 mandatory unmapped corner pedestals");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.ingredients().size() == 8,
                "JEI ingredient summary must list 8 block types");

        final BlockPos centerRel = new BlockPos(16, 4, 16);
        final BlockPos center = helper.absolutePos(centerRel);
        helper.setBlock(centerRel, DemoRegistry.SOURCE_TABLE.get());
        final var incomplete = io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                .check(level, center);
        helper.assertFalse(incomplete.formed(), "Bare source ritual table must not be formed");
        helper.assertTrue(!incomplete.failureMessage().getString().isBlank(),
                "Incomplete check must return block correction hint");

        // 1. 空间阻挡测试（本源仪式阵）：在目标位放入石块后，调试工具必须拒绝放置且不破坏石块、不放任何新方块。
        final BlockPos blockerPos = center.offset(0, -2, 0);
        level.setBlock(blockerPos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        final FakePlayer builder = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "source-array-debug"));
        builder.setItemInHand(InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get()));
        builder.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);
        builder.setShiftKeyDown(true);
        final var blockedUse = builder.getMainHandItem().onItemUseFirst(
                new net.minecraft.world.item.context.UseOnContext(
                        builder, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false)));
        helper.assertTrue(blockedUse == InteractionResult.CONSUME, "Blocked debug build must return CONSUME");
        helper.assertTrue(level.getBlockState(blockerPos).is(net.minecraft.world.level.block.Blocks.STONE),
                "Debug tool must never destroy existing obstructing blocks");
        helper.assertTrue(level.getBlockState(center.offset(-3, 0, -3)).isAir(),
                "Aborted debug build must not place partial blocks");

        // 2. 清理障碍并预先在 1 座基座放上物品，再由调试工具搭建：必须成功且保留已有基座物品。
        level.setBlock(blockerPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        final BlockPos prePedestalPos = center.offset(
                io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS[0]);
        level.setBlock(prePedestalPos, TheKerllos.SOURCE_RITUAL_PEDESTAL.get().defaultBlockState(), 3);
        final var prePedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, prePedestalPos);
        helper.assertTrue(prePedestal != null, "Pre-placed source pedestal BE must exist");
        prePedestal.setHeld(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD));

        builder.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        final var survivalUse = builder.getMainHandItem().onItemUseFirst(
                new UseOnContext(builder, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false)));
        helper.assertTrue(survivalUse == InteractionResult.FAIL
                        && !SourceRitualArrayMultiblock.isFormed(level, center),
                "生存玩家持有创造引力法杖也不能搭建");
        builder.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);
        final var builtUse = builder.getMainHandItem().onItemUseFirst(
                new net.minecraft.world.item.context.UseOnContext(
                        builder, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false)));
        helper.assertTrue(builtUse.consumesAction(), "Debug tool must build source ritual array when space is clear");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Built source ritual array must validate as formed");
        final var pedAfter = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, prePedestalPos);
        helper.assertTrue(pedAfter != null && pedAfter.getHeld().is(net.minecraft.world.item.Items.EMERALD),
                "Debug tool must preserve existing valid pedestal items");

        // 3. 空气忽略 + 严格校验（石英柱朝向、上下台阶、拐角楼梯等价朝向、四角必选基座）。
        level.setBlock(center.offset(0, 1, 0), net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState(), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Air slots inside source ritual array must be ignored");

        final BlockPos pillarPos = center.offset(-3, 1, -3);
        final var validPillar = level.getBlockState(pillarPos);
        level.setBlock(pillarPos, validPillar.setValue(
                net.minecraft.world.level.block.RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Horizontal source quartz pillar must invalidate formation");
        level.setBlock(pillarPos, validPillar, 2);

        final BlockPos topSlabPos = center.offset(0, 4, 0);
        final var validTopSlab = level.getBlockState(topSlabPos);
        level.setBlock(topSlabPos, validTopSlab.setValue(
                net.minecraft.world.level.block.SlabBlock.TYPE,
                net.minecraft.world.level.block.state.properties.SlabType.BOTTOM), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Bottom slab at crown base (0,4,0) must invalidate formation");
        level.setBlock(topSlabPos, validTopSlab, 2);

        // 转角倒置楼梯 (-4, 1, 4)：接受视觉等价朝向 EAST / NORTH，拒绝反向 WEST。
        final BlockPos cornerStairPos = center.offset(-4, 1, 4);
        final var validCornerStair = level.getBlockState(cornerStairPos);
        level.setBlock(cornerStairPos, validCornerStair.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Visually equivalent corner stair facing must be accepted");
        level.setBlock(cornerStairPos, validCornerStair.setValue(
                net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.WEST), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Wrong-side corner stair facing must invalidate formation");
        level.setBlock(cornerStairPos, validCornerStair, 2);

        // 拆除四角必选基座之一必须破坏成型。
        final BlockPos cornerPedPos = center.offset(
                io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS[0]);
        level.setBlock(cornerPedPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .isFormed(level, center),
                "Removing a mandatory corner pedestal must invalidate formation");

        // 4. 虚无仪式阵空间阻挡测试：清理区域后放石块在虚无仪式阵目标位，调试工具必须拒绝破坏已有方块。
        for (final var entry : entries) {
            level.setBlock(entry.worldPos(center), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(center, DemoRegistry.DEMO_BLOCK.get().defaultBlockState(), 2);
        final BlockPos voidBlocker = center.offset(-3, 0, -3);
        level.setBlock(voidBlocker, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                        .canBuildInWorld(level, center),
                "Void ritual array canBuildInWorld must return false when obstructed");
        final var voidBuild = io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock
                .buildInWorld(level, center);
        helper.assertFalse(voidBuild.success(), "Void ritual array debug build must fail when obstructed");
        helper.assertTrue(level.getBlockState(voidBlocker).is(net.minecraft.world.level.block.Blocks.COBBLESTONE),
                "Void ritual array debug build must not destroy existing blocks");
        helper.assertTrue(level.getBlockState(center.offset(3, 0, 3)).isAir(),
                "Aborted void ritual array build must not place partial blocks");

        // 5. 虚无献祭法阵空间阻挡测试：目标位放泥土后必须拒绝放置且不破坏原方块；清障后搭建成功并成型。
        level.setBlock(voidBlocker, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(center, TheKerllos.VOID_SACRIFICE_ALTAR.get().defaultBlockState(), 2);
        final BlockPos circleBlocker = center.offset(1, -1, 0);
        level.setBlock(circleBlocker, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock
                        .canBuildInWorld(level, center),
                "Void sacrifice circle canBuildInWorld must return false when obstructed");
        final var circleBlockedUse = builder.getMainHandItem().onItemUseFirst(
                new net.minecraft.world.item.context.UseOnContext(
                        builder, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false)));
        helper.assertTrue(circleBlockedUse == InteractionResult.CONSUME
                        && level.getBlockState(circleBlocker).is(net.minecraft.world.level.block.Blocks.DIRT)
                        && level.getBlockState(center.offset(-1, -1, -1)).isAir(),
                "Obstructed void sacrifice circle debug build must abort without destroying or placing blocks");
        level.setBlock(circleBlocker, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock
                        .canBuildInWorld(level, center),
                "Clear void sacrifice circle canBuildInWorld must return true");
        final var circleBuilt = io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock
                .buildInWorld(level, center);
        helper.assertTrue(circleBuilt.success()
                        && io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock
                        .isFormed(level, center),
                "Clear void sacrifice circle debug build must succeed and validate as formed");

        builder.discard();
        helper.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void sourceRitualTableMigratesLegacy21SlotOverflowWithoutLosingItems(final GameTestHelper helper) {
        final BlockPos hotPos = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos diskPos = helper.absolutePos(new BlockPos(3, 2, 3));
        final var hotBox = new net.minecraft.world.phys.AABB(hotPos).inflate(2.0d);
        final var diskBox = new net.minecraft.world.phys.AABB(diskPos).inflate(2.0d);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, hotBox)
                .forEach(net.minecraft.world.entity.Entity::discard);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, diskBox)
                .forEach(net.minecraft.world.entity.Entity::discard);

        // 1. 热加载路径（本源台旧 21 槽按 3/5/5/5/3 行序：中央 3×3 为 {4,5,6,9,10,11,14,15,16} -> 新槽 0..8）。
        helper.setBlock(new BlockPos(1, 2, 1), DemoRegistry.SOURCE_TABLE.get());
        final var hotBe = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), hotPos);
        helper.assertTrue(hotBe != null && hotBe.isSource(), "Hot source ritual table BE must exist");

        final var hotLegacyTag = new net.minecraft.nbt.CompoundTag();
        final var hotItems = new net.minecraft.nbt.CompoundTag();
        hotItems.putInt("Size", 21);
        final var hotList = new net.minecraft.nbt.ListTag();
        final var oldCenter0 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.QUARTZ, 2)
                .save(new net.minecraft.nbt.CompoundTag());
        oldCenter0.putInt("Slot", 4); // 旧中央第 0 格 -> 新槽 0
        hotList.add(oldCenter0);
        final var oldCenter8 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, 3)
                .save(new net.minecraft.nbt.CompoundTag());
        oldCenter8.putInt("Slot", 16); // 旧中央第 8 格 -> 新槽 8
        hotList.add(oldCenter8);
        final var oldOuter0 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 4)
                .save(new net.minecraft.nbt.CompoundTag());
        oldOuter0.putInt("Slot", 0); // 旧外圈北西格 -> 弹出
        hotList.add(oldOuter0);
        final var oldOuter20 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET, 5)
                .save(new net.minecraft.nbt.CompoundTag());
        oldOuter20.putInt("Slot", 20); // 旧外圈南东格 -> 弹出
        hotList.add(oldOuter20);
        hotItems.put("Items", hotList);
        hotLegacyTag.put("items", hotItems);

        final var dropsRule = helper.getLevel().getGameRules().getRule(
                net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
        final boolean previousDrops = dropsRule.get();
        try {
            dropsRule.set(false, helper.getLevel().getServer());
            hotBe.load(hotLegacyTag);
        } finally {
            dropsRule.set(previousDrops, helper.getLevel().getServer());
        }
        helper.assertTrue(!hotBe.saveWithoutMetadata().contains("legacy_drops"),
                "Delivered source legacy drops must not persist for a second drop");
        helper.assertTrue(hotBe.getItems().getSlots() == 9,
                "Legacy 21-slot source NBT must clamp handler size to 9");
        helper.assertTrue(hotBe.getItems().getStackInSlot(0).is(net.minecraft.world.item.Items.QUARTZ)
                        && hotBe.getItems().getStackInSlot(0).getCount() == 2,
                "Legacy source center slot 4 must map to new center slot 0");
        helper.assertTrue(hotBe.getItems().getStackInSlot(8).is(net.minecraft.world.item.Items.AMETHYST_SHARD)
                        && hotBe.getItems().getStackInSlot(8).getCount() == 3,
                "Legacy source center slot 16 must map to new center slot 8");
        final var hotEmeraldDrops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, hotBox,
                e -> e.getItem().is(net.minecraft.world.item.Items.EMERALD));
        final var hotNuggetDrops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, hotBox,
                e -> e.getItem().is(net.minecraft.world.item.Items.GOLD_NUGGET));
        helper.assertTrue(hotEmeraldDrops.size() == 1 && hotEmeraldDrops.get(0).getItem().getCount() == 4,
                "Hot-loaded legacy source outer slot 0 emeralds must pop without loss");
        helper.assertTrue(hotNuggetDrops.size() == 1 && hotNuggetDrops.get(0).getItem().getCount() == 5,
                "Hot-loaded legacy source outer slot 20 gold nuggets must pop without loss");
        hotEmeraldDrops.forEach(net.minecraft.world.entity.Entity::discard);
        hotNuggetDrops.forEach(net.minecraft.world.entity.Entity::discard);

        // 2. 真实区块磁盘加载路径（load 时 level == null，随后 setLevel + onLoad 延迟安全弹出）。
        final var diskBe = new io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity(
                diskPos, DemoRegistry.SOURCE_TABLE.get().defaultBlockState());
        final var diskLegacyTag = new net.minecraft.nbt.CompoundTag();
        final var diskItems = new net.minecraft.nbt.CompoundTag();
        diskItems.putInt("Size", 21);
        final var diskList = new net.minecraft.nbt.ListTag();
        final var diskCenter4 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLOWSTONE_DUST, 6)
                .save(new net.minecraft.nbt.CompoundTag());
        diskCenter4.putInt("Slot", 10); // 旧中央第 4 格 -> 新槽 4
        diskList.add(diskCenter4);
        final var diskOuter3 = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 3)
                .save(new net.minecraft.nbt.CompoundTag());
        diskOuter3.putInt("Slot", 3); // 旧外圈西北格 -> 延迟弹出
        diskList.add(diskOuter3);
        diskItems.put("Items", diskList);
        diskLegacyTag.put("items", diskItems);

        diskBe.load(diskLegacyTag);
        helper.assertTrue(diskBe.getItems().getStackInSlot(4).is(net.minecraft.world.item.Items.GLOWSTONE_DUST)
                        && diskBe.getItems().getStackInSlot(4).getCount() == 6,
                "Disk-loaded legacy source center slot 10 must map to new center slot 4");
        diskBe.setLevel(helper.getLevel());
        diskBe.onLoad();

        helper.runAfterDelay(2, () -> {
            final var diskDrops = helper.getLevel().getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, diskBox,
                    e -> e.getItem().is(net.minecraft.world.item.Items.COPPER_INGOT));
            helper.assertTrue(diskDrops.size() == 1 && diskDrops.get(0).getItem().getCount() == 3,
                    "Disk-loaded legacy source outer slot 3 copper ingots must pop after onLoad");
            diskDrops.forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void sourceRitualArrayLodestoneParticleLifecycle(final GameTestHelper helper) {
        final ResourceLocation vortexId = new ResourceLocation(TheKerllos.MODID, "source_ritual_array_vortex");
        helper.assertTrue(ForgeRegistries.PARTICLE_TYPES.containsKey(vortexId),
                "source_ritual_array_vortex particle type must be registered");
        helper.assertTrue(ForgeRegistries.PARTICLE_TYPES.getValue(vortexId)
                        instanceof team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType,
                "source_ritual_array_vortex must be a LodestoneWorldParticleType");

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.PARTICLE_TOP_OFFSET_Y == 8.0d
                        && io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.PARTICLE_TOP_OFFSET_Y
                        > io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PARTICLE_TOP_OFFSET_Y,
                "Source ritual array particle height must be 8.0 blocks above center top and higher than void ritual array");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.PARTICLE_RADIUS == 5.5f
                        && io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.PARTICLE_RADIUS
                        > io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock.PARTICLE_RADIUS,
                "Source ritual array particle radius must be 5.5 blocks and larger than void ritual array");

        final BlockPos centerRel = new BlockPos(7, 4, 7);
        final BlockPos center = helper.absolutePos(centerRel);
        final Vec3 expectedCrown = new Vec3(center.getX() + 0.5d, center.getY() + 9.0d, center.getZ() + 0.5d);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.crownCenter(center)
                        .equals(expectedCrown),
                "crownCenter must sit at (x+0.5, y+9.0, z+0.5)");

        helper.setBlock(centerRel, DemoRegistry.SOURCE_TABLE.get());
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Unformed source ritual array must not emit crown particles");

        // Build complete 246-block array -> must activate crown particles.
        for (final var entry : io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock.entries()) {
            helper.getLevel().setBlock(entry.worldPos(center), entry.previewState().get(), 2);
        }
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Formed source ritual array must activate crown particles");

        // Break the top crown wall tip -> must stop emitting immediately.
        final BlockPos crownTip = center.offset(0, 6, 0);
        helper.getLevel().setBlock(crownTip, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock
                        .shouldEmitCrownParticles(helper.getLevel(), center),
                "Breaking a required block must immediately deactivate source crown particles");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void vitalityIngotRitualAcceptsAnySaplingsAndPreservesEmeralds(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "应能搭建本源阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var grid = table.getItems();
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "vitality-ritual"));
        player.setShiftKeyDown(true);
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var staffMana = ManaStorage.itemTag(staff);
        ManaStorage.set(staffMana, ManaAttribute.MANA1, 10);
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        final Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));

        // 中央铁锭，上下左右绿宝石（其中槽 1 携带 50 点本源用于验证不吸收且原样返还）。
        final var manaEmerald = new ItemStack(Items.EMERALD);
        ManaStorage.set(ManaStorage.itemTag(manaEmerald), ManaAttribute.MANA1, 50);
        grid.setStackInSlot(1, manaEmerald);
        grid.setStackInSlot(3, new ItemStack(Items.EMERALD));
        grid.setStackInSlot(4, new ItemStack(Items.IRON_INGOT));
        grid.setStackInSlot(5, new ItemStack(Items.EMERALD));
        grid.setStackInSlot(7, new ItemStack(Items.EMERALD));

        // 外围 12 格混放任意树苗（含本源树苗）。
        final var saplings = java.util.List.of(
                Items.OAK_SAPLING, Items.SPRUCE_SAPLING, Items.BIRCH_SAPLING, Items.JUNGLE_SAPLING,
                Items.ACACIA_SAPLING, Items.DARK_OAK_SAPLING, Items.MANGROVE_PROPAGULE, Items.CHERRY_SAPLING,
                TheKerllos.SOURCE_SAPLING_ITEM.get(), Items.OAK_SAPLING, Items.SPRUCE_SAPLING, Items.BIRCH_SAPLING);
        final var outerOffsets = SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS;
        for (int i = 0; i < outerOffsets.length; i++) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[i]))
                    .setHeld(new ItemStack(saplings.get(i)));
        }

        // 将一格树苗换成木棍时不得启动。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[0]))
                .setHeld(new ItemStack(Items.STICK));
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(staffMana, ManaAttribute.MANA1) == 10,
                "外围混入非树苗物品时不得启动生机锭仪式");

        // 恢复树苗；四角为空时（缺少 1 个本源结晶共 25 点）不得启动。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outerOffsets[0]))
                .setHeld(new ItemStack(saplings.get(0)));
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(staffMana, ManaAttribute.MANA1) == 10,
                "生机锭仪式四角缺少 25 点本源（1 颗本源结晶）时不得启动");

        // 在一处角位放置 1 颗本源结晶（25 点本源）即可启动，法杖另扣 5 mB。
        final var cornerPedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(
                level, pos.offset(SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS[0]));
        cornerPedestal.setHeld(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        use.run();
        helper.assertTrue(table.isBusy() && ManaStorage.get(staffMana, ManaAttribute.MANA1) == 5,
                "任意树苗组合与 1 颗本源结晶应能启动生机锭仪式并扣除法杖 5 mB");

        io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            final var result = table.getResult();
            helper.assertTrue(result.is(TheKerllos.VITALITY_INGOT.get()) && result.getCount() == 1
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA1) == 25
                            && ManaStorage.total(ManaStorage.peekItemTag(result)) == 25L
                            && ItemStack.matches(result, RitualRecipe.VITALITY_INGOT.baseResult()),
                    "生机锭成品应携带 1 颗本源结晶的 25 点本源，且不得重复吸收绿宝石魔力");
            helper.assertTrue(!cornerPedestal.isLocked() && cornerPedestal.getHeld().isEmpty(),
                    "角位本源结晶应耗尽销毁");
            for (int slot : new int[]{1, 3, 5, 7}) {
                helper.assertTrue(grid.getStackInSlot(slot).is(Items.EMERALD)
                                && grid.getStackInSlot(slot).getCount() == 1,
                        "仪式结束后槽位 " + slot + " 的绿宝石必须留在主方块内");
            }
            helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(grid.getStackInSlot(1)), ManaAttribute.MANA1) == 50,
                    "返还的绿宝石必须保留原本的魔力与 NBT");
            helper.assertTrue(grid.getStackInSlot(4).isEmpty(), "中央铁锭必须被消耗");
            for (var offset : outerOffsets) {
                final var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "完成时消耗全部外围树苗");
            }
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void windPerchBowRitualChecksLayoutAndMana(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "应能搭建本源阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var grid = table.getItems();
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "windperch-ritual"));
        player.setShiftKeyDown(true);
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var staffMana = ManaStorage.itemTag(staff);
        ManaStorage.set(staffMana, ManaAttribute.MANA1, 10);
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        final Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));

        // 四角本源结晶，上下魔力秘叶，左右生机锭，正中弓。
        grid.setStackInSlot(0, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(1, new ItemStack(TheKerllos.MYSTIC_LEAF.get()));
        grid.setStackInSlot(2, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(3, RitualRecipe.VITALITY_INGOT.baseResult());
        grid.setStackInSlot(4, new ItemStack(Items.BOW));
        grid.setStackInSlot(5, RitualRecipe.VITALITY_INGOT.baseResult());
        grid.setStackInSlot(6, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        grid.setStackInSlot(7, new ItemStack(TheKerllos.MYSTIC_LEAF.get()));
        grid.setStackInSlot(8, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));

        final var outerOffsets = SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS;
        for (var offset : outerOffsets) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset))
                    .setHeld(new ItemStack(Items.FEATHER));
        }

        // 1999 本源不足 2000，不得启动。
        final var corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
        for (int i = 0; i < 3; i++) {
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[i]))
                    .setHeld(io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity.createChargedDust());
        }
        final var shortCarrier = new ItemStack(Items.STICK);
        ManaStorage.set(ManaStorage.itemTag(shortCarrier), ManaAttribute.MANA1, 499);
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[3])).setHeld(shortCarrier);
        use.run();
        helper.assertTrue(!table.isBusy() && ManaStorage.get(staffMana, ManaAttribute.MANA1) == 10,
                "四角本源不足 2000 时不得启动风栖弦仪式");

        // 补齐 4 个充能萤红混合粉（共 2000 本源）。
        TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(corners[3]))
                .setHeld(io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity.createChargedDust());
        use.run();
        helper.assertTrue(table.isBusy() && ManaStorage.get(staffMana, ManaAttribute.MANA1) == 5,
                "风栖弦本源仪式应成功启动并仅扣除法杖 5 mB");

        io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            final var result = table.getResult();
            final var base = RitualRecipe.WIND_PERCH_BOW.baseResult();
            helper.assertTrue(result.is(TheKerllos.WIND_PERCH_BOW.get()) && result.getCount() == 1
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA1) == 2150
                            && ItemStack.matches(result, base),
                    "风栖弦标准成品应携带 2000 + 4×25 + 2×25 = 2150 点本源");
            final var tab = TheKerllos.KERLLOS_TAB.get();
            tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                    level.enabledFeatures(), true, level.registryAccess()));
            helper.assertTrue(tab.getDisplayItems().stream()
                            .anyMatch(stack -> stack.is(TheKerllos.WIND_PERCH_BOW.get())
                                    && ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA1) == 2150),
                    "创造栏中的风栖弦应携带标准 2150 点本源");
            for (var offset : corners) {
                final var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "4 个充能萤红混合粉耗尽销毁");
            }
            for (var offset : outerOffsets) {
                final var pedestal = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(offset));
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "完成时消耗全部羽毛");
            }
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void soulCampfireCooksIronIngotIntoSoulFlameIngot(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var normalPos = helper.absolutePos(new BlockPos(1, 2, 2));
        final var soulPos = helper.absolutePos(new BlockPos(3, 2, 2));
        helper.setBlock(new BlockPos(1, 2, 2), net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(new BlockPos(3, 2, 2), net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE.defaultBlockState());

        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "soul-cook"));
        final var ironForNormal = new ItemStack(Items.IRON_INGOT);
        player.setItemInHand(InteractionHand.MAIN_HAND, ironForNormal);
        final var normalHit = new BlockHitResult(Vec3.atCenterOf(normalPos), net.minecraft.core.Direction.UP, normalPos, false);
        final var normalEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, normalPos, normalHit);
        MinecraftForge.EVENT_BUS.post(normalEvent);
        helper.assertFalse(normalEvent.isCanceled(), "普通营火不得接收铁锭营火摄魂");

        // 旁观模式不得向灵魂营火放入铁锭。
        final var campfire = (net.minecraft.world.level.block.entity.CampfireBlockEntity) level.getBlockEntity(soulPos);
        final var spectator = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "soul-spectator"));
        spectator.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        spectator.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 2));
        final var soulHit = new BlockHitResult(Vec3.atCenterOf(soulPos), net.minecraft.core.Direction.UP, soulPos, false);
        final var specEvent = new PlayerInteractEvent.RightClickBlock(spectator, InteractionHand.MAIN_HAND, soulPos, soulHit);
        MinecraftForge.EVENT_BUS.post(specEvent);
        helper.assertFalse(specEvent.isCanceled(), "旁观模式不得向灵魂营火放入铁锭");
        helper.assertTrue(campfire.getItems().get(0).isEmpty() && spectator.getMainHandItem().getCount() == 2,
                "旁观交互不得修改营火槽位或扣除物品");
        spectator.discard();

        final var ironForSoul = new ItemStack(Items.IRON_INGOT, 2);
        ManaStorage.set(ManaStorage.itemTag(ironForSoul), ManaAttribute.MANA2, 33);
        player.setItemInHand(InteractionHand.MAIN_HAND, ironForSoul);
        final var soulEvent = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, soulPos, soulHit);
        MinecraftForge.EVENT_BUS.post(soulEvent);
        helper.assertTrue(soulEvent.isCanceled() && player.getMainHandItem().getCount() == 1,
                "灵魂营火应接收 1 枚铁锭");

        // 同灶混烤普通食物，验证铁锭精确 600 刻（30 秒）出锅且不影响正常食物。
        final var rawBeef = new ItemStack(Items.BEEF);
        helper.assertTrue(campfire.placeFood(player, rawBeef, 600), "灵魂营火另一槽位应可正常放置食物");

        final var soulState = level.getBlockState(soulPos);
        for (int t = 0; t < 300; t++) {
            net.minecraft.world.level.block.entity.CampfireBlockEntity.cookTick(level, soulPos, soulState, campfire);
        }
        helper.assertTrue(campfire.getItems().get(0).is(Items.IRON_INGOT)
                        && level.getEntitiesOfClass(ItemEntity.class, new AABB(soulPos).inflate(2),
                                e -> e.getItem().is(TheKerllos.SOUL_FLAME_INGOT.get())).isEmpty(),
                "灵魂营火第 300 刻不得提前产出魂焰锭");

        for (int t = 0; t < 299; t++) {
            net.minecraft.world.level.block.entity.CampfireBlockEntity.cookTick(level, soulPos, soulState, campfire);
        }
        helper.assertTrue(campfire.getItems().get(0).is(Items.IRON_INGOT)
                        && level.getEntitiesOfClass(ItemEntity.class, new AABB(soulPos).inflate(2),
                                e -> e.getItem().is(TheKerllos.SOUL_FLAME_INGOT.get())).isEmpty(),
                "灵魂营火第 599 刻仍应处于烘烤中");

        net.minecraft.world.level.block.entity.CampfireBlockEntity.cookTick(level, soulPos, soulState, campfire);
        helper.assertTrue(campfire.getItems().get(0).isEmpty() && campfire.getItems().get(1).isEmpty(),
                "第 600 刻烘烤完成后应清空铁锭与食物槽位");
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(soulPos).inflate(2));
        final var soulIngots = drops.stream().filter(e -> e.getItem().is(TheKerllos.SOUL_FLAME_INGOT.get())).toList();
        final var cookedBeefs = drops.stream().filter(e -> e.getItem().is(Items.COOKED_BEEF)).toList();
        helper.assertTrue(soulIngots.size() == 1
                        && ManaStorage.get(ManaStorage.peekItemTag(soulIngots.get(0).getItem()), ManaAttribute.MANA2) == 33,
                "灵魂营火第 600 刻应恰好产出 1 枚魂焰锭并保留 33 虚无魔力");
        helper.assertTrue(cookedBeefs.size() == 1, "混烤的普通食物应同步正常烤熟");
        drops.forEach(net.minecraft.world.entity.Entity::discard);

        // 临界奇数进度（599）重载与熄灭复燃：不得被原版回退吐出原始铁锭。
        campfire.placeFood(player, new ItemStack(Items.IRON_INGOT), 600);
        final var saved = campfire.saveWithoutMetadata();
        saved.putIntArray("CookingTimes", new int[]{599, 0, 0, 0});
        campfire.load(saved);
        // 熄灭冷却 1 刻（599 -> 597），再复燃跑 3 刻应精确产出魂焰锭。
        final var unlit = soulState.setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false);
        net.minecraft.world.level.block.entity.CampfireBlockEntity.cooldownTick(level, soulPos, unlit, campfire);
        for (int t = 0; t < 3; t++) {
            net.minecraft.world.level.block.entity.CampfireBlockEntity.cookTick(level, soulPos, soulState, campfire);
        }
        final var reloadDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(soulPos).inflate(2));
        helper.assertTrue(reloadDrops.stream().anyMatch(e -> e.getItem().is(TheKerllos.SOUL_FLAME_INGOT.get()))
                        && reloadDrops.stream().noneMatch(e -> e.getItem().is(Items.IRON_INGOT)),
                "奇数临界进度重载并熄灭复燃后必须产出魂焰锭，不得吐回原始铁锭");
        reloadDrops.forEach(net.minecraft.world.entity.Entity::discard);

        // 魔力超上限拦截：铁锭应安全停留在营火上，不得被原版吐出。
        try {
            ManaStorage.setTestItemMaxOverride(10);
            final var overIron = new ItemStack(Items.IRON_INGOT);
            ManaStorage.set(ManaStorage.itemTag(overIron), ManaAttribute.MANA2, 20);
            campfire.placeFood(player, overIron, 600);
            final var overTag = campfire.saveWithoutMetadata();
            overTag.putIntArray("CookingTimes", new int[]{599, 0, 0, 0});
            campfire.load(overTag);
            for (int t = 0; t < 5; t++) {
                net.minecraft.world.level.block.entity.CampfireBlockEntity.cookTick(level, soulPos, soulState, campfire);
            }
            helper.assertTrue(campfire.getItems().get(0).is(Items.IRON_INGOT)
                            && level.getEntitiesOfClass(ItemEntity.class, new AABB(soulPos).inflate(2)).isEmpty(),
                    "产物超魔力上限被拦截时，原始铁锭必须留在营火槽中不得被吐出");
        } finally {
            ManaStorage.setTestItemMaxOverride(null);
        }

        player.discard();
        helper.succeed();
    }
}
