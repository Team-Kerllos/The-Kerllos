// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class FateCrossbowGameTests {
    private static FakePlayer shooter(GameTestHelper h) {
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "fate-test"));
        p.setPos(h.absoluteVec(new Vec3(4.5, 3, 3.5)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.FATE_CROSSBOW.get()));
        p.setYRot(0);
        p.setHealth(16);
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

    @GameTest(template = "ability_arena")
    public static void fatePierce(GameTestHelper h) {
        var p = shooter(h);
        var a = h.spawn(EntityType.VILLAGER, 4, 3, 5);
        var b = h.spawn(EntityType.VILLAGER, 4, 3, 7);
        draw(p, false, 5);
        h.assertTrue(p.getHealth() == 16 && !CrossbowItem.isCharged(p.getMainHandItem()), "未蓄满不应扣费");
        draw(p, false, 25);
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
        h.succeed();
    }

    @GameTest(template = "ability_arena")
    public static void fateSurvival(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.IRON_GOLEM, 4, 3, 6);
        DomainNetwork.handleSkillA(p);
        h.assertTrue(p.getHealth() == 6 && p.getMaxHealth() == 20, "应先装填再献祭当前生命的一半");
        var arrow = shot(p);
        arrow.tick();
        arrow.discard();
        h.assertTrue(target.getHealth() == 55 && target.hasEffect(MobEffects.WITHER), "对赌伤害错误");
        h.assertTrue(p.getHealth() == 9 && p.getEffect(MobEffects.BLINDNESS).getDuration() == 200
                && !p.hasEffect(VoidEffects.ANNIHILATION.get()), "未击杀结算错误");
        h.succeed();
    }

    @GameTest(template = "ability_arena")
    public static void fateKill(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.VILLAGER, 4, 3, 6);
        draw(p, false, 25);
        DomainNetwork.handleSkillA(p);
        var arrow = shot(p);
        arrow.tick();
        arrow.discard();
        h.assertTrue(!target.isAlive() && p.getHealth() == 12 && p.hasEffect(MobEffects.ABSORPTION)
                && !p.hasEffect(MobEffects.BLINDNESS), "击杀应返还全部献祭，不退装填费");
        h.succeed();
    }

    @GameTest(template = "ability_arena")
    public static void fateMiss(GameTestHelper h) {
        var p = shooter(h);
        p.setHealth(4);
        draw(p, false, 25);
        h.assertTrue(!CrossbowItem.isCharged(p.getMainHandItem()) && p.getHealth() == 4, "低血量应拒绝装填");
        p.setHealth(16);
        var target = h.spawn(EntityType.VILLAGER, 4, 3, 6);
        DomainNetwork.handleSkillA(p);
        var arrow = shot(p);
        target.discard();
        h.setBlock(4, 4, 5, net.minecraft.world.level.block.Blocks.STONE);
        arrow.tick();
        var effect = p.getEffect(VoidEffects.ANNIHILATION.get());
        h.assertTrue(arrow.isRemoved() && p.getHealth() == 6 && effect != null
                && effect.getAmplifier() == 1 && effect.getDuration() == 300, "射失应施加湮灭Ⅱ十五秒");
        h.succeed();
    }

    @GameTest(template = "ability_arena")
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
            draw(p, false, 25);
            p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
            var arrow = shot(p);
            arrow.tick();
            h.assertTrue(guard.getHealth() == 8 && guard.hasEffect(MobEffects.WITHER), "举盾不应阻断逆命之弩");
            h.assertTrue(arrow.isRemoved(), "穿盾后应被同一刻遇到的墙体阻挡");
            h.succeed();
        });
    }

    @GameTest(template = "ability_arena")
    public static void fateSkillKey(GameTestHelper h) {
        var p = shooter(h);
        var target = h.spawn(EntityType.IRON_GOLEM, 4, 3, 6);
        var bow = p.getMainHandItem();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TheKerllos.WIND_PERCH_BOW.get()));
        h.assertTrue(DomainNetwork.skillAWeapon(p) == bow, "双持应选主手");
        draw(p, true, 25);
        h.assertTrue(p.getHealth() == 12 && CrossbowItem.isCharged(bow), "潜行右键只应装填");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, bow);
        p.setShiftKeyDown(false);
        p.setXRot(-90);
        DomainNetwork.handleSkillA(p);
        h.assertTrue(p.getHealth() == 12 && CrossbowItem.isCharged(bow), "未锁定不应消耗装填或生命");
        p.setXRot(0);
        DomainNetwork.handleSkillA(p);
        var arrow = shot(p);
        h.assertTrue(p.getHealth() == 6 && !CrossbowItem.isCharged(bow), "副手按键应直接发动对赌");
        arrow.tick();
        arrow.discard();
        h.assertTrue(target.getHealth() == 55 && p.getHealth() == 9, "按键对赌结算错误");
        h.succeed();
    }
}
