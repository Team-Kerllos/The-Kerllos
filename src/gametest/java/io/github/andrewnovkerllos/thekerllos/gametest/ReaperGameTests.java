// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity;
import io.github.andrewnovkerllos.thekerllos.item.ReaperItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidSoulCrystalItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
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
        checkVoidSoulCrystalRestoresFortyPercentCap(helper);
        checkSoulHarvestClearsDropsAndGrantsCrystal(helper);
        checkSoulTollRoundingAndPenaltyBoundary(helper);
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
        helper.assertTrue(Math.abs((1.0D + damageMod) - 9.0D) < 1.0E-4D,
                "收割者基础伤害必须为 9，实际 " + (1.0D + damageMod));
        helper.assertTrue(Math.abs((4.0D + speedMod) - 1.2D) < 1.0E-4D,
                "收割者攻速必须为 1.2，实际 " + (4.0D + speedMod));
        helper.assertTrue(ManaTooltipText.isManaFrameWeapon(reaper),
                "收割者应归属含魔流光边框武器");
        helper.assertTrue(EquipmentManaRegistry.costOf(reaper).isPresent()
                        && EquipmentManaRegistry.costOf(reaper).get().attribute() == ManaAttribute.MANA2
                        && EquipmentManaRegistry.costOf(reaper).get().baseAmount() == 300,
                "收割者应注册 300 点虚无魔力基础消耗");
    }

    private static void checkVoidSoulCrystalRestoresFortyPercentCap(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "soul-crystal-eat", new Vec3(0.5, 1, 0.5));
        try {
            final ItemStack crystal = new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 2);
            helper.assertTrue(crystal.isEdible() && crystal.getFoodProperties(player) != null
                            && crystal.getFoodProperties(player).canAlwaysEat(),
                    "虚无魂晶必须可食用且满饱食度也可随时吃下");

            setVoidMana(player, 1000, 100);
            final ItemStack afterFirst = crystal.finishUsingItem(helper.getLevel(), player);
            final int manaAfterFirst = ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2);
            helper.assertTrue(afterFirst.getCount() == 1 && manaAfterFirst == 500,
                    "上限 1000 吃下虚无魂晶应恢复 400 至 500，实际 " + manaAfterFirst);

            // 再次食用不应超过上限 1000。
            setVoidMana(player, 1000, 850);
            afterFirst.finishUsingItem(helper.getLevel(), player);
            final int manaAfterSecond = ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2);
            helper.assertTrue(manaAfterSecond == 1000,
                    "虚无魂晶回蓝不得超过当前虚无上限，实际 " + manaAfterSecond);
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
        } finally {
            killer.discard();
        }
    }

    private static void checkSoulTollRoundingAndPenaltyBoundary(final GameTestHelper helper) {
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(0) == 0, "0 的 75% 应为 0");
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(1) == 1, "1 的 75% 四舍五入应为 1");
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(2) == 2, "2 的 75% 四舍五入应为 2");
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(3) == 2, "3 的 75% 四舍五入应为 2");
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(12) == 9, "12 的 75% 应为 9");
        helper.assertTrue(SoulVortexEntity.roundSeventyFivePercent(13) == 10, "13 的 75% 四舍五入应为 10");

        // 12 枚 -> 扣 9 (< 10) -> 剩余 3 枚，触发 10 秒湮灭 III 与 3 秒失明。
        final FakePlayer p12 = newPlayer(helper, "toll-12", new Vec3(0.5, 1, 0.5));
        try {
            p12.getInventory().add(new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 12));
            final int removed = SoulVortexEntity.deductSoulToll(p12);
            helper.assertTrue(removed == 9
                            && p12.getInventory().countItem(TheKerllos.VOID_SOUL_CRYSTAL.get()) == 3,
                    "12 枚魂晶应扣除 9 枚、剩 3 枚");
            final var ann = p12.getEffect(VoidEffects.ANNIHILATION.get());
            final var blind = p12.getEffect(MobEffects.BLINDNESS);
            helper.assertTrue(ann != null && ann.getAmplifier() == 2 && ann.getDuration() == 200,
                    "扣除不足 10 枚必须施加 10 秒湮灭 III");
            helper.assertTrue(blind != null && blind.getDuration() == 60,
                    "扣除不足 10 枚必须施加 3 秒失明");
        } finally {
            p12.discard();
        }

        // 13 枚 -> 扣 10 (>= 10) -> 剩余 3 枚，不触发反噬效果。
        final FakePlayer p13 = newPlayer(helper, "toll-13", new Vec3(0.5, 1, 0.5));
        try {
            p13.getInventory().add(new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 13));
            final int removed = SoulVortexEntity.deductSoulToll(p13);
            helper.assertTrue(removed == 10
                            && p13.getInventory().countItem(TheKerllos.VOID_SOUL_CRYSTAL.get()) == 3,
                    "13 枚魂晶四舍五入应扣除 10 枚、剩 3 枚");
            helper.assertFalse(p13.hasEffect(VoidEffects.ANNIHILATION.get()) || p13.hasEffect(MobEffects.BLINDNESS),
                    "扣除满 10 枚不得施加湮灭或失明反噬");
        } finally {
            p13.discard();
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

            // 3. 副手为空且虚无魔力充足：消耗 300 虚无、进入 30 秒冷却并生成掌魂漩涡。
            setVoidMana(player, 1000, 500);
            final var ok = reaper.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(ok.getResult().consumesAction(), "副手为空且魔力充足应成功释放掌魂漩涡");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA2) == 200,
                    "掌魂漩涡应消耗 300 点虚无魔力");
            helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.REAPER.get()),
                    "释放掌魂漩涡后必须进入冷却");
            final var spawned = helper.getLevel().getEntitiesOfClass(SoulVortexEntity.class,
                    player.getBoundingBox().inflate(4));
            helper.assertTrue(spawned.size() == 1, "释放后应在脚下生成 1 个掌魂漩涡实体");
            spawned.forEach(SoulVortexEntity::discard);
        } finally {
            player.discard();
        }
    }

    @GameTest(template = "medium_arena", timeoutTicks = 130)
    public static void soulVortexPullsOnlyLivingAndDetonatesAtFiveSeconds(final GameTestHelper helper) {
        final FakePlayer caster = newPlayer(helper, "vortex-caster", new Vec3(4.5, 2, 4.5));
        final ItemStack reaper = new ItemStack(TheKerllos.REAPER.get());
        caster.setItemInHand(InteractionHand.MAIN_HAND, reaper);
        caster.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        setVoidMana(caster, 1000, 1000);
        // 背包放 4 枚魂晶：结算扣除 3 枚 (< 10)，应触发反噬。
        caster.getInventory().add(new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get(), 4));

        // 铁傀儡（100 HP）用于检验精准 30 点魔法伤害与持续漩涡抬升；普通牛检验多目标击杀；掉落物检验非生物实体不被吸引。
        final IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(7.5, 2, 4.5));
        final Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(2.5, 2, 4.5));
        final Vec3 itemAbs = helper.absoluteVec(new Vec3(6.5, 2, 4.5));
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

        // 中途第 50 刻检查：生物被明显拉升向中心上方，掉落物纹丝不动。
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(golem.getY() > golemStartY + 1.5D,
                    "漩涡持续期间应将范围内生物向上牵引，起始Y=" + golemStartY + " 当前Y=" + golem.getY());
            helper.assertTrue(dropped.position().distanceTo(droppedStart) < 0.1D,
                    "掌魂漩涡不得吸引非生物实体（掉落物）");
        });

        // 5 秒（100 刻）后检查爆炸结算：铁傀儡受 30 点魔法伤害、牛被击杀、法阵移除、4 枚魂晶扣 3 剩 1 并触发湮灭 III 与失明。
        helper.runAfterDelay(105, () -> {
            final float golemDamage = golemStartHp - golem.getHealth();
            helper.assertTrue(Math.abs(golemDamage - 30.0F) < 0.5F,
                    "5 秒爆炸应对被吸引生物造成 30 点魔法伤害，实际 " + golemDamage);
            helper.assertFalse(cow.isAlive(), "10 HP 的牛在 30 点爆炸伤害后应死亡");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(SoulVortexEntity.class,
                    caster.getBoundingBox().inflate(6)).isEmpty(), "爆炸结束后掌魂漩涡实体应已销毁");
            final var ann = caster.getEffect(VoidEffects.ANNIHILATION.get());
            final var blind = caster.getEffect(MobEffects.BLINDNESS);
            helper.assertTrue(ann != null && ann.getAmplifier() == 2 && blind != null,
                    "灵魂扣除不足 10 枚时爆炸后应赋予施法者湮灭 III 与失明");
            golem.discard();
            cow.discard();
            dropped.discard();
            caster.discard();
            helper.succeed();
        });
    }
}
