// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.DayNightSlash;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class DayNightCycleGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private DayNightCycleGameTests() {
    }

    private static FakePlayer newHolder(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setPos(helper.absoluteVec(new Vec3(4.5, 2.0, 2.5)));
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        player.setItemInHand(HAND, new ItemStack(TheKerllos.DAY_NIGHT_CYCLE.get()));
        ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 500);
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 300);
        return player;
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void dayNightPassiveAndActiveSuite(GameTestHelper helper) {
        checkBaseStatsAndRegistryContract(helper);
        checkPassiveDayNightTwilightAndPersistence(helper);
        checkActiveBalanceSpeedDualEffectsAndSourceRecovery(helper);
        helper.succeed();
    }

    private static void checkBaseStatsAndRegistryContract(GameTestHelper helper) {
        ItemStack stack = new ItemStack(TheKerllos.DAY_NIGHT_CYCLE.get());
        double attackDamage = 1.0d;
        for (AttributeModifier mod : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE)) {
            attackDamage += mod.getAmount();
        }
        double attackSpeed = 4.0d;
        for (AttributeModifier mod : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED)) {
            attackSpeed += mod.getAmount();
        }
        helper.assertTrue(Math.abs(attackDamage - 8.0d) < 1.0E-4d,
                "昼夜轮生基础伤害应为 8，实际 " + attackDamage);
        helper.assertTrue(Math.abs(attackSpeed - 1.6d) < 1.0E-4d,
                "昼夜轮生攻击速度应为 1.6，实际 " + attackSpeed);
        helper.assertTrue(stack.is(net.minecraft.tags.ItemTags.SWORDS)
                && new ItemStack(TheKerllos.KERLLOS_BLADE.get()).is(net.minecraft.tags.ItemTags.SWORDS)
                && new ItemStack(TheKerllos.VOID_BLADE.get()).is(net.minecraft.tags.ItemTags.SWORDS),
                "三把剑都要进入原版剑标签");
        helper.assertTrue(stack.is(TheKerllosTags.ENRICHMENT_BLACKLIST),
                "昼夜轮生必须在富集池黑名单内");
        helper.assertTrue(ManaTooltipText.isManaFrameWeapon(stack),
                "昼夜轮生应支持含魔武器霓虹边框");
    }

    private static void checkPassiveDayNightTwilightAndPersistence(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long savedTime = level.getDayTime();
        FakePlayer player = newHolder(helper, "dn-passive");
        ItemStack weapon = player.getMainHandItem();
        try {
            // 1. 白昼（6000）：额外 5%~30% 伤害 + 每次攻击叠 1 层日辉，不回血
            level.setDayTime(6000L);
            helper.assertTrue(DayNightCycleItem.isDay(level) && !DayNightCycleItem.isTwilight(level),
                    "6000 应判定为白昼非晨昏");
            var dummy = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 4.5));
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0d);
            dummy.setHealth(200.0F);
            player.setHealth(10.0F);
            for (int i = 0; i < 5; i++) {
                float before = dummy.getHealth();
                dummy.invulnerableTime = 0;
                helper.assertTrue(dummy.hurt(player.damageSources().playerAttack(player), 8.0F),
                        "白昼第 " + (i + 1) + " 次攻击应命中");
                float dealt = before - dummy.getHealth();
                helper.assertTrue(dealt >= 8.0F * 1.049F && dealt <= 8.0F * 1.301F,
                        "白昼伤害应在 8.4..10.4 区间，实际 " + dealt);
            }
            helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 5,
                    "白昼 5 次有效攻击应获得 5 层日辉");
            helper.assertTrue(DayNightCycleItem.moonLayers(weapon) == 0,
                    "白昼不应积累月华");
            helper.assertTrue(Math.abs(player.getHealth() - 10.0F) < 1.0E-4F,
                    "白昼攻击不应触发夜晚吸血");

            // 2. 夜晚（18000）：不加白昼伤，吸血造成伤害的 5%~30%，每次叠 1 层月华，且保留日辉
            level.setDayTime(18000L);
            helper.assertTrue(!DayNightCycleItem.isDay(level) && !DayNightCycleItem.isTwilight(level),
                    "18000 应判定为夜晚非晨昏");
            for (int i = 0; i < 5; i++) {
                float beforeMob = dummy.getHealth();
                player.setHealth(10.0F);
                dummy.invulnerableTime = 0;
                helper.assertTrue(dummy.hurt(player.damageSources().playerAttack(player), 8.0F),
                        "夜晚第 " + (i + 1) + " 次攻击应命中");
                float dealt = beforeMob - dummy.getHealth();
                float healed = player.getHealth() - 10.0F;
                helper.assertTrue(Math.abs(dealt - 8.0F) < 1.0E-4F,
                        "夜晚不应附加白昼增伤，实际 " + dealt);
                helper.assertTrue(healed >= 8.0F * 0.049F && healed <= 8.0F * 0.301F,
                        "夜晚吸血应在 0.4..2.4 区间，实际 " + healed);
            }
            helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 5 && DayNightCycleItem.moonLayers(weapon) == 5,
                    "夜晚 5 次攻击后应拥有 5 层月华并跨昼夜保留 5 层日辉");

            // 3. 黎明与黄昏：验证 10% 概率双触发
            level.setDayTime(23500L);
            helper.assertTrue(DayNightCycleItem.isTwilight(level), "23500 应属于黎明晨昏时段");
            level.setDayTime(12000L);
            helper.assertTrue(DayNightCycleItem.isTwilight(level), "12000 应属于黄昏晨昏时段");
            long dualSeed = 0L;
            do {
                player.getRandom().setSeed(++dualSeed);
            } while (player.getRandom().nextFloat() >= DayNightCycleItem.TWILIGHT_DUAL_CHANCE && dualSeed < 10000L);
            player.getRandom().setSeed(dualSeed);
            player.setHealth(10.0F);
            float beforeDual = dummy.getHealth();
            dummy.invulnerableTime = 0;
            dummy.hurt(player.damageSources().playerAttack(player), 8.0F);
            float dualDealt = beforeDual - dummy.getHealth();
            helper.assertTrue(dualDealt > 8.39F && player.getHealth() > 10.3F,
                    "黄昏命中 10% 双触发时应同时增伤与吸血");
            helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 6 && DayNightCycleItem.moonLayers(weapon) == 6,
                    "黄昏双触发应同时积累日辉与月华");

            // 4. 20 层上限验证
            DayNightCycleItem.setLayers(weapon, 20, 20);
            for (int i = 0; i < 10; i++) {
                DayNightCycleItem.recordSunHit(weapon);
                DayNightCycleItem.recordMoonHit(weapon);
            }
            helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 20 && DayNightCycleItem.moonLayers(weapon) == 20,
                    "日辉与月华各自上限必须锁死在 20 层");
            dummy.discard();
        } finally {
            level.setDayTime(savedTime);
            player.discard();
        }
    }

    private static void checkActiveBalanceSpeedDualEffectsAndSourceRecovery(GameTestHelper helper) {
        FakePlayer player = newHolder(helper, "dn-active");
        ItemStack weapon = player.getMainHandItem();
        double baseSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);

        // 叠层不足时拒绝施放
        DayNightCycleItem.setLayers(weapon, 0, 0);
        helper.assertTrue(weapon.use(player.level(), player, HAND).getResult() == InteractionResult.FAIL,
                "两种层数都为零时应拒绝开启日月同辉");
        helper.assertFalse(DayNightCycleItem.isBalanced(player), "失败后不应进入平衡状态");

        var mana = ManaStorage.playerTag(player);
        helper.assertTrue(ManaStorage.get(mana, ManaAttribute.MANA1) == 300, "缺层不能扣魔");
        DayNightCycleItem.setLayers(weapon, 2, 2);
        ManaStorage.set(mana, ManaAttribute.MANA1, 149);
        helper.assertTrue(weapon.use(player.level(), player, HAND).getResult() == InteractionResult.FAIL
                && DayNightCycleItem.sunLayers(weapon) == 2 && DayNightCycleItem.moonLayers(weapon) == 2
                && !DayNightCycleItem.isBalanced(player), "本源不足不消耗层数");
        ManaStorage.set(mana, ManaAttribute.MANA1, 300);
        helper.assertTrue(weapon.use(player.level(), player, HAND).getResult().consumesAction(),
                "拥有日辉与月华各 1 层以上应能开启日月同辉");
        helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 0 && DayNightCycleItem.moonLayers(weapon) == 0
                && ManaStorage.get(mana, ManaAttribute.MANA1) == 150,
                "应消耗全部日辉与月华及 150 本源");
        helper.assertTrue(DayNightCycleItem.isBalanced(player)
                && DayNightCycleItem.balanceRemainingTicks(player) == 120L,
                "应立即进入 120 刻（6 秒）平衡状态");
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - baseSpeed * 1.15d) < 1.0E-5d,
                "平衡状态移速应提高 15%");

        // 平衡期间攻击必同时触发白昼增伤 + 夜晚吸血 + 双计数
        var target = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 4.5));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0d);
        target.setHealth(100.0F);
        player.setHealth(10.0F);
        target.hurt(player.damageSources().playerAttack(player), 8.0F);
        float dealt = 100.0F - target.getHealth();
        helper.assertTrue(dealt >= 8.0F * 1.049F && player.getHealth() > 10.3F,
                "平衡期间攻击应同时触发增伤与吸血");
        helper.assertTrue(DayNightCycleItem.sunLayers(weapon) == 1 && DayNightCycleItem.moonLayers(weapon) == 1,
                "平衡期间攻击应同时积累日辉与月华");

        var weak = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(5.5, 2, 4.5));
        weak.setHealth(1);
        player.setHealth(5);
        weak.hurt(player.damageSources().playerAttack(player), 10);
        helper.assertTrue(player.getHealth() >= 5.5F, "过量伤害也应计入吸血");

        // 本源魔力自然恢复速度提高 50%（仅限 MANA1，且低基数通过半点余量精确 +50%）
        var cap = ManaStorage.playerMaxTag(player);
        var cur = ManaStorage.playerTag(player);
        ManaStorage.set(cap, ManaAttribute.MANA1, 2000); // 基础恢复 = 1 + 5 = 6，+50% = 9
        ManaStorage.set(cap, ManaAttribute.MANA2, 2000); // 虚无不受影响，仍为 6
        ManaStorage.set(cur, ManaAttribute.MANA1, 0);
        ManaStorage.set(cur, ManaAttribute.MANA2, 0);
        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(cur, ManaAttribute.MANA1) == 9,
                "平衡状态下本源自然恢复应由 6 提升至 9 (+50%)，实际 " + ManaStorage.get(cur, ManaAttribute.MANA1));
        helper.assertTrue(ManaStorage.get(cur, ManaAttribute.MANA2) == 6,
                "非本源属性自然恢复不应受日月同辉加成");

        // 低基数（cap=100，基础恢复=1）：2 次恢复应精确获得 3 点（+50%）
        ManaStorage.set(cap, ManaAttribute.MANA1, 100);
        ManaStorage.set(cur, ManaAttribute.MANA1, 0);
        ManaRecovery.clearSourceHalfCarry(player);
        ManaRecovery.restoreOne(player);
        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(cur, ManaAttribute.MANA1) == 3,
                "低恢复基数下两次恢复应共得 3 点（精确 +50%），实际 " + ManaStorage.get(cur, ManaAttribute.MANA1));

        ManaStorage.set(cur, ManaAttribute.MANA1, 150);
        DayNightCycleItem.setBalanceUntil(player, player.level().getGameTime() + 20);
        for (int tick = 0; tick < 99; tick++) player.getCooldowns().tick();
        helper.assertTrue(weapon.use(player.level(), player, HAND).getResult() == InteractionResult.FAIL
                && DayNightCycleItem.balanceRemainingTicks(player) == 20
                && ManaStorage.get(cur, ManaAttribute.MANA1) == 150
                && DayNightCycleItem.sunLayers(weapon) == 2 && DayNightCycleItem.moonLayers(weapon) == 2,
                "第 99 刻仍在冷却，不扣层、不扣魔、不刷新平衡");
        player.getCooldowns().tick();
        helper.assertTrue(weapon.use(player.level(), player, HAND).getResult().consumesAction()
                && ManaStorage.get(cur, ManaAttribute.MANA1) == 0
                && DayNightCycleItem.sunLayers(weapon) == 0 && DayNightCycleItem.moonLayers(weapon) == 0
                && DayNightCycleItem.balanceRemainingTicks(player) == 120
                && player.getCooldowns().isOnCooldown(weapon.getItem()),
                "第 100 刻可耗尽新层数并刷新平衡至 6 秒，重新进入冷却");

        // 平衡结束后，移速与本源恢复立即回归常态
        DayNightCycleItem.setBalanceUntil(player, player.level().getGameTime());
        DayNightCycleItem.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        helper.assertFalse(DayNightCycleItem.isBalanced(player), "到期后平衡状态应结束");
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - baseSpeed) < 1.0E-5d,
                "平衡结束后应移除 15% 移速增益");
        ManaStorage.set(cap, ManaAttribute.MANA1, 2000);
        ManaStorage.set(cur, ManaAttribute.MANA1, 0);
        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(cur, ManaAttribute.MANA1) == 6,
                "平衡结束后本源恢复应回归基础值 6");

        target.discard();
        weak.discard();
        player.discard();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void slashRangeAndThinWall(GameTestHelper helper) {
        var p = newHolder(helper, "dn-range");
        // small_arena 尺寸 17x9x15：沿 +X（yaw=-90）方向测试精确 12 格射程
        p.setPos(helper.absoluteVec(new Vec3(1.5, 2.0, 7.5)));
        p.setYRot(-90.0F);
        p.setXRot(0.0F);
        var near = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(13.3, 2.0, 7.5));
        near.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0d);
        near.setHealth(20.0F);
        var far = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(15.0, 2.0, 7.5));
        var shot = new DayNightSlash(p, -18.0F, true);
        Vec3 start = shot.position();
        for (int i = 0; i < DayNightSlash.LIFE; i++) helper.getLevel().tickNonPassenger(shot);
        helper.assertTrue(shot.isRemoved() && Math.abs(start.distanceTo(shot.position()) - 12.0d) < 0.001d
                && near.getHealth() == 8.0F && far.getHealth() == 10.0F, "射程须从玩家起算十二格且剑气伤害为 12");
        // 玻璃板中面位于 z=3.5，与起点相距 0.5 格。
        p.setPos(helper.absoluteVec(new Vec3(4.5, 2.0, 3.0)));
        p.setYRot(0.0F);
        helper.setBlock(new BlockPos(4, 3, 3), Blocks.GLASS_PANE);
        var blocked = new DayNightSlash(p, 18.0F, false);
        helper.getLevel().tickNonPassenger(blocked);
        helper.assertTrue(blocked.isRemoved(), "剑气首段不得穿过贴身玻璃板");
        near.discard();
        far.discard();
        p.discard();
        helper.succeed();
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void piercingDualSlashAndWallBlocking(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = newHolder(helper, "dn-slash");
        player.setPos(helper.absoluteVec(new Vec3(4.5, 2.0, 1.5)));
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        ItemStack weapon = player.getMainHandItem();

        for (boolean solar : new boolean[]{true, false}) {
            var single = newHolder(helper, solar ? "dn-sun" : "dn-moon");
            var sword = single.getMainHandItem();
            DayNightCycleItem.setLayers(sword, solar ? 1 : 0, solar ? 0 : 1);
            helper.assertTrue(sword.use(level, single, HAND).getResult().consumesAction()
                    && DayNightCycleItem.sunLayers(sword) + DayNightCycleItem.moonLayers(sword) == 0
                    && DayNightCycleItem.tryLaunchSlash(single), "单属性最后一层应可发动");
            var shots = level.getEntitiesOfClass(DayNightSlash.class, single.getBoundingBox().inflate(3));
            helper.assertTrue(shots.size() == 1 && shots.get(0).isSolar() == solar, "应只发射已有属性");
            shots.get(0).discard();
            single.discard();
        }

        // 非平衡状态下不应发射剑气
        helper.assertFalse(DayNightCycleItem.tryLaunchSlash(player), "未开启日月同辉时不应发射剑气");

        DayNightCycleItem.setLayers(weapon, 7, 3);
        weapon.use(level, player, HAND);

        var mob1 = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 2.8));
        var mob2 = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 4.1));
        var mob3 = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 5.4));
        // 在 z=6 筑起石墙，墙后 z=7.3 放一只生物验证不穿墙
        for (int dx = 3; dx <= 5; dx++) {
            for (int dy = 2; dy <= 4; dy++) {
                helper.setBlock(new BlockPos(dx, dy, 6), Blocks.STONE);
            }
        }
        var behindWall = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.5, 2.0, 7.3));
        for (var m : new net.minecraft.world.entity.LivingEntity[]{mob1, mob2, mob3, behindWall}) {
            m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30.0d);
            m.setHealth(30.0F);
        }

        helper.assertTrue(DayNightCycleItem.tryLaunchSlash(player), "平衡状态下应成功发射首道日辉剑气");
        var slashes = level.getEntitiesOfClass(DayNightSlash.class, player.getBoundingBox().inflate(3.0d));
        helper.assertTrue(slashes.size() == 1, "应只生成一道剑气");
        DayNightSlash slash = slashes.get(0);
        helper.assertTrue(slash.isSolar() && slash.slashRoll() == -18.0F,
                "首道剑气应为日辉剑气 (-18°)");

        // 验证网络包同步不破坏锁定朝向与日辉/月华属性
        var type = TheKerllos.DAY_NIGHT_SLASH.get();
        player.setYRot(63);
        player.setXRot(-24);
        var angled = new DayNightSlash(player, 18, false);
        var replica = new DayNightSlash(type, level);
        new ServerEntity(level, angled, type.updateInterval(), type.trackDeltas(), p -> {})
                .sendPairingData(player, packet -> {
                    if (packet instanceof ClientboundAddEntityPacket spawn) {
                        replica.recreateFromPacket(spawn);
                    } else if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket data) {
                        replica.getEntityData().assignValues(data.packedItems());
                    } else if (packet instanceof ClientboundSetEntityMotionPacket motion) {
                        replica.lerpMotion(motion.getXa() / 8000.0, motion.getYa() / 8000.0, motion.getZa() / 8000.0);
                    }
                });
        helper.assertTrue(Math.abs(replica.getYRot() - 63) < 1.5F
                        && replica.slashYaw() == 63 && replica.slashPitch() == -24
                        && replica.slashRoll() == 18 && !replica.isSolar(),
                "剑气速度同步后不应覆盖水平朝向，并应正确同步月华属性");

        for (int i = 0; i < DayNightSlash.LIFE + 2 && !slash.isRemoved(); i++) {
            level.tickNonPassenger(slash);
        }

        helper.assertTrue(Math.abs(mob1.getHealth() - 11.0F) < 0.01F
                && Math.abs(mob2.getHealth() - 11.0F) < 0.01F
                && Math.abs(mob3.getHealth() - 11.0F) < 0.01F,
                "双色剑气应贯穿路径上全部三只生物并按施放前七层日辉各造成一次 19 点伤害");
        helper.assertTrue(Math.abs(behindWall.getHealth() - 30.0F) < 0.01F,
                "剑气遇石墙阻挡后应消散且不伤害墙后生物");
        helper.assertTrue(slash.isRemoved(), "撞墙后剑气实体应移除");

        mob1.discard();
        mob2.discard();
        mob3.discard();
        behindWall.discard();
        // 8 刻间隔后再次挥剑，验证第二刀交替斩出月华剑气 (+18°)
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        helper.runAfterDelay(DayNightCycleItem.SLASH_INTERVAL_TICKS, () -> {
            helper.assertTrue(DayNightCycleItem.tryLaunchSlash(player), "间隔 8 刻后应能斩出第二道剑气");
            var second = level.getEntitiesOfClass(DayNightSlash.class, player.getBoundingBox().inflate(3.0d));
            helper.assertTrue(second.size() == 1 && !second.get(0).isSolar() && second.get(0).slashRoll() == 18.0F,
                    "第二道剑气应交替为月华剑气 (+18°)");
            second.forEach(net.minecraft.world.entity.Entity::discard);
            player.discard();
            helper.succeed();
        });
    }
}
