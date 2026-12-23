// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import io.github.andrewnovkerllos.thekerllos.entity.TidalWave;
import io.github.andrewnovkerllos.thekerllos.entity.WindField;
import io.github.andrewnovkerllos.thekerllos.item.FateCrossbowItem;
import io.github.andrewnovkerllos.thekerllos.item.TidalOathItem;
import io.github.andrewnovkerllos.thekerllos.item.WindPerchBowItem;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaBarLayout;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaScaling;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncPacket;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** 装备魔力消耗、四系总上限 20000、原初徽章 1000/100 保底与穿戴固定上限回归测试。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class EquipmentManaGameTests {
    private EquipmentManaGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name, final Vec3 rel) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        final Vec3 pos = helper.absoluteVec(rel);
        player.setPos(pos.x, pos.y, pos.z);
        player.setNoGravity(true);
        return player;
    }

    private static void setPlayerMana(final FakePlayer player, final ManaAttribute attr,
                                      final int cap, final int current) {
        ManaStorage.set(ManaStorage.playerMaxTag(player), attr, cap);
        ManaStorage.set(ManaStorage.playerTag(player), attr, current);
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void equipmentManaCoreRulesAndLayoutSuite(final GameTestHelper helper) {
        checkGlobalCap20000AndBadge1000WithMin100(helper);
        checkWornFixedCapIgnoresItemManaAndErasesOverflow(helper);
        checkCostFloorAndSnapshot(helper);
        checkItemManaIsReadOnlyVariableAndReservesSkillHook(helper);
        checkManaHudBarLayoutKeepsColorsContiguousAndSingleSideGap(helper);
        helper.succeed();
    }

    private static void checkGlobalCap20000AndBadge1000WithMin100(final GameTestHelper helper) {
        helper.assertTrue(ManaStorage.playerMax() == 20000, "玩家四系默认总上限必须为 20000");
        helper.assertTrue(ManaReforge.REFORGE_TOTAL == 1000 && ManaReforge.REFORGE_MIN == 100,
                "原初徽章预算应为 1000 且单项保底 100");
        for (int i = 0; i < 60; i++) {
            final FakePlayer player = newPlayer(helper, "badge-" + i, new Vec3(0.5, 1, 0.5));
            helper.assertTrue(ManaReforge.reforge(player), "新玩家必须能重铸成功");
            final var cap = ManaStorage.peekPlayerMaxTag(player);
            final int m1 = ManaStorage.get(cap, ManaAttribute.MANA1);
            final int m2 = ManaStorage.get(cap, ManaAttribute.MANA2);
            final int m3 = ManaStorage.get(cap, ManaAttribute.MANA3);
            helper.assertTrue(m1 + m2 + m3 == 1000, "三项上限总和必须恒为 1000");
            helper.assertTrue(m1 >= 100 && m2 >= 100 && m3 >= 100, "三项上限均不得低于 100 保底");
            helper.assertTrue(m1 != m2 && m2 != m3 && m1 != m3, "三项上限必须互不相等");
            player.discard();
        }
    }

    private static void checkWornFixedCapIgnoresItemManaAndErasesOverflow(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "worn-cap", new Vec3(0.5, 1, 0.5));
        try {
            EquipmentManaBonusService.registerFixedBonus(Items.DIAMOND_CHESTPLATE, 19500, 600, 0, 400);
            setPlayerMana(player, ManaAttribute.MANA1, 1000, 1000);
            ManaReforge.setTalent(player, ManaTalent.SOURCE);

            // 本源魔力透镜与手持武器均不得提供上限。
            helper.assertTrue(EquipmentManaBonusService.fixedBonusOf(TheKerllos.SOURCE_MANA_LENS.get()) == null,
                    "本源魔力透镜不得附加魔力上限");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_CHESTPLATE));
            helper.assertTrue(ManaStorage.capacityOf(player, ManaAttribute.MANA1) == 1000,
                    "手持装备不得提供玩家魔力上限");

            // 穿戴固定上限与物品自身 NBT 魔力无关，溢出 20000 的部分直接抹除。
            final ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
            ManaStorage.set(ManaStorage.itemTag(chest), ManaAttribute.MANA1, 9999);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, chest);

            final int[] caps = EquipmentManaBonusService.effectiveCapacities(player);
            helper.assertTrue(caps[0] == 20000 && caps[1] == 0 && caps[2] == 0 && caps[3] == 0,
                    "基础 1000 + 穿戴 19500 本源溢出 20000 须直接抹除溢出值");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 1000,
                    "穿戴增容装备不得凭空补满当前魔力");

            // 满额内测试第四态保密与脱下裁剪。
            EquipmentManaBonusService.registerFixedBonus(Items.DIAMOND_CHESTPLATE, 500, 300, 0, 400);
            final int[] hiddenFourth = EquipmentManaBonusService.effectiveCapacities(player);
            helper.assertTrue(hiddenFourth[0] == 1500 && hiddenFourth[1] == 300 && hiddenFourth[3] == 0,
                    "未解锁第四态时不得生效第四态上限加成");
            FourthState.setKnown(player, true);
            final int[] shownFourth = EquipmentManaBonusService.effectiveCapacities(player);
            helper.assertTrue(shownFourth[3] == 400, "解锁第四态后应生效第四态固定上限加成");

            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 1400);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            ManaStorage.clampToCapacity(player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 1000,
                    "脱下增容装备后当前魔力须裁剪回基础上限");
            helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.SOURCE.id(),
                    "穿脱装备不得改变或清空玩家天赋");
        } finally {
            EquipmentManaBonusService.unregisterFixedBonus(Items.DIAMOND_CHESTPLATE);
            player.discard();
        }
    }

    private static void checkCostFloorAndSnapshot(final GameTestHelper helper) {
        for (int cost : new int[]{80, 150}) {
            helper.assertFalse(EquipmentManaService.canPay(cost + 9, cost, 10), "扣后低于下限不能施法");
            helper.assertTrue(EquipmentManaService.canPay(cost + 10, cost, 10), "恰好留足下限应允许施法");
        }
        helper.assertTrue(EquipmentManaService.canPay(0, 0, 10), "免耗不受下限影响");
        var rules = new EquipmentManaService.CostRules(1, ManaTalent.SOURCE, 0.2, 0.3, 1000);
        var packet = new ManaSyncPacket(
                20, 0, 0, 0, 200, 0, 0, 0, rules, 12345L);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            ManaSyncPacket.encode(packet, buf);
            var client = ManaSyncPacket.decode(buf);
            var sword = new ItemStack(TheKerllos.DAY_NIGHT_CYCLE.get());
            helper.assertTrue(client.equals(packet) && buf.readableBytes() == 0
                    && client.costs().cost(sword, EquipmentManaRegistry.DAY_NIGHT_CYCLE) == 120,
                    "客户端必须同步服务端天赋折扣和截止时间");
            ManaStorage.set(ManaStorage.itemTag(sword), ManaAttribute.MANA1, 1000);
            helper.assertTrue(client.costs().cost(sword, EquipmentManaRegistry.DAY_NIGHT_CYCLE) == 102,
                    "天赋与物品折扣应叠乘");
        } finally {
            buf.release();
        }
    }

    private static void checkItemManaIsReadOnlyVariableAndReservesSkillHook(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "item-var", new Vec3(0.5, 1, 0.5));
        try {
            setPlayerMana(player, ManaAttribute.MANA1, 1000, 1000);
            ManaReforge.setTalent(player, ManaTalent.SOURCE);
            final ItemStack blade = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
            ManaStorage.set(ManaStorage.itemTag(blade), ManaAttribute.MANA1, 1000);

            // 基础 50 * 天赋 0.8 = 40；1000 本源半饱和减耗 15% → 40 * 0.85 = 34。
            final int effectiveCost = EquipmentManaService.computeEffectiveCost(
                    player, blade, EquipmentManaRegistry.ICE_BLADE);
            helper.assertTrue(effectiveCost == 34, "同系天赋 + 1000 本源冰之刃应为 34 消耗，实际 " + effectiveCost);
            helper.assertTrue(EquipmentManaService.tryConsume(player, blade, EquipmentManaRegistry.ICE_BLADE),
                    "扣费必须成功");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 966,
                    "玩家本源魔力应扣除 34 点");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(blade), ManaAttribute.MANA1) == 1000,
                    "施法消耗后物品自身魔力必须原封不动");

            // 技能效果自变量接口默认恒等，且支持外部替换测试（为重铸台预留）。
            helper.assertTrue(EquipmentManaScaling.skillMultiplier(blade, ManaAttribute.MANA1) == 1.0d,
                    "默认技能效果倍率应保持 1.0");
            EquipmentManaScaling.setSkillModifier((stack, attr, mana) -> 1.0d + mana / 2000.0d);
            helper.assertTrue(Math.abs(EquipmentManaScaling.skillMultiplier(blade, ManaAttribute.MANA1) - 1.5d) < 1e-6,
                    "技能自变量预留接口应可按物品魔力计算倍率");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(blade), ManaAttribute.MANA1) == 1000,
                    "读取技能自变量不得改写物品魔力");
        } finally {
            EquipmentManaScaling.setSkillModifier(null);
            player.discard();
        }
    }

    @GameTest(template = "compact_arena", timeoutTicks = 60)
    public static void iceBladePrecheckCancelAndLaunchSpend(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "ice-mana", new Vec3(2.5, 2, 2.5));
        player.setXRot(-90);
        final ItemStack blade = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);

        // 1. 魔力不足时直接拒绝起手蓄力。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 49);
        final var fail = blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(fail.getResult().consumesAction() || player.isUsingItem(),
                "本源不足 50 时冰之刃不得进入蓄力");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 49,
                "拒绝起手不得扣除魔力");

        // 2. 起手后中途松手不扣费。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 100);
        blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "魔力足够时应开始蓄力");
        player.releaseUsingItem();
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 100,
                "中途取消蓄力不得扣除魔力");

        // 3. 完整蓄力发射时才扣除 50 点本源（从满上限 500 开始，避开自然恢复干扰并在第 18 刻核对）。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 500);
        blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.onEachTick(player::doTick);
        helper.runAfterDelay(18, () -> {
            final int afterLaunch = ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1);
            helper.assertTrue(afterLaunch == 450,
                    "蓄满发射必须消耗 50 点本源（预期 450，实际 " + afterLaunch + "）");
            helper.getLevel().getEntitiesOfClass(IceBolt.class, player.getBoundingBox().inflate(32),
                    bolt -> bolt.getOwner() == player).forEach(IceBolt::discard);
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "medium_arena", timeoutTicks = 30)
    public static void equipmentManaWeaponChecksSuite(final GameTestHelper helper) {
        checkTidalOathFixed80AndCreativeSpendsMana(helper);
        checkWindPerchAndAncientPlantsManaChecks(helper);
        checkVoidBladeRejectsNoTargetAndInsufficientMana(helper);
        checkFateCrossbowOnlyWagerConsumesVoidMana(helper);
        helper.succeed();
    }

    private static void checkTidalOathFixed80AndCreativeSpendsMana(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "tide-mana", new Vec3(4.5, 2, 2.5));
        final ItemStack oath = new ItemStack(TheKerllos.TIDAL_OATH.get());
        oath.getOrCreateTag().putInt("thekerllos:tide_ticks", 1000);
        player.setItemInHand(InteractionHand.MAIN_HAND, oath);

        // 不足 80 时拒绝逆流且保留全部 5 层潮汐、不进冷却。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 79);
        final var fail = oath.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(fail.getResult().consumesAction(), "不足 80 本源应拒绝逆流");
        helper.assertTrue(TidalOathItem.layers(oath) == 5 && TidalOathItem.cooldownProgress(player, 0) == 0,
                "魔力不足时不得消耗潮汐层数或进入冷却");

        // 潜行投掷在 0 魔力下仍可起手。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 0);
        player.setShiftKeyDown(true);
        oath.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "潜行投掷不应受魔力限制");
        player.stopUsingItem();
        player.setShiftKeyDown(false);

        // 满层与零层一律固定消耗 80 点。
        setPlayerMana(player, ManaAttribute.MANA1, 500, 200);
        helper.assertTrue(oath.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "魔力充足时满层逆流应释放成功");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 120,
                "潮汐之誓满层逆流也必须固定消耗 80 点");
        helper.getLevel().getEntitiesOfClass(TidalWave.class, player.getBoundingBox().inflate(4))
                .forEach(TidalWave::discard);

        // 创造模式同样正常校验并扣除魔力：0 蓝拒绝释放，满蓝扣除 80 点且同步规则保持正常倍率。
        TidalOathItem.setCooldownEnd(player, 0);
        setPlayerMana(player, ManaAttribute.MANA1, 500, 0);
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        helper.assertTrue(EquipmentManaService.rulesFor(player).multiplier() > 0,
                "创造模式下同步的耗魔规则倍率必须保持正常而非清零");
        helper.assertFalse(oath.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "创造模式 0 蓝时也必须拒绝释放逆流");
        setPlayerMana(player, ManaAttribute.MANA1, 500, 200);
        helper.assertTrue(oath.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "创造模式魔力充足时应正常释放逆流");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 120,
                "创造模式释放逆流后也必须正常扣除 80 点本源");
        helper.getLevel().getEntitiesOfClass(TidalWave.class, player.getBoundingBox().inflate(4))
                .forEach(TidalWave::discard);
        player.discard();
    }

    private static void checkWindPerchAndAncientPlantsManaChecks(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "wind-plant-mana", new Vec3(4.5, 3, 4.5));

        // 风栖弦：不足 150 拒绝，满 150 扣除 150 且不重复扣费。
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.WIND_PERCH_BOW.get()));
        setPlayerMana(player, ManaAttribute.MANA1, 500, 149);
        WindPerchBowItem.activate(player);
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(WindField.class, player.getBoundingBox().inflate(3)).isEmpty()
                        && WindPerchBowItem.cooldownProgress(player, 0) == 0,
                "不足 150 本源时风栖弦不得展开风场或进入冷却");
        setPlayerMana(player, ManaAttribute.MANA1, 500, 200);
        WindPerchBowItem.activate(player);
        final var fields = helper.getLevel().getEntitiesOfClass(WindField.class, player.getBoundingBox().inflate(3));
        helper.assertTrue(fields.size() == 1
                        && ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 50,
                "展开风场必须消耗 150 点本源");
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 50,
                "右键齐射捕获弹射物不得二次扣蓝");
        fields.forEach(WindField::discard);

        // 古植之心：不足 250 拒绝且不催熟作物，满 250 扣除 250。
        final BlockPos cropPos = new BlockPos(5, 3, 4);
        helper.setBlock(cropPos.below(), Blocks.FARMLAND.defaultBlockState());
        helper.setBlock(cropPos, Blocks.WHEAT.defaultBlockState());
        final ItemStack heart = new ItemStack(TheKerllos.HEART_OF_ANCIENT_PLANTS.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, heart);
        setPlayerMana(player, ManaAttribute.MANA1, 500, 249);
        helper.assertFalse(heart.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "不足 250 本源不得展开古植领域");
        helper.assertTrue(((CropBlock) Blocks.WHEAT).getAge(helper.getBlockState(cropPos)) == 0
                        && !player.getCooldowns().isOnCooldown(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()),
                "拒绝展开古植领域时不得催熟作物或进入冷却");
        setPlayerMana(player, ManaAttribute.MANA1, 500, 300);
        helper.assertTrue(heart.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "满 250 本源应成功展开古植领域");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 50
                        && ((CropBlock) Blocks.WHEAT).isMaxAge(helper.getBlockState(cropPos)),
                "古植之心必须消耗 250 本源并催熟范围内作物");
        helper.setBlock(cropPos, Blocks.AIR);
        helper.setBlock(cropPos.below(), Blocks.AIR);
        player.discard();
    }

    private static void checkVoidBladeRejectsNoTargetAndInsufficientMana(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "void-mana", new Vec3(2.5, 2, 2.5));
        final ItemStack blade = new ItemStack(TheKerllos.VOID_BLADE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        setPlayerMana(player, ManaAttribute.MANA2, 500, 500);

        // 1. 周围 10 格无虚无标记目标时拒绝释放、不耗蓝、不进冷却。
        final var noTarget = blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(noTarget.getResult().consumesAction(), "无标记目标时虚无吞噬必须拒绝释放");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 500
                        && !player.getCooldowns().isOnCooldown(TheKerllos.VOID_BLADE.get()),
                "无目标拒绝释放时不得耗魔或进入冷却");

        // 2. 有目标但虚无魔力不足 150：拒绝释放、保留目标标记、不进冷却。
        final Pig target = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 2.5));
        TheKerllos.VOID_BLADE.get().hurtEnemy(blade, target, player);
        setPlayerMana(player, ManaAttribute.MANA2, 500, 149);
        final var lowMana = blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(lowMana.getResult().consumesAction(), "虚无不足 150 时必须拒绝释放");
        helper.assertTrue(target.hasEffect(VoidEffects.VOID_MARK.get())
                        && !target.hasEffect(VoidEffects.ANNIHILATION.get())
                        && !player.getCooldowns().isOnCooldown(TheKerllos.VOID_BLADE.get()),
                "魔力不足时不得消耗目标标记或进入冷却");

        // 3. 魔力充足时扣除 150 虚无并施加湮灭。
        setPlayerMana(player, ManaAttribute.MANA2, 500, 200);
        final var ok = blade.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(ok.getResult().consumesAction()
                        && ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 50
                        && target.hasEffect(VoidEffects.ANNIHILATION.get()),
                "虚无充足且有目标时应消耗 150 虚无并转化湮灭");
        target.discard();
        player.discard();
    }

    private static void checkFateCrossbowOnlyWagerConsumesVoidMana(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "fate-mana", new Vec3(4.5, 3, 3.5));
        final ItemStack crossbow = new ItemStack(TheKerllos.FATE_CROSSBOW.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
        player.setHealth(16);

        // 1. 0 虚无魔力仍可执行血肉装填（仅耗 4 点生命）。
        setPlayerMana(player, ManaAttribute.MANA2, 500, 0);
        crossbow.getItem().releaseUsing(crossbow, helper.getLevel(), player,
                crossbow.getUseDuration() - FateCrossbowItem.CHARGE_TICKS);
        helper.assertTrue(CrossbowItem.isCharged(crossbow) && player.getHealth() == 12,
                "血肉装填不得消耗魔力，0 虚无时应正常装填");

        // 2. 命运对赌不足 100 虚无：拒绝释放，不扣血、不强化、不进冷却。
        setPlayerMana(player, ManaAttribute.MANA2, 500, 99);
        DomainNetwork.handleSkillA(player);
        helper.assertTrue(player.getHealth() == 12 && !FateCrossbowItem.isArmed(crossbow, player)
                        && FateCrossbowItem.cooldownProgress(player, 0) == 0
                        && ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 99,
                "虚无不足 100 时命运对赌必须拒绝且不扣生命与冷却");

        // 3. 满 100 虚无：消耗 100 虚无并献祭当前生命一半。
        setPlayerMana(player, ManaAttribute.MANA2, 500, 150);
        DomainNetwork.handleSkillA(player);
        helper.assertTrue(player.getHealth() == 6 && FateCrossbowItem.isArmed(crossbow, player)
                        && ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 50,
                "命运对赌必须消耗 100 虚无并献祭一半当前生命");
        player.discard();
    }

    private static void checkManaHudBarLayoutKeepsColorsContiguousAndSingleSideGap(final GameTestHelper helper) {
        final int[] caps = {500, 300, 200, 200};
        final int[] vals = {250, 150, 200, 100};

        // 1. 四系可见：全部实心色段自 x=0 起紧贴无间隙，全部空缺聚合在右侧单侧。
        final ManaBarLayout.Result four = ManaBarLayout.compute(vals, caps, 4, 128);
        int cursor = 0;
        for (final ManaBarLayout.Segment seg : four.filled()) {
            helper.assertTrue(seg.start() == cursor && seg.width() > 0,
                    "实心四色段必须紧密相邻，不得出现内部缝隙");
            cursor = seg.end();
        }
        helper.assertTrue(cursor == four.filledEnd() && four.filledEnd() > 0 && four.filledEnd() < 128,
                "部分消耗后实心总长应落在 (0, 128) 内");
        int missingCursor = four.filledEnd();
        for (final ManaBarLayout.Segment seg : four.missing()) {
            helper.assertTrue(seg.start() == missingCursor, "空缺段必须连续紧接在实心色段右侧");
            missingCursor = seg.end();
        }
        helper.assertTrue(missingCursor == 128, "实心段加右侧单侧空缺必须精确填满 128px");

        // 2. 未解锁第四态（count=3）：不计入第四态容量与实心段。
        final ManaBarLayout.Result three = ManaBarLayout.compute(vals, caps, 3, 128);
        helper.assertTrue(three.filled().length == 3 && three.missing().length == 3,
                "隐藏第四态时只排布前三项");
        helper.assertTrue(three.filled()[2].end() == three.filledEnd()
                        && three.missing()[0].start() == three.filledEnd()
                        && three.missing()[2].end() == 128,
                "前三项排布同样必须左侧紧贴、右侧单侧留空");

        // 3. 满蓝与空蓝边界。
        final ManaBarLayout.Result full = ManaBarLayout.compute(caps, caps, 4, 128);
        helper.assertTrue(full.filledEnd() == 128, "满魔力时右侧空缺应为 0");
        final ManaBarLayout.Result empty = ManaBarLayout.compute(new int[]{0, 0, 0, 0}, caps, 4, 128);
        helper.assertTrue(empty.filledEnd() == 0 && empty.missing()[3].end() == 128,
                "零魔力时应整条为空缺");
    }
}
