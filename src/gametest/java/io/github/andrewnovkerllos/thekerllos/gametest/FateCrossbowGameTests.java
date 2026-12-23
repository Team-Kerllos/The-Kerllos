// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import io.github.andrewnovkerllos.thekerllos.item.FateCrossbowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.enchantment.Enchantments;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class FateCrossbowGameTests {
    private static void clearArena(GameTestHelper h) {
        var box = new net.minecraft.world.phys.AABB(
                h.absolutePos(net.minecraft.core.BlockPos.ZERO),
                h.absolutePos(new net.minecraft.core.BlockPos(9, 7, 9))).inflate(2);
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(net.minecraft.world.entity.Entity::discard);
        h.setBlock(4, 4, 5, net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(4, 4, 6, net.minecraft.world.level.block.Blocks.AIR);
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void fateCrossbowCombatAndSkillSuite(GameTestHelper h) {
        checkWeaponProtection(h);
        checkFatePierce(h); clearArena(h);
        checkFateSurvival(h); clearArena(h);
        checkFateKill(h); clearArena(h);
        checkFateSkillKey(h); clearArena(h);
        checkFatePiercingKill(h); clearArena(h);
        checkFateNonLiving(h); clearArena(h);
        checkFateMiss(h); clearArena(h);
        checkFateCloud(h); clearArena(h);
        h.succeed();
    }

    private static void checkWeaponProtection(GameTestHelper h) {
        var crossbow = new ItemStack(TheKerllos.FATE_CROSSBOW.get());
        h.assertTrue(!Enchantments.MULTISHOT.canEnchant(crossbow) && !Enchantments.PIERCING.canEnchant(crossbow)
                && Enchantments.QUICK_CHARGE.canEnchant(crossbow), "逆命之弩应拒绝无效附魔并保留快速装填");
        for (var weapon : java.util.List.of(crossbow, new ItemStack(TheKerllos.WIND_PERCH_BOW.get()),
                new ItemStack(TheKerllos.TIDAL_OATH.get()))) {
            h.assertTrue(!SourceEnrichmentBasinBlockEntity.acceptsInput(weapon), "富集池误收武器 " + weapon);
        }
    }

    private static FakePlayer shooter(GameTestHelper h) {
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "fate-test"));
        p.setPos(h.absoluteVec(new Vec3(4.5, 3, 3.5)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.FATE_CROSSBOW.get()));
        p.setYRot(0);
        p.setHealth(16);
        ManaStorage.set(ManaStorage.playerMaxTag(p), ManaAttribute.MANA2, 1000);
        ManaStorage.set(ManaStorage.playerTag(p), ManaAttribute.MANA2, 1000);
        return p;
    }

    private static void draw(FakePlayer p, boolean sneak, int ticks) {
        p.setShiftKeyDown(sneak);
        var stack = p.getMainHandItem();
        stack.getItem().releaseUsing(stack, p.level(), p, stack.getUseDuration() - ticks);
    }

    private static FateArrow shot(FakePlayer p) {
        return p.level().getEntitiesOfClass(FateArrow.class, p.getBoundingBox().inflate(2),
                arrow -> arrow.getOwner() == p).get(0);
    }

    private static void checkFatePierce(GameTestHelper h) {
        var p = shooter(h);
        var a = h.spawn(EntityType.VILLAGER, 4, 3, 5);
        var b = h.spawn(EntityType.VILLAGER, 4, 3, 7);
        draw(p, false, 9);
        h.assertTrue(p.getHealth() == 16 && !CrossbowItem.isCharged(p.getMainHandItem()), "未蓄满不应扣费");
        draw(p, false, 10);
        h.assertTrue(p.getHealth() == 12 && CrossbowItem.isCharged(p.getMainHandItem()), "无箭装填失败");
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        var arrow = shot(p);
        arrow.tick();
        arrow.tick();
        arrow.discard();
        h.assertTrue(a.getHealth() == 8 && b.getHealth() == 8 && arrow.getPierceLevel() > 0, "穿透伤害错误");
        h.assertTrue(a.getEffect(MobEffects.WITHER).getDuration() == 100
                && b.getEffect(MobEffects.WITHER).getAmplifier() == 1, "凋零错误");
        h.assertTrue(!CrossbowItem.isCharged(p.getMainHandItem()) && p.getHealth() == 12, "重复扣费");
    }

    private static void empower(FakePlayer p) {
        draw(p, false, 10);
        DomainNetwork.handleSkillA(p);
    }

    private static FateArrow fire(FakePlayer p) {
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        return shot(p);
    }

    private static void checkFateSurvival(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.IRON_GOLEM, 4, 3, 6);
        empower(p);
        h.assertTrue(p.getHealth() == 6 && p.getMaxHealth() == 20, "应先装填再献祭当前生命的一半");
        var arrow = fire(p);
        arrow.tick();
        arrow.discard();
        h.assertTrue(target.getHealth() == 55 && target.hasEffect(MobEffects.WITHER), "对赌伤害错误");
        h.assertTrue(p.getHealth() == 9 && p.getEffect(MobEffects.BLINDNESS).getDuration() == 200
                && !p.hasEffect(VoidEffects.ANNIHILATION.get()), "未击杀结算错误");
    }

    private static void checkFateKill(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.VILLAGER, 4, 3, 6);
        empower(p);
        var arrow = fire(p);
        arrow.tick();
        arrow.discard();
        h.assertTrue(!target.isAlive() && p.getHealth() == 12 && p.getEffect(MobEffects.REGENERATION).getDuration() == 100
                && p.getEffect(MobEffects.REGENERATION).getAmplifier() == 2
                && !p.hasEffect(MobEffects.BLINDNESS), "击杀应返还全部献祭，不退装填费");
    }

    private static void checkFateMiss(GameTestHelper h) {
        var p = shooter(h);
        p.setHealth(4);
        draw(p, false, 10);
        h.assertTrue(!CrossbowItem.isCharged(p.getMainHandItem()) && p.getHealth() == 4, "低血量应拒绝装填");
        p.setHealth(16);
        var target = h.spawn(EntityType.VILLAGER, 4, 3, 6);
        empower(p);
        var arrow = fire(p);
        target.discard();
        h.setBlock(4, 4, 5, net.minecraft.world.level.block.Blocks.STONE);
        arrow.tick();
        var effect = p.getEffect(VoidEffects.ANNIHILATION.get());
        h.assertTrue(arrow.isRemoved() && p.getHealth() == 6 && effect != null
                && effect.getAmplifier() == 2 && effect.getDuration() == 300, "射失应施加湮灭Ⅲ十五秒");
    }

    @GameTest(template = "medium_arena", timeoutTicks = 30)
    public static void fateShieldAndWall(GameTestHelper h) {
        var p = shooter(h);
        var guard = h.spawn(EntityType.VILLAGER, 4, 3, 5);
        guard.setNoAi(true);
        guard.setNoGravity(true);
        guard.setYRot(180);
        guard.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
        guard.startUsingItem(InteractionHand.MAIN_HAND);
        h.setBlock(4, 4, 6, net.minecraft.world.level.block.Blocks.STONE);
        h.runAfterDelay(7, () -> {
            h.assertTrue(guard.isBlocking(), "测试目标尚未举盾");
            draw(p, false, 10);
            p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
            var arrow = shot(p);
            arrow.tick();
            h.assertTrue(guard.getHealth() == 8 && guard.hasEffect(MobEffects.WITHER), "举盾不应阻断逆命之弩");
            h.assertTrue(arrow.isRemoved(), "穿盾后应被同一刻遇到的墙体阻挡");
            h.succeed();
        });
    }

    private static void checkFateSkillKey(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.IRON_GOLEM, 4, 3, 6);
        var bow = p.getMainHandItem();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TheKerllos.WIND_PERCH_BOW.get()));
        h.assertTrue(DomainNetwork.skillAWeapon(p) == bow, "双持应选主手");
        DomainNetwork.handleSkillA(p);
        h.assertTrue(p.getHealth() == 16 && !CrossbowItem.isCharged(bow), "空弩不能发动技能");
        draw(p, true, 10);
        h.assertTrue(p.getHealth() == 12 && CrossbowItem.isCharged(bow), "潜行右键只应装填");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, bow);
        p.setShiftKeyDown(false);
        p.setXRot(-90);
        DomainNetwork.handleSkillA(p);
        DomainNetwork.handleSkillA(p);
        h.assertTrue(p.getHealth() == 6 && FateCrossbowItem.isArmed(bow, p)
                && FateCrossbowItem.isArmed(bow.copy(), p), "无目标应可激活，重复按键不能二次献祭");
        h.assertTrue(p.level().getEntitiesOfClass(FateArrow.class, p.getBoundingBox().inflate(2),
                arrow -> arrow.getOwner() == p).isEmpty(), "激活时不应射击");
        p.setXRot(0);
        bow.use(p.level(), p, InteractionHand.OFF_HAND);
        var arrow = shot(p);
        h.assertTrue(!CrossbowItem.isCharged(bow) && !FateCrossbowItem.isArmed(bow, p), "射出后应清除强化");
        arrow.tick();
        arrow.discard();
        h.assertTrue(target.getHealth() == 55 && p.getHealth() == 9, "应按发射时的方向飞行");
        h.assertTrue(FateCrossbowItem.cooldownProgress(p, 0) == 1F
                && FateCrossbowItem.cooldownProgress(p, 300) == 0.5F
                && FateCrossbowItem.cooldownProgress(p, 600) == 0F, "冷却应为六百刻");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.FATE_CROSSBOW.get()));
        draw(p, false, 10);
        var second = p.getMainHandItem();
        DomainNetwork.handleSkillA(p);
        h.assertTrue(p.getHealth() == 5 && CrossbowItem.isCharged(second)
                && !FateCrossbowItem.isArmed(second, p), "冷却中更换弩也不能强化，但可正常装填");
        fire(p).discard();
        h.assertTrue(!CrossbowItem.isCharged(second) && p.getHealth() == 5, "冷却中仍可射普通箭");
    }

    private static void checkFatePiercingKill(GameTestHelper h) {
        var p = shooter(h);
        var first = h.spawn(EntityType.IRON_GOLEM, 4, 3, 5);
        var second = h.spawn(EntityType.VILLAGER, 4, 3, 7);
        empower(p);
        var arrow = fire(p);
        arrow.tick();
        arrow.tick();
        arrow.discard();
        arrow.discard();
        h.assertTrue(first.getHealth() == 55 && !second.isAlive() && p.getHealth() == 12
                && !p.hasEffect(MobEffects.BLINDNESS), "穿透击杀应全额返还一次");
    }

    private static void checkFateCloud(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.IRON_GOLEM, 5, 3, 6);
        h.setBlock(4, 4, 6, net.minecraft.world.level.block.Blocks.STONE);
        draw(p, false, 10);
        var arrow = fire(p);
        arrow.tick();
        var clouds = p.level().getEntitiesOfClass(AreaEffectCloud.class, p.getBoundingBox().inflate(5),
                cloud -> cloud.getOwner() == p);
        h.assertTrue(clouds.size() == 1, "落点应生成一团虚无雾");
        var cloud = clouds.get(0);
        h.assertTrue(cloud.getRadius() == 1 && cloud.getDuration() == 60, "雾团范围或持续时间不正确");
        target.setPos(cloud.getX() + 0.75, cloud.getY(), cloud.getZ());
        for (int i = 0; i < 5; i++) h.getLevel().tickNonPassenger(cloud);
        var effect = target.getEffect(VoidEffects.ANNIHILATION.get());
        h.assertTrue(effect != null && effect.getDuration() == 200 && effect.getAmplifier() == 1,
                "接触雾团应获得湮灭Ⅱ十秒");
        for (int i = 5; i < 59; i++) h.getLevel().tickNonPassenger(cloud);
        h.assertTrue(!cloud.isRemoved(), "雾团提前消散");
        h.getLevel().tickNonPassenger(cloud);
        h.assertTrue(cloud.isRemoved(), "三秒后雾团应消散");
    }

    private static void checkFateNonLiving(GameTestHelper h) {
        var p = shooter(h);
        var boat = EntityType.BOAT.create(p.level());
        boat.setPos(p.position().add(0, 1.35, 2));
        p.level().addFreshEntity(boat);
        empower(p);
        var arrow = fire(p);
        arrow.tick();
        arrow.discard();
        h.assertTrue(!p.hasEffect(VoidEffects.ANNIHILATION.get()) && p.getHealth() == 9,
                "命中非生物实体也不应视作射失");
        boat.discard();
    }
}
