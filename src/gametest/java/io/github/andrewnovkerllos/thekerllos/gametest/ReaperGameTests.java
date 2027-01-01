// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity;
import io.github.andrewnovkerllos.thekerllos.item.ReaperItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidSoulCrystalItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 收割者与虚无魂晶的回归测试：属性、副手空置校验、魂晶回蓝、灵魂摄取与掌魂漩涡完整结算。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ReaperGameTests {
    private ReaperGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name, final Vec3 rel) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        final Vec3 pos = helper.absoluteVec(rel);
        player.setPos(pos.x, pos.y, pos.z);
        player.setNoGravity(true);
        return player;
    }

    private static void setVoidMana(final FakePlayer player, final int cap, final int current) {
        ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA2, cap);
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA2, current);
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void reaperStatsCrystalAndCastGuardsSuite(final GameTestHelper helper) {
        checkReaperStatsAndRegistry(helper);
        checkVoidSoulCrystalTriplesVoidRecovery(helper);
        checkSoulHarvestClearsDropsAndGrantsCrystal(helper);
        checkUnconditionalBacklash(helper);
        checkOffhandAndManaCastGuards(helper);
        helper.succeed();
    }

    private static void checkReaperStatsAndRegistry(final GameTestHelper helper) {
        final ItemStack reaper = new ItemStack(TheKerllos.REAPER.get());
        final var mods = reaper.getAttributeModifiers(EquipmentSlot.MAINHAND);
        final double damageMod = mods.get(Attributes.ATTACK_DAMAGE).stream()
                .mapToDouble(AttributeModifier::getAmount).sum();
        final double speedMod = mods.get(Attributes.ATTACK_SPEED).stream()
                .mapToDouble(AttributeModifier::getAmount).sum();
        helper.assertTrue(Math.abs((1.0D + damageMod) - 25.0D) < 1.0E-4D,
                "收割者基础伤害必须为 25，实际 " + (1.0D + damageMod));
        helper.assertTrue(Math.abs((4.0D + speedMod) - 1.2D) < 1.0E-4D,
                "收割者攻速必须为 1.2，实际 " + (4.0D + speedMod));
        helper.assertTrue(ManaTooltipText.isManaFrameWeapon(reaper),
                "收割者应归属含魔流光边框武器");
        helper.assertTrue(EquipmentManaRegistry.costOf(reaper).isPresent()
                        && EquipmentManaRegistry.costOf(reaper).get().attribute() == ManaAttribute.MANA2
                        && EquipmentManaRegistry.costOf(reaper).get().baseAmount() == 300,
                "收割者应注册 300 点虚无魔力基础消耗");
    }

    private static void checkVoidSoulCrystalTriplesVoidRecovery(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "soul-crystal-eat", new Vec3(0.5, 1, 0.5));
        try {
            final ItemStack crystal = new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 2);
            helper.assertTrue(crystal.isEdible() && crystal.getFoodProperties(player) != null
                            && crystal.getFoodProperties(player).canAlwaysEat(),
                    "虚无魂晶必须可食用且满饱食度也可随时吃下");

            setVoidMana(player, 2000, 100);
            ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 2000);
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 100);

            final ItemStack afterFirst = crystal.finishUsingItem(helper.getLevel(), player);
            final int manaAfterEat = ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2);
            helper.assertTrue(afterFirst.getCount() == 1 && manaAfterEat == 100,
                    "虚无魂晶已移除立即回 40% 机制，食用瞬间虚无魔力应保持 100，实际 " + manaAfterEat);
            helper.assertTrue(ManaRecovery.hasTripleRecovery(player, ManaAttribute.MANA2)
                            && ManaRecovery.remainingBoostTicks(player, ManaAttribute.MANA2) == ManaRecovery.BOOST_DURATION_TICKS,
                    "食用虚无魂晶应激活 10 秒（200 刻）虚无魔力三倍恢复加速");
            helper.assertFalse(ManaRecovery.hasTripleRecovery(player, ManaAttribute.MANA1),
                    "虚无魂晶不得加速本源恢复");

            // 上限 2000 默认单次恢复 6，三倍加速后虚无单次应恢复 18，本源仍为 6。
            ManaRecovery.restoreOne(player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 118,
                    "虚无三倍恢复单次应 +18 至 118，实际 " + ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2));
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 106,
                    "未加速的本源单次仍应 +6 至 106");

            // 再次食用只刷新时长，不叠加为 9 倍。
            afterFirst.finishUsingItem(helper.getLevel(), player);
            ManaRecovery.restoreOne(player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 136,
                    "重复食用应刷新时长而不叠加倍率，实际 " + ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2));
        } finally {
            player.discard();
        }
    }

    private static void checkSoulHarvestClearsDropsAndGrantsCrystal(final GameTestHelper helper) {
        final FakePlayer killer = newPlayer(helper, "reaper-harvest", new Vec3(0.5, 1, 0.5));
        try {
            final Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
            final List<ItemEntity> drops = new ArrayList<>();
            drops.add(new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, new ItemStack(Items.BEEF, 3)));
            drops.add(new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, new ItemStack(Items.LEATHER, 2)));

            ReaperItem.executeSoulHarvest(killer, drops);
            helper.assertTrue(drops.isEmpty(), "灵魂摄取触发后必须完全清空原有掉落物");
            helper.assertTrue(killer.getInventory().countItem(TheKerllos.VOID_SOUL_CRYSTAL.get()) == 1,
                    "灵魂摄取触发后击杀者应获得 1 枚虚无魂晶");

            // 灵魂摄取排除首领（凋灵、远古守卫者），并验证掌魂漩涡豁免同队与己方驯服宠物。
            final var level = helper.getLevel();
            final var wither = EntityType.WITHER.create(level);
            final var elder = EntityType.ELDER_GUARDIAN.create(level);
            final var cow = EntityType.COW.create(level);
            helper.assertTrue(ReaperItem.isSoulHarvestExcluded(wither), "灵魂摄取必须排除凋灵等首领");
            helper.assertTrue(ReaperItem.isSoulHarvestExcluded(elder), "灵魂摄取必须排除远古守卫者");
            helper.assertFalse(ReaperItem.isSoulHarvestExcluded(cow), "普通生物不应被灵魂摄取排除");

            final var wolf = EntityType.WOLF.create(level);
            wolf.tame(killer);
            final var horse = EntityType.HORSE.create(level);
            horse.setTamed(true);
            horse.setOwnerUUID(killer.getUUID());
            helper.assertFalse(SoulVortexEntity.isEligibleTarget(killer, wolf), "掌魂漩涡必须豁免施法者驯服的狼");
            helper.assertFalse(SoulVortexEntity.isEligibleTarget(killer, horse), "掌魂漩涡必须豁免施法者驯服的马");
            helper.assertTrue(SoulVortexEntity.isEligibleTarget(killer, cow), "非友方普通生物应受掌魂漩涡影响");

            final var scoreboard = level.getScoreboard();
            final String teamName = "kerllos_vortex_ally_" + UUID.randomUUID().toString().substring(0, 8);
            final var team = scoreboard.addPlayerTeam(teamName);
            try {
                scoreboard.addPlayerToTeam(killer.getScoreboardName(), team);
                scoreboard.addPlayerToTeam(cow.getStringUUID(), team);
                helper.assertFalse(SoulVortexEntity.isEligibleTarget(killer, cow), "掌魂漩涡必须豁免同队实体");
            } finally {
                scoreboard.removePlayerTeam(team);
            }
            wither.discard();
            elder.discard();
            cow.discard();
            wolf.discard();
            horse.discard();
        } finally {
            killer.discard();
        }
    }

    private static void checkUnconditionalBacklash(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "backlash-unconditional", new Vec3(0.5, 1, 0.5));
        try {
            player.getInventory().add(new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 20));
            SoulVortexEntity.applyBacklash(player);
            final var ann = player.getEffect(VoidEffects.ANNIHILATION.get());
            final var blind = player.getEffect(MobEffects.BLINDNESS);
            helper.assertTrue(ann != null && ann.getAmplifier() == 0 && ann.getDuration() == 200,
                    "掌魂漩涡结束必须直接无条件施加 10 秒湮灭 I");
            helper.assertTrue(blind == null,
                    "掌魂漩涡结束不得再施加失明效果");
            helper.assertTrue(player.getInventory().countItem(TheKerllos.VOID_SOUL_CRYSTAL.get()) == 20,
                    "无条件反噬不应扣减背包内虚无魂晶");
        } finally {
            player.discard();
        }
    }

    private static void checkOffhandAndManaCastGuards(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "reaper-guard", new Vec3(0.5, 1, 0.5));
        try {
            final ItemStack reaper = new ItemStack(TheKerllos.REAPER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, reaper);
            setVoidMana(player, 1000, 1000);

            // 1. 副手非空时必须拒绝释放，不扣蓝、不进冷却、不生成法阵。
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            final var offhandFail = reaper.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(offhandFail.getResult().consumesAction(), "副手非空时必须拒绝释放掌魂漩涡");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 1000
                            && !player.getCooldowns().isOnCooldown(TheKerllos.REAPER.get())
                            && helper.getLevel().getEntitiesOfClass(SoulVortexEntity.class,
                            player.getBoundingBox().inflate(4)).isEmpty(),
                    "副手非空拒绝释放时不得扣魔、不得进冷却、不得生成法阵");

            // 2. 副手清空但虚无魔力不足 300：拒绝释放。
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            setVoidMana(player, 1000, 299);
            final var lowManaFail = reaper.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(lowManaFail.getResult().consumesAction(), "虚无魔力不足 300 时必须拒绝释放");
            helper.assertTrue(!player.getCooldowns().isOnCooldown(TheKerllos.REAPER.get()),
                    "魔力不足时不得进入冷却");

            // 3. 副手为空且虚无魔力充足：消耗 300 虚无、进入 20 秒冷却并生成掌魂漩涡。
            setVoidMana(player, 1000, 500);
            final var ok = reaper.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(ok.getResult().consumesAction(), "副手为空且魔力充足应成功释放掌魂漩涡");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 200,
                    "掌魂漩涡应消耗 300 点虚无魔力");
            helper.assertTrue(ReaperItem.COOLDOWN_TICKS == 400 && player.getCooldowns().isOnCooldown(TheKerllos.REAPER.get()),
                    "释放掌魂漩涡后必须进入冷却");
            final var spawned = helper.getLevel().getEntitiesOfClass(SoulVortexEntity.class,
                    player.getBoundingBox().inflate(4));
            helper.assertTrue(spawned.size() == 1, "释放后应在脚下生成 1 个掌魂漩涡实体");
            spawned.forEach(SoulVortexEntity::discard);
        } finally {
            player.discard();
        }
    }

    @GameTest(template = "tree_arena", timeoutTicks = 130)
    public static void soulVortexPullsOnlyLivingAndDetonatesAtFiveSeconds(final GameTestHelper helper) {
        final FakePlayer caster = newPlayer(helper, "vortex-caster", new Vec3(6.5, 2, 15.5));
        final ItemStack reaper = new ItemStack(TheKerllos.REAPER.get());
        caster.setItemInHand(InteractionHand.MAIN_HAND, reaper);
        caster.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        setVoidMana(caster, 1000, 1000);
        // 背包放 20 枚魂晶：结束结算无条件施加 3 秒失明与 10 秒湮灭 III，且不扣除魂晶。
        caster.getInventory().add(new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 20));

        // 铁傀儡置于半径 14 格处检验 15 格半径内牵引与 50 伤；对照傀儡置于 17 格处检验范围外不受影响；
        // escaped 先在范围内被捕获、第 50 刻瞬移至远方检验引爆距离上限；掉落物检验非生物实体不被吸引。
        final IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(20.5, 2, 15.5));
        final IronGolem outside = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(23.5, 2, 15.5));
        final IronGolem escaped = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(10.5, 2, 15.5));
        final Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(3.5, 2, 15.5));
        final Vec3 itemAbs = helper.absoluteVec(new Vec3(10.5, 2, 15.5));
        final ItemEntity dropped = new ItemEntity(helper.getLevel(), itemAbs.x, itemAbs.y, itemAbs.z,
                new ItemStack(Items.COBBLESTONE));
        dropped.setDeltaMovement(Vec3.ZERO);
        dropped.setNoGravity(true);
        helper.getLevel().addFreshEntity(dropped);

        final float golemStartHp = golem.getHealth();
        final double golemStartY = golem.getY();
        final Vec3 droppedStart = dropped.position();

        final var result = reaper.use(helper.getLevel(), caster, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult().consumesAction(), "掌魂漩涡应成功展开");

        // 中途第 50 刻检查：生物被明显拉升向中心上方，掉落物纹丝不动；随后将 escaped 瞬移出法阵 40 格以外。
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(golem.getY() > golemStartY + 1.5D,
                    "漩涡持续期间应将范围内生物向上牵引，起始Y=" + golemStartY + " 当前Y=" + golem.getY());
            helper.assertTrue(dropped.position().distanceTo(droppedStart) < 0.1D,
                    "掌魂漩涡不得吸引非生物实体（掉落物）");
            escaped.setPos(caster.getX() + 45.0D, caster.getY(), caster.getZ());
        });

        // 5 秒（100 刻）后检查爆炸结算：铁傀儡受 50 点魔法伤害、escaped 脱离后免伤、牛被击杀、法阵移除、无条件触发 10 秒湮灭 I 且无失明。
        helper.runAfterDelay(105, () -> {
            final float golemDamage = golemStartHp - golem.getHealth();
            helper.assertTrue(Math.abs(golemDamage - 50.0F) < 0.5F,
                    "5 秒爆炸应对 15 格内被吸引生物造成 50 点魔法伤害，实际 " + golemDamage);
            helper.assertTrue(Math.abs(outside.getHealth() - 100.0F) < 0.1F,
                    "15 格范围外生物不得受到掌魂漩涡爆炸伤害");
            helper.assertTrue(Math.abs(escaped.getHealth() - 100.0F) < 0.1F,
                    "被短暂捕获但已瞬移脱离法阵的目标不得在远处受到爆炸伤害");
            helper.assertFalse(cow.isAlive(), "10 HP 的牛在 50 点爆炸伤害后应死亡");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(SoulVortexEntity.class,
                    caster.getBoundingBox().inflate(6)).isEmpty(), "爆炸结束后掌魂漩涡实体应已销毁");
            final var ann = caster.getEffect(VoidEffects.ANNIHILATION.get());
            final var blind = caster.getEffect(MobEffects.BLINDNESS);
            helper.assertTrue(ann != null && ann.getAmplifier() == 0 && blind == null,
                    "爆炸结束后必须无条件赋予施法者湮灭 I 且不得施加失明");
            helper.assertTrue(caster.getInventory().countItem(TheKerllos.VOID_SOUL_CRYSTAL.get()) >= 20,
                    "无条件结算不应扣除施法者原有虚无魂晶");
            golem.discard();
            outside.discard();
            escaped.discard();
            cow.discard();
            dropped.discard();
            caster.discard();
            helper.succeed();
        });
    }
}
