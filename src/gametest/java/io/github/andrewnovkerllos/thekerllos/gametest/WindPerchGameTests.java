// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.WindField;
import io.github.andrewnovkerllos.thekerllos.item.WindPerchBowItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class WindPerchGameTests {
    private static FakePlayer holder(GameTestHelper h) {
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "wind-test"));
        p.setPos(h.absoluteVec(new Vec3(4.5, 3, 4.5)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.WIND_PERCH_BOW.get()));
        p.setYRot(0);
        ManaStorage.set(ManaStorage.playerMaxTag(p), ManaAttribute.MANA1, 1000);
        ManaStorage.set(ManaStorage.playerTag(p), ManaAttribute.MANA1, 1000);
        return p;
    }

    private static void advance(FakePlayer p, int count) {
        var event = new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p);
        for (int i = 0; i < count; i++) WindPerchBowItem.onPlayerTick(event);
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void windPerchSyncSuite(GameTestHelper h) {
        checkWindSpeed(h);
        checkWindVolley(h);
        checkWindExpiry(h);
        h.succeed();
    }

    private static void checkWindSpeed(GameTestHelper h) {
        var p = holder(h);
        double base = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        advance(p, 399);
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) == base, "移速提前生效");
        advance(p, 100);
        h.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - base * 1.2) < 1e-6, "移速应增加两成");
        advance(p, 1);
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) == base, "五秒后应还原");
        advance(p, 300);
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) > base, "第二轮未触发");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        advance(p, 1);
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) == base, "换手后移速残留");
    }

    @GameTest(template = "medium_arena", timeoutTicks = 30)
    public static void windGravity(GameTestHelper h) {
        var p = holder(h);
        advance(p, 200);
        var bow = (WindPerchBowItem) TheKerllos.WIND_PERCH_BOW.get();
        Arrow first = new Arrow(h.getLevel(), p);
        Arrow next = new Arrow(h.getLevel(), p);
        for (var arrow : List.of(first, next)) {
            bow.customArrow(arrow);
            arrow.setDeltaMovement(0, 0, 0.3);
            h.getLevel().addFreshEntity(arrow);
        }
        h.succeedWhen(() -> {
            h.assertTrue(first.tickCount == 1 && next.tickCount == 1, "等待两支箭飞行一刻");
            h.assertTrue(Math.abs(first.getDeltaMovement().y + 0.025) < 1e-5
                    && Math.abs(next.getDeltaMovement().y + 0.05) < 1e-5, "仅第一箭重力减半");
            first.discard();
            next.discard();
        });
    }

    private static WindField activate(GameTestHelper h, FakePlayer p) {
        WindPerchBowItem.activate(p);
        WindPerchBowItem.activate(p);
        var fields = h.getLevel().getEntitiesOfClass(WindField.class, p.getBoundingBox().inflate(2));
        h.assertTrue(fields.size() == 1 && WindPerchBowItem.cooldownProgress(p, 0) == 1, "重复激活或冷却错误");
        return fields.get(0);
    }

    private static Projectile spawn(WindField field, EntityType<? extends Projectile> type, double x) {
        Projectile shot = type.create(field.level());
        shot.setPos(field.position().add(x, 0, 0));
        shot.setDeltaMovement(-0.5, 0, 0);
        field.level().addFreshEntity(shot);
        return shot;
    }

    private static void checkWindVolley(GameTestHelper h) {
        var p = holder(h);
        var field = activate(h, p);
        for (var type : List.of(EntityType.SNOWBALL, EntityType.ARROW, EntityType.SPECTRAL_ARROW,
                EntityType.EGG, EntityType.FIREBALL, EntityType.SMALL_FIREBALL)) {
            var projectile = spawn(field, type, 1);
            if (projectile instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        }
        var trident = spawn(field, EntityType.TRIDENT, 1);
        var oath = spawn(field, TheKerllos.THROWN_TIDAL_OATH.get(), 1);
        var pearl = spawn(field, EntityType.ENDER_PEARL, 1);
        var own = spawn(field, EntityType.ARROW, 1);
        own.setOwner(p);
        var outside = spawn(field, EntityType.SNOWBALL, 5.01);
        field.tick();
        h.assertTrue(field.icon(5) > 0 && field.icon(6) == 0 && !pearl.isRemoved()
                && !own.isRemoved() && !outside.isRemoved(), "白名单、自身或半径判定错误");
        own.discard();
        pearl.discard();
        outside.discard();
        TheKerllos.WIND_PERCH_BOW.get().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        var shots = h.getLevel().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(2),
                shot -> shot.getOwner() == p && !(shot instanceof WindField));
        h.assertTrue(field.isRemoved() && shots.size() == 6, "齐射数量错误");
        for (var ignored : List.of(trident, oath)) {
            h.assertTrue(!ignored.isRemoved() && ignored.getOwner() == null && ignored.getDeltaMovement().x == -0.5,
                    "风场不得捕获、改向或接管三叉戟");
            ignored.discard();
        }
        for (var shot : shots) {
            h.assertTrue(shot.getDeltaMovement().z > 1, "齐射未朝准星");
            if (shot instanceof AbstractArrow arrow) {
                h.assertTrue(arrow.pickup == AbstractArrow.Pickup.DISALLOWED, "反射不能赋予拾取权限");
            }
            if (shot instanceof AbstractHurtingProjectile fire) h.assertTrue(fire.zPower > 0, "火球加速度未反转");
            shot.discard();
        }
        WindPerchBowItem.activate(p);
        h.assertTrue(h.getLevel().getEntitiesOfClass(WindField.class, p.getBoundingBox().inflate(2)).isEmpty(), "冷却失效");
    }

    private static void checkWindExpiry(GameTestHelper h) {
        var p = holder(h);
        var field = activate(h, p);
        for (int i = 0; i < 12; i++) spawn(field, EntityType.EGG, 1);
        field.tick();
        var extra = spawn(field, EntityType.EGG, 1);
        for (int i = 1; i < 199; i++) field.tick();
        h.assertTrue(!field.isRemoved() && field.icon(11) > 0 && !extra.isRemoved(), "风场提前结束或超过十二枚");
        extra.discard();
        field.tick();
        h.assertTrue(field.isRemoved() && h.getLevel().getEntitiesOfClass(Projectile.class,
                p.getBoundingBox().inflate(2)).isEmpty(), "十秒到期应消散");
    }
}
