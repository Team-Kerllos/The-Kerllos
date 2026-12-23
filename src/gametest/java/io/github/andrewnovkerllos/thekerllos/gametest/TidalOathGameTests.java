// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.ThrownTidalOath;
import io.github.andrewnovkerllos.thekerllos.entity.TidalWave;
import io.github.andrewnovkerllos.thekerllos.item.TidalOathItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import java.util.ArrayList;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class TidalOathGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static final class Holder extends FakePlayer {
        boolean wet;
        final ItemStack weapon = new ItemStack(TheKerllos.TIDAL_OATH.get());

        Holder(GameTestHelper helper) {
            super(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tide-test"));
            setPos(helper.absoluteVec(new Vec3(4.5, 2, 2.5)));
            setYRot(0);
            setItemInHand(HAND, weapon);
            ManaStorage.set(ManaStorage.playerMaxTag(this), ManaAttribute.MANA1, 1000);
            ManaStorage.set(ManaStorage.playerTag(this), ManaAttribute.MANA1, 1000);
        }

        @Override public boolean isInWaterRainOrBubble() { return wet; }
        @Override public boolean isInWaterOrBubble() { return wet; }

        void advance(int ticks) {
            var event = new TickEvent.PlayerTickEvent(TickEvent.Phase.END, this);
            for (int i = 0; i < ticks; i++) TidalOathItem.onPlayerTick(event);
        }
    }

    private static void clearArena(GameTestHelper helper) {
        var box = new net.minecraft.world.phys.AABB(
                helper.absolutePos(BlockPos.ZERO),
                helper.absolutePos(new BlockPos(17, 12, 15))).inflate(2);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(net.minecraft.world.entity.Entity::discard);
        helper.setBlock(new BlockPos(3, 2, 5), Blocks.AIR);
        helper.setBlock(new BlockPos(3, 1, 5), Blocks.AIR);
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void tidalOathMechanicsSuite(GameTestHelper helper) {
        checkCumulativeTide(helper); clearArena(helper);
        checkOceanHeartDrops(helper); clearArena(helper);
        checkCooldownOverlayAndThrow(helper); clearArena(helper);
        checkCreativeStaffResetsOnlyOwnWeapons(helper); clearArena(helper);
        checkHiddenLoyalty(helper); clearArena(helper);
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void tidalOathWavePhysicsSuite(GameTestHelper helper) {
        checkUndertow(helper); clearArena(helper);
        checkDivingProjectile(helper); clearArena(helper);
        checkDryWaveAndFastProjectiles(helper); clearArena(helper);
        checkWaveHeadingSurvivesSpawnSync(helper); clearArena(helper);
        checkWaveKeepsLaunchHeading(helper); clearArena(helper);
        helper.succeed();
    }

    private static void checkCumulativeTide(GameTestHelper helper) {
        Holder player = new Holder(helper);
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        player.wet = true;
        player.advance(199);
        player.wet = false;
        player.advance(250);
        player.weapon.getItem().hurtEnemy(player.weapon, helper.spawn(EntityType.PIG, 3, 2, 3), player);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 0, "离水与攻击不能叠层");
        player.wet = true;
        player.advance(1);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 1, "累计 200 刻获得一层");
        player.advance(1050);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 5, "最多五层");
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 1.2) < 0.00001
                && player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0.25, "满层属性错误");
        player.setItemInHand(HAND, ItemStack.EMPTY);
        player.advance(1);
        helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed
                && player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0, "换手后应移除增益");
    }

    private static void checkUndertow(GameTestHelper helper) {
        Holder player = new Holder(helper);
        player.wet = true;
        player.advance(1000);
        var target = helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(6.5, 2, 5.5));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
        target.setHealth(60);
        var snow = new Snowball(player.level(), player.getX(), player.getY() + 0.6, player.getZ() + 3);
        snow.setDeltaMovement(0, 0, -1);
        player.level().addFreshEntity(snow);
        var fire = new BlockPos(3, 2, 5);
        helper.setBlock(fire.below(), Blocks.NETHERRACK);
        helper.setBlock(fire, Blocks.FIRE);
        player.weapon.use(player.level(), player, HAND);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 0, "应消耗全部潮汐");
        helper.assertTrue(player.weapon.use(player.level(), player, HAND).getResult() == InteractionResult.FAIL,
                "冷却期间禁止再次施法");
        var wave = player.level().getEntitiesOfClass(TidalWave.class, player.getBoundingBox()).get(0);
        for (int i = 0; i < 25; i++) {
            wave.tickCount++;
            wave.tick();
        }
        helper.assertTrue(target.getHealth() == 39 && target.getDeltaMovement().z > 0, "满层造成一次 21 点伤害并击退");
        helper.assertTrue(snow.getDeltaMovement().z > 0, "反推迎面弹射物");
        helper.assertTrue(player.getDeltaMovement().z > 0.5, "在水中前冲");
        helper.assertTrue(helper.getBlockState(fire).isAir() && wave.isRemoved(), "应灭火且浪后移除实体");
    }

    private static void checkDivingProjectile(GameTestHelper helper) {
        Holder player = new Holder(helper);
        TidalWave wave = new TidalWave(player, 0);
        wave.tickCount = 8;
        var pos = player.position().add(0, 8, 2);
        var diving = new Snowball(player.level(), pos.x, pos.y, pos.z);
        var above = new Snowball(player.level(), pos.x + 1, pos.y, pos.z);
        diving.setDeltaMovement(0, -2, -2);
        above.setDeltaMovement(0, 0, -2);
        player.level().addFreshEntity(diving);
        player.level().addFreshEntity(above);
        wave.tick();
        helper.assertTrue(diving.getDeltaMovement().z > 0 && above.getDeltaMovement().z < 0,
                "仅斜穿浪顶的雪球应被反弹");
        diving.discard();
        above.discard();
        wave.discard();
    }

    private static void checkDryWaveAndFastProjectiles(GameTestHelper helper) {
        Holder player = new Holder(helper);
        var target = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 5.5));
        var snow = new Snowball(player.level(), player.getX(), player.getY() + 0.6, player.getZ() + 5.5);
        snow.setDeltaMovement(0, 0, -3);
        player.level().addFreshEntity(snow);
        player.weapon.use(player.level(), player, HAND);
        var wave = player.level().getEntitiesOfClass(TidalWave.class, player.getBoundingBox()).get(0);
        for (int i = 0; i < 6; i++) {
            wave.tickCount++;
            wave.tick();
        }
        helper.assertTrue(target.getHealth() == 4 && player.getDeltaMovement().z == 0, "零层伤害 6，陆地不前冲");
        helper.assertTrue(snow.getDeltaMovement().z > 0, "高速迎面弹射物应在穿浪前反弹");
        player.setShiftKeyDown(true);
        player.weapon.use(player.level(), player, HAND);
        helper.assertTrue(player.isUsingItem(), "逆流冷却不应影响投掷");
        wave.discard();
    }

    private static void checkWaveHeadingSurvivesSpawnSync(GameTestHelper helper) {
        Holder player = new Holder(helper);
        var level = helper.getLevel();
        var type = TheKerllos.TIDAL_WAVE.get();
        for (int yaw : new int[]{-90, 90, -45, 135, 0, 180}) {
            player.setYRot(yaw);
            player.setXRot(85);
            var wave = new TidalWave(player, 0);
            var replica = new TidalWave(type, level);
            // 按真实跟踪顺序处理生成和速度同步，覆盖首次客户端刻之前的朝向变化。
            new ServerEntity(level, wave, type.updateInterval(), type.trackDeltas(), packet -> {})
                    .sendPairingData(player, packet -> {
                        if (packet instanceof ClientboundAddEntityPacket spawn) {
                            replica.recreateFromPacket(spawn);
                        } else if (packet instanceof ClientboundSetEntityMotionPacket motion) {
                            replica.lerpMotion(motion.getXa() / 8000.0, motion.getYa() / 8000.0, motion.getZa() / 8000.0);
                        }
                    });
            player.setYRot(yaw + 90);
            level.tickNonPassenger(wave);
            double angle = Math.toRadians(yaw);
            Vec3 expected = new Vec3(-Math.sin(angle), 0, Math.cos(angle));
            helper.assertTrue(wave.position().distanceTo(player.position().add(expected.scale(0.5))) < 0.001,
                    "浪头实际位移偏离发射方向，角度 " + yaw);
            helper.assertTrue(Vec3.directionFromRotation(0, replica.getYRot()).distanceTo(expected) < 0.001,
                    "速度同步后浪花显示方向偏离实际位移，角度 " + yaw + "，收到 " + replica.getYRot());
        }
    }

    private static void checkWaveKeepsLaunchHeading(GameTestHelper helper) {
        Holder player = new Holder(helper);
        player.setYRot(-90);
        player.setXRot(-80);
        var wave = new TidalWave(player, 0);
        Vec3 start = player.position();
        // 在首个实体刻之前就转身，确保取的是释放瞬间的方向。
        player.setYRot(0);
        for (int i = 0; i < 6; i++) {
            wave.tickCount++;
            wave.tick();
        }
        helper.assertTrue(wave.position().distanceTo(start.add(3, 0, 0)) < 0.001
                && TidalWave.heightAt(6) == 7, "仰视不抬高浪底，浪峰应升至七格");
        player.setYRot(90);
        player.setXRot(80);
        player.setPos(start.add(0, 2, 0));
        var edge = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 8.5, 7.3));
        var outside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 2, 8.3));
        var above = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 9.2, 2.5));
        wave.tickCount++;
        wave.tick();
        helper.assertTrue(wave.position().distanceTo(start.add(3.5, 0, 0)) < 0.001 && wave.getYRot() == -90,
                "转身后浪头仍应按释放时的方向和高度直线推进");
        helper.assertTrue(edge.getHealth() == 4 && outside.getHealth() == 10 && above.getHealth() == 10,
                "转身后原方向上的浪面仍应宽十格、高七格");
        wave.discard();
    }

    private static void checkOceanHeartDrops(GameTestHelper helper) {
        Holder player = new Holder(helper);
        var victim = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 5.5));
        var attack = player.damageSources().playerAttack(player);
        var event = new LivingDropsEvent(victim, attack, new ArrayList<>(), 0, true);
        long seed = 0;
        do {
            victim.getRandom().setSeed(++seed);
        } while (victim.getRandom().nextInt(100) != 0 && seed < 10000);
        victim.getRandom().setSeed(seed);
        TidalOathItem.onDrops(event);
        helper.assertTrue(event.getDrops().size() == 1 && event.getDrops().iterator().next().getItem()
                .is(Items.HEART_OF_THE_SEA), "命中百分之一掉落时应追加一颗海洋之心");
        event.getDrops().clear();
        player.setItemInHand(HAND, ItemStack.EMPTY);
        victim.getRandom().setSeed(seed);
        TidalOathItem.onDrops(event);
        helper.assertTrue(event.getDrops().isEmpty(), "其他武器不应获得掉落");
        player.setItemInHand(HAND, player.weapon);
        var other = new Holder(helper);
        other.getRandom().setSeed(seed);
        TidalOathItem.onDrops(new LivingDropsEvent(other, attack, event.getDrops(), 0, true));
        helper.assertTrue(event.getDrops().isEmpty(), "玩家不应掉落海洋之心");
    }

    private static void checkCooldownOverlayAndThrow(GameTestHelper helper) {
        Holder player = new Holder(helper);
        var level = player.level();
        player.weapon.use(level, player, HAND);
        helper.assertTrue(TidalOathItem.cooldownProgress(player, 0) == 1
                && !player.getCooldowns().isOnCooldown(player.weapon.getItem()), "满遮罩不能锁住投掷");
        TidalOathItem.setCooldownEnd(player, level.getGameTime() + 150);
        helper.assertTrue(TidalOathItem.cooldownProgress(player, 0) == 0.5F
                && TidalOathItem.cooldownProgress(player, 0.5F) < 0.5F, "逆流遮罩应按剩余时间连续下降");
        player.setShiftKeyDown(true);
        player.weapon.use(level, player, HAND);
        player.weapon.releaseUsing(level, player, player.weapon.getUseDuration() - 10);
        var spears = level.getEntitiesOfClass(ThrownTidalOath.class, player.getBoundingBox().inflate(1));
        helper.assertTrue(spears.size() == 1 && TidalOathItem.cooldownProgress(player, 0) == 0.5F,
                "冷却期间能投出三叉戟且保留逆流冷却");
        spears.get(0).discard();
        TidalOathItem.setCooldownEnd(player, level.getGameTime());
        helper.assertTrue(TidalOathItem.cooldownProgress(player, 0) == 0, "到期后遮罩应消失");
    }

    private static void checkCreativeStaffResetsOnlyOwnWeapons(GameTestHelper helper) {
        Holder player = new Holder(helper);
        Holder other = new Holder(helper);
        var level = player.level();
        var staff = new ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get());
        var weapons = java.util.List.of(TheKerllos.KERLLOS_BLADE.get(), TheKerllos.VOID_BLADE.get(),
                TheKerllos.HEART_OF_ANCIENT_PLANTS.get(), Items.BOW, Items.TRIDENT);
        player.setItemInHand(HAND, staff);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        weapons.forEach(item -> player.getCooldowns().addCooldown(item, 200));
        player.getCooldowns().addCooldown(Items.ENDER_PEARL, 20);
        other.getCooldowns().addCooldown(TheKerllos.VOID_BLADE.get(), 200);
        TidalOathItem.setCooldownEnd(player, level.getGameTime() + 300);
        TidalOathItem.setCooldownEnd(other, level.getGameTime() + 300);
        helper.assertTrue(staff.use(level, player, HAND).getResult() == InteractionResult.FAIL
                && TidalOathItem.cooldownProgress(player, 0) == 1
                && weapons.stream().allMatch(player.getCooldowns()::isOnCooldown), "非创造玩家不能重置冷却");
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        player.setShiftKeyDown(true);
        staff.use(level, player, HAND);
        helper.assertTrue(TidalOathItem.cooldownProgress(player, 0) == 1, "搭建手势不能触发重置");
        player.setShiftKeyDown(false);
        staff.use(level, player, HAND);
        helper.assertTrue(TidalOathItem.cooldownProgress(player, 0) == 0
                && weapons.stream().noneMatch(player.getCooldowns()::isOnCooldown), "应清除自身所有武器冷却");
        helper.assertTrue(player.getCooldowns().isOnCooldown(Items.ENDER_PEARL)
                && other.getCooldowns().isOnCooldown(TheKerllos.VOID_BLADE.get())
                && TidalOathItem.cooldownProgress(other, 0) == 1, "不影响非武器和其他玩家");
        player.setItemInHand(HAND, player.weapon);
        helper.assertTrue(player.weapon.use(level, player, HAND).getResult().consumesAction(), "重置后应能立即施放逆流");
    }

    private static void checkHiddenLoyalty(GameTestHelper helper) {
        Holder player = new Holder(helper);
        var stack = player.weapon;
        helper.assertTrue(!stack.hasFoil() && !stack.isEnchanted() && EnchantmentHelper.getLoyalty(stack) == 3,
                "应自带不显示的忠诚 III");
        player.wet = true;
        player.advance(420);
        player.setShiftKeyDown(true);
        stack.use(player.level(), player, HAND);
        helper.assertTrue(player.isUsingItem(), "潜行右键应蓄力");
        stack.releaseUsing(player.level(), player, stack.getUseDuration() - 10);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "投出应移除原物品");
        var spear = player.level().getEntitiesOfClass(ThrownTidalOath.class, player.getBoundingBox().inflate(1)).get(0);
        CompoundTag data = new CompoundTag();
        spear.addAdditionalSaveData(data);
        data.putBoolean("DealtDamage", true);
        spear.readAdditionalSaveData(data);
        spear.setOwner(player);
        spear.tick();
        helper.assertTrue(spear.isNoPhysics(), "命中后忠诚应触发返回");
        spear.playerTouch(player);
        var returned = player.getMainHandItem();
        helper.assertTrue(returned.is(TheKerllos.TIDAL_OATH.get()) && returned.getDamageValue() == 1
                && TidalOathItem.layers(returned) == 2 && spear.isRemoved(), "回收应保留潮汐并只损耗一次耐久");
    }
}
