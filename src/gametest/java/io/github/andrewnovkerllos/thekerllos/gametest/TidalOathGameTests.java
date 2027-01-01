// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRitualTestAccess;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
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

    @GameTest(template = "small_arena", timeoutTicks = 50)
    public static void tidalMaterials(GameTestHelper helper) {
        var level = helper.getLevel();
        var elder = EntityType.ELDER_GUARDIAN.create(level);
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.WET_SPONGE)));
        for (int looting : new int[]{0, 3}) {
            var event = new LivingDropsEvent(elder, level.damageSources().generic(), drops, looting, false);
            TidalOathItem.onDrops(event);
            helper.assertTrue(drops.size() == 2 && drops.get(0).getItem().is(Items.WET_SPONGE),
                    "凝珠应额外掉落并保留原掉落");
            var pearl = drops.remove(1).getItem();
            helper.assertTrue(pearl.is(TheKerllos.ABYSSAL_PEARL.get())
                    && pearl.getCount() >= 2 && pearl.getCount() <= 3 + looting, "凝珠数量超出抢夺范围");
        }
        TidalOathItem.onDrops(new LivingDropsEvent(EntityType.GUARDIAN.create(level),
                level.damageSources().generic(), drops, 3, false));
        helper.assertTrue(drops.size() == 1, "普通守卫者不掉落凝珠");

        var rel = new BlockPos(4, 2, 4);
        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        var pos = helper.absolutePos(rel);
        var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(pos);
        basin.setHeld(new ItemStack(Items.SPONGE));
        var execute = IFluidHandler.FluidAction.EXECUTE;
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 450), execute);
        var input = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2), 0, 0, 0);
        input.setNoGravity(true);
        level.addFreshEntity(input);
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(!input.isRemoved() && input.getItem().getCount() == 2
                    && basin.getFluid().getAmount() < 452, "未满池不得吸收投入的本源结晶");
            basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 50), execute);
        });
        helper.runAfterDelay(16, () -> {
            var outputs = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2),
                    e -> e.getItem().is(TheKerllos.TIDAL_CRYSTAL.get()));
            helper.assertTrue(outputs.size() == 1 && ItemStack.matches(outputs.get(0).getItem(),
                    SourceEnrichmentBasinBlockEntity.createTidalCrystal())
                    && ManaStorage.get(ManaStorage.peekItemTag(outputs.get(0).getItem()), ManaAttribute.MANA1) == 525,
                    "海绵催化应产出一枚 525 本源潮汐结晶");
            helper.assertTrue(basin.getHeld().is(Items.SPONGE) && !input.isRemoved()
                    && input.getItem().getCount() == 1 && basin.getFluid().getAmount() <= 1,
                    "满池只处理一件，保留催化剂和余料");
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void tidalRitual(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(SourceRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建本源阵");
        var table = DemoCraftingBlockEntity.at(level, pos);
        var grid = table.getItems();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tidal-ritual"));
        player.setShiftKeyDown(true);
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA1, 10);
        player.setItemInHand(HAND, staff);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, HAND, hit));
        grid.setStackInSlot(4, new ItemStack(Items.TRIDENT));
        for (int i : new int[]{1, 7}) grid.setStackInSlot(i, SourceEnrichmentBasinBlockEntity.createTidalCrystal());
        for (int i : new int[]{3, 5}) grid.setStackInSlot(i, new ItemStack(TheKerllos.ABYSSAL_PEARL.get()));
        var outer = SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS;
        for (int i = 0; i < outer.length; i++) {
            var item = i < 4 ? Items.NAUTILUS_SHELL : i < 8 ? Items.PRISMARINE_CRYSTALS
                    : i < 10 ? Items.SPONGE : Items.SEA_LANTERN;
            TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level, pos.offset(outer[i]))
                    .setHeld(new ItemStack(item));
        }
        var corner = TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get().getBlockEntity(level,
                pos.offset(SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS[0]));
        corner.setHeld(SourceEnrichmentBasinBlockEntity.createTidalCrystal());
        grid.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        use.run();
        helper.assertTrue(!table.isBusy(), "九宫格四角必须留空");
        grid.setStackInSlot(0, ItemStack.EMPTY);
        use.run();
        helper.assertTrue(table.isBusy() && ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA1) == 5,
                "外围无序匹配，法杖只扣 5 点");
        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            var result = table.getResult();
            helper.assertTrue(result.is(TheKerllos.TIDAL_OATH.get())
                    && ItemStack.matches(result, RitualRecipe.TIDAL_OATH.baseResult())
                    && ManaTooltipText.isManaFrameWeapon(result)
                    && ManaTooltipText.buildLines(ManaStorage.peekItemTag(result)).get(0).getString().endsWith("1550"),
                    "潮汐之誓应显示 1550 本源，且与 JEI 样品一致");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(corner.getHeld()), ManaAttribute.MANA1) == 25,
                    "额外潮汐结晶供魔 500 后应余 25");
            helper.succeed();
        });
    }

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
        player.advance(79);
        player.wet = false;
        player.advance(250);
        player.weapon.getItem().hurtEnemy(player.weapon, helper.spawn(EntityType.PIG, 3, 2, 3), player);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 0, "离水与攻击不能叠层");
        player.wet = true;
        player.advance(1);
        helper.assertTrue(TidalOathItem.layers(player.weapon) == 1, "累计 80 刻获得一层");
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
        player.advance(400);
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
        var effect = target.getEffect(io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects.DISSOLUTION.get());
        helper.assertTrue(effect != null && effect.getAmplifier() == 4 && effect.getDuration() == 200,
                "满潮应施加十秒溶解Ⅴ");
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().mobAttack(target), 10);
        helper.assertTrue(target.getHealth() == 24, "溶解Ⅴ应使其他来源物理伤害提高一半");
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().magic(), 10);
        helper.assertTrue(target.getHealth() == 14, "溶解不能放大魔法伤害");
        helper.assertTrue(snow.getDeltaMovement().z > 0, "反推迎面弹射物");
        helper.assertTrue(player.getDeltaMovement().z > 0.5, "在水中前冲");
        helper.assertTrue(helper.getBlockState(fire).isAir() && wave.isRemoved(), "应灭火且浪后移除实体");
    }

    private static void checkDivingProjectile(GameTestHelper helper) {
        Holder player = new Holder(helper);
        TidalWave wave = new TidalWave(player, 0);
        wave.tickCount = 8;
        var pos = player.position().add(0, 13.25, 2);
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
                && wave.extent() == 8.75F && TidalWave.heightAt(6) == 12.25F, "仰视不抬高浪底，浪峰应升至 12.25 格");
        player.setYRot(90);
        player.setXRot(80);
        player.setPos(start.add(0, 2, 0));
        var edge = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 14.1, 11.1));
        var outside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 2, 11.9));
        var above = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.0, 14.4, 2.5));
        wave.tickCount++;
        wave.tick();
        helper.assertTrue(wave.position().distanceTo(start.add(3.5, 0, 0)) < 0.001 && wave.getYRot() == -90,
                "转身后浪头仍应按释放时的方向和高度直线推进");
        helper.assertTrue(edge.getHealth() == 4 && outside.getHealth() == 10 && above.getHealth() == 10,
                "转身后原方向上的浪面仍应宽 17.5 格、高 12.25 格");
        edge.discard();
        outside.discard();
        above.discard();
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
                && player.getPersistentData().getLong("thekerllos:undertow_ready") == level.getGameTime() + 120
                && !player.getCooldowns().isOnCooldown(player.weapon.getItem()), "满遮罩不能锁住投掷");
        TidalOathItem.setCooldownEnd(player, level.getGameTime() + 60);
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
        player.advance(180);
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
