// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops;
import io.github.andrewnovkerllos.thekerllos.MysticLeafDrops;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import io.github.andrewnovkerllos.thekerllos.entity.UsurperOrb;
import io.github.andrewnovkerllos.thekerllos.item.UsurperItem;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameType;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server integration tests: only loaded by the gametest source set/run. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ItemAbilityGameTests {
    private static final String ARENA = "ability_arena";
    private static final String COMPACT_ARENA = "compact_arena";
    private static final String TINY = "tiny";
    private static final Map<UUID, List<Spawn>> SPAWNS = new HashMap<>();
    private static final List<FreezeProbe> FREEZE_PROBES = new ArrayList<>();

    private ItemAbilityGameTests() {
    }

    @GameTest(template = "tree_arena", timeoutTicks = 30)
    public static void usurperCastAndSuppress(GameTestHelper helper) {
        var caster = player(helper, new Vec3(4.5, 2, 4.5));
        var staff = TheKerllos.USURPER.get();
        caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(staff));
        var hand = InteractionHand.MAIN_HAND;
        DomainNetwork.handleSkillA(caster);
        helper.assertTrue(UsurperItem.remaining(caster) == 0, "无标记不冷却");
        helper.assertTrue(staff.use(helper.getLevel(), caster, hand).getResult().consumesAction()
                && !staff.use(helper.getLevel(), caster, hand).getResult().consumesAction(), "普通施法应受独立冷却限制");
        var orb = helper.getLevel().getEntitiesOfClass(UsurperOrb.class, caster.getBoundingBox().inflate(2)).get(0);
        helper.assertTrue(Math.abs(orb.getDeltaMovement().length() - 2.4D) < 0.05D,
                "篡位者普攻魔力弹飞行速度应提高 50% 至 2.4，实际 " + orb.getDeltaMovement().length());
        helper.setBlock(6, 2, 4, Blocks.STONE);
        orb.setPos(caster.getX(), caster.getY() + 0.5, caster.getZ());
        orb.shoot(1, 0, 0, UsurperOrb.SPEED, 0);
        var victim = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(4.5, 2, 6.3));
        var orbOutside = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(4.5, 2, 7.1));
        var activeBoundary = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(24.5, 2, 4.5));
        var activeOutside = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(24.5, 2, 5.5));
        helper.getLevel().tickNonPassenger(orb);
        helper.assertTrue(orb.isRemoved(), "撞墙后魔力弹应消失");
        assertHealth(helper, orbOutside, 100);
        orbOutside.discard();
        // 主动技能边界内（20 格）与边界外（>20 格）分别挂标记，核验 20 格球形半径。
        activeBoundary.addEffect(new MobEffectInstance(VoidEffects.VOID_MARK.get(), 240, 0));
        activeOutside.addEffect(new MobEffectInstance(VoidEffects.VOID_MARK.get(), 240, 3));
        var mark = VoidEffects.VOID_MARK.get();
        for (int i = 0; i < 5; i++) {
            if (i > 0) UsurperItem.impact(caster, orb, victim.position(), victim);
            var effect = victim.getEffect(mark);
            helper.assertTrue(effect != null && effect.getAmplifier() == Math.min(3, i)
                    && effect.getDuration() == 240, "标记必须逐级升至四级且每次刷新为 12 秒");
            assertHealth(helper, victim, 90 - i * 10);
            if (i == 1) {
                checkEffect(helper, victim, MobEffects.MOVEMENT_SLOWDOWN, 200, 1);
                checkEffect(helper, caster, MobEffects.MOVEMENT_SPEED, 200, 0);
            } else if (i == 2) {
                checkEffect(helper, victim, MobEffects.WEAKNESS, 200, 1);
                checkEffect(helper, caster, MobEffects.DAMAGE_BOOST, 200, 0);
            } else if (i == 3) {
                checkEffect(helper, victim, MobEffects.WITHER, 160, 1);
                checkEffect(helper, caster, MobEffects.ABSORPTION, 200, 1);
                caster.removeEffect(MobEffects.ABSORPTION);
            }
        }
        helper.assertTrue(!caster.hasEffect(MobEffects.ABSORPTION), "满级不得再次触发升级奖励");
        var second = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(2, 2, 4.5));
        var third = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(4.5, 2, 3));
        var boss = helper.spawnWithNoFreeWill(EntityType.WITHER, new Vec3(9.5, 2, 4.5));
        for (int i = 0; i < 4; i++) UsurperItem.impact(caster, orb, boss.position(), boss);
        checkEffect(helper, boss, mark, 240, 3);
        assertHealth(helper, boss, boss.getMaxHealth() - 40);
        boss.setPos(caster.getX() + 1, caster.getY(), caster.getZ());
        second.addEffect(new MobEffectInstance(mark, 240, 1));
        third.addEffect(new MobEffectInstance(mark, 240, 2));
        helper.assertTrue(ManaStorage.get(ManaStorage.playerTag(caster), ManaAttribute.MANA2) == 1000, "普攻不耗魔");
        ManaStorage.set(ManaStorage.playerTag(caster), ManaAttribute.MANA2, 149);
        DomainNetwork.handleSkillA(caster);
        helper.assertTrue(victim.hasEffect(mark) && UsurperItem.remaining(caster) == 0, "魔力不足不引爆");
        ManaStorage.set(ManaStorage.playerTag(caster), ManaAttribute.MANA2, 1000);
        DomainNetwork.handleSkillA(caster);
        assertHealth(helper, victim, 30);
        assertHealth(helper, boss, boss.getMaxHealth() - 40 - 35);
        boss.discard();
        assertHealth(helper, second, 90);
        assertHealth(helper, third, 90);
        checkEffect(helper, second, CrumbEffects.STUN.get(), 80, 0);
        checkEffect(helper, second, MobEffects.MOVEMENT_SLOWDOWN, 400, 1);
        checkEffect(helper, third, CrumbEffects.CRUMB_FRAGILE.get(), 300, 1);
        assertHealth(helper, activeBoundary, 90);
        assertHealth(helper, activeOutside, 100);
        helper.assertTrue(!victim.hasEffect(mark) && !second.hasEffect(mark) && !third.hasEffect(mark)
                && !activeBoundary.hasEffect(mark) && activeOutside.hasEffect(mark), "只消耗半径 20 格内的标记");
        activeBoundary.discard();
        activeOutside.discard();
        helper.assertTrue(UsurperItem.remaining(caster) == 300 && caster.getCooldowns().isOnCooldown(staff),
                "技能 A 和普通施法冷却独立");
        // 验证篡位者普攻冷却精确为 2.5 秒（50 刻）。
        for (int t = 0; t < 49; t++) caster.getCooldowns().tick();
        helper.assertTrue(caster.getCooldowns().isOnCooldown(staff), "篡位者普攻第 49 刻仍应处于冷却中");
        caster.getCooldowns().tick();
        helper.assertFalse(caster.getCooldowns().isOnCooldown(staff), "篡位者普攻第 50 刻（2.5 秒）后必须解除冷却");
        second.addEffect(new MobEffectInstance(mark, 240));
        DomainNetwork.handleSkillA(caster);
        helper.assertTrue(second.hasEffect(mark) && ManaStorage.get(ManaStorage.playerTag(caster), ManaAttribute.MANA2) == 850,
                "主动冷却期间不能再次消耗魔力或标记");
        caster.discard();
        helper.succeed();
    }

    private static void checkEffect(GameTestHelper helper, LivingEntity entity, net.minecraft.world.effect.MobEffect type,
                                    int ticks, int amplifier) {
        var effect = entity.getEffect(type);
        helper.assertTrue(effect != null && effect.getDuration() == ticks && effect.getAmplifier() == amplifier,
                "状态时间或等级错误：" + type.getDescriptionId());
    }

    @GameTest(template = "tree_arena", timeoutTicks = 20)
    public static void voidBladeConsumesOnlyMarksWithinTenBlocks(final GameTestHelper helper) {
        final FakePlayer caster = player(helper, new Vec3(2.5, 2, 2.5));
        final Pig boundary = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(22.5, 2, 2.5));
        final Pig outside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(22.5, 2, 3.5));
        final var sword = TheKerllos.VOID_BLADE.get();
        final var stack = new ItemStack(sword);
        caster.setItemInHand(InteractionHand.MAIN_HAND, stack);
        sword.hurtEnemy(stack, boundary, caster);
        sword.hurtEnemy(stack, outside, caster);
        helper.assertTrue(boundary.getEffect(VoidEffects.VOID_MARK.get()).getDuration() == 300,
                "A melee hit must mark its target for 15 seconds");
        var cast = sword.use(helper.getLevel(), caster, InteractionHand.MAIN_HAND);
        helper.assertTrue(cast.getResult().consumesAction() && !caster.isUsingItem(),
                "Right-click must cast immediately and leave no held-use state");
        helper.assertTrue(caster.getCooldowns().getCooldownPercent(sword, 0) == 1.0F,
                "A successful cast must start the item cooldown");
        final MobEffectInstance effect = boundary.getEffect(VoidEffects.ANNIHILATION.get());
        helper.assertTrue(effect != null && effect.getDuration() == 160 && effect.getAmplifier() == 0
                && !boundary.hasEffect(VoidEffects.VOID_MARK.get()), "Range boundary must receive Annihilation I");
        helper.assertTrue(outside.hasEffect(VoidEffects.VOID_MARK.get())
                && !outside.hasEffect(VoidEffects.ANNIHILATION.get()), "Sphere must exclude the diagonal beyond 20 blocks");
        sword.hurtEnemy(stack, boundary, caster);
        var repeat = sword.use(helper.getLevel(), caster, InteractionHand.MAIN_HAND);
        helper.assertTrue(!repeat.getResult().consumesAction() && boundary.hasEffect(VoidEffects.VOID_MARK.get()),
                "Right-click during cooldown must leave the new mark untouched");
        outside.discard();
        caster.discard();

        boundary.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 180, 4));
        boundary.setAbsorptionAmount(4);
        final float maxHealth = boundary.getMaxHealth();
        final ServerLevel level = helper.getLevel();
        for (int i = 0; i < 26; i++) level.tickNonPassenger(boundary);
        assertHealth(helper, boundary, maxHealth);
        for (int i = 0; i < 7; i++) level.tickNonPassenger(boundary);
        assertHealth(helper, boundary, maxHealth * 0.80F);
        for (int i = 0; i < 30; i++) level.tickNonPassenger(boundary);
        assertHealth(helper, boundary, maxHealth * 0.64F);
        for (int i = 0; i < 90; i++) level.tickNonPassenger(boundary);
        assertHealth(helper, boundary, maxHealth * 0.32768F);
        for (int i = 0; i < 8; i++) level.tickNonPassenger(boundary);
        // 到期伤害通过 server.tell(TickTask) 延迟到刻末结算，交给真实服务端刻执行后核对。
        helper.runAfterDelay(2, () -> {
            assertHealth(helper, boundary, maxHealth * 0.17768F);
            helper.assertTrue(boundary.getAbsorptionAmount() == 4,
                    "Expiry damage must bypass resistance and preserve absorption hearts");
            boundary.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 40)
    public static void annihilationLevelAndRemoval(final GameTestHelper helper) {
        final Pig expired = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2, 2.5));
        final Pig cleansed = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 2.5));
        expired.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(), 5, 1));
        cleansed.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(), 5, 1));
        cleansed.removeEffect(VoidEffects.ANNIHILATION.get());
        helper.runAfterDelay(16, () -> {
            assertHealth(helper, expired, expired.getMaxHealth() * 0.80F);
            assertHealth(helper, cleansed, cleansed.getMaxHealth());
            expired.discard();
            cleansed.discard();
            helper.succeed();
        });
    }

    private static void assertHealth(GameTestHelper helper, LivingEntity entity, float expected) {
        helper.assertTrue(Math.abs(entity.getHealth() - expected) < 0.01F,
                "Expected health " + expected + ", got " + entity.getHealth());
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 30)
    public static void iceBoltDisappearsOnBlockImpact(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(1.5, 2, 2.5));
        helper.setBlock(3, 2, 2, Blocks.STONE);
        final IceBolt bolt = new IceBolt(helper.getLevel(), player);
        bolt.setPos(player.getX(), player.getY() + 0.5, player.getZ());
        bolt.setNoGravity(true);
        bolt.launch(new Vec3(1, 0, 0));
        helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "Ice bolt must spawn");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(bolt.isRemoved(), "Ice bolt must disappear after hitting the wall");
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 30)
    public static void iceBoltDisappearsOnEntityImpact(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(1.5, 2, 2.5));
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 2.5));
        pig.setNoGravity(true);
        final float health = pig.getHealth();
        final IceBolt bolt = new IceBolt(helper.getLevel(), player);
        bolt.setPos(player.getX(), player.getY() + 0.4, player.getZ());
        bolt.setNoGravity(true);
        bolt.launch(new Vec3(1, 0, 0));
        helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "Ice bolt must spawn");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(bolt.isRemoved(), "Ice bolt must disappear after hitting a living entity");
            helper.assertTrue(pig.getHealth() < health, "The impact must actually damage the target");
            // GameTest callbacks can run before the END-phase restore (vanilla subtracts 2).
            helper.assertTrue(pig.getTicksFrozen() >= 138, "Impact must start the full freeze hold");
            pig.discard();
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 30)
    public static void switchingHotbarCancelsAllOrbiters(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(2.5, 2, 2.5));
        final List<Spawn> spawns = record(player);
        for (int attempt = 0; attempt < 3; attempt++) {
            player.getInventory().selected = 0;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.KERLLOS_BLADE.get()));
            TheKerllos.KERLLOS_BLADE.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.isUsingItem(), "Blade use must begin charging");
            // Exercise the same packet-handler path as a real hotbar switch; do NOT call releaseUsing.
            switchHotbar(player, 1);
            helper.assertTrue(player.getInventory().selected == 1, "The actual hotbar slot must change");
            helper.assertFalse(player.isUsingItem(), "Switching slots must stop using the blade");
        }
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(spawns.size() == 12, "Three attempts must each spawn exactly four orbiters");
            helper.assertTrue(spawns.stream().allMatch(spawn -> spawn.bolt.isRemoved()),
                    "Switching slots must not leave orbiters behind");
            cleanup(player, spawns);
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 40)
    public static void changingSelectedStackIsCaughtByServerTick(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(2.5, 2, 2.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.KERLLOS_BLADE.get()));
        final List<Spawn> spawns = record(player);
        TheKerllos.KERLLOS_BLADE.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(spawns.size() == 4, "A charge must create four orbiters");
        // Simulate an inventory mutation that bypasses stopUsingItem and its callback.
        player.getInventory().selected = 1;
        helper.assertTrue(player.isUsingItem(), "This test must bypass the normal stop-use callback");
        helper.runAfterDelay(2, () -> helper.assertTrue(
                spawns.stream().allMatch(spawn -> spawn.bolt.isRemoved()),
                "Real server ticks must reclaim orbiters whose charging stack no longer matches"));
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(spawns.size() == 4, "An invalidated charge must never produce follow-up shots");
            cleanup(player, spawns);
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 80)
    public static void fullChargeLaunchesFourAndTenFollowups(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(2.5, 2, 2.5));
        player.setXRot(-90); // Fire upward so terrain cannot remove projectiles before assertions.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.KERLLOS_BLADE.get()));
        final List<Spawn> spawns = record(player);
        TheKerllos.KERLLOS_BLADE.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(spawns.size() == 4, "Charge must start with four orbiters");
        final List<IceBolt> originals = spawns.stream().map(spawn -> spawn.bolt).toList();
        // FakePlayer.tick is a no-op and it has no socket. Drive the real vanilla Player tick
        // through doTick once per server tick; production ability events are NOT called by tests.
        helper.onEachTick(player::doTick);
        helper.runAfterDelay(20, () -> {
            helper.assertFalse(player.isUsingItem(), "A completed charge must stop item use");
            helper.assertTrue(originals.stream().allMatch(bolt -> !bolt.isOrbiting() && !bolt.isRemoved()),
                    "Successful completion must launch, not cancel, the original four bolts");
            // Switching after launch is explicitly allowed to continue the original caster's volley.
            switchHotbar(player, 1);
            helper.assertTrue(player.getInventory().selected == 1, "The actual hotbar slot must change");
        });
        helper.runAfterDelay(42, () -> {
            helper.assertTrue(spawns.size() == 14, "One completed charge must produce four plus ten bolts");
            for (int i = 5; i < spawns.size(); i++) {
                helper.assertTrue(spawns.get(i).tick - spawns.get(i - 1).tick == 2,
                        "Follow-up shots must be two server ticks apart");
            }
            helper.assertTrue(spawns.stream().allMatch(spawn -> spawn.bolt.getOwner() == player),
                    "Every shot must retain the original caster");
            cleanup(player, spawns);
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 100)
    public static void iceBoltFreezeHolds140ForSixtyTicksThenThaws(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(1.5, 2, 2.5));
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 2.5));
        pig.setNoGravity(true);
        final IceBolt bolt = new IceBolt(helper.getLevel(), player);
        bolt.setPos(player.getX(), player.getY() + 0.4, player.getZ());
        bolt.setNoGravity(true);
        bolt.launch(new Vec3(1, 0, 0));
        final FreezeProbe probe = new FreezeProbe(pig, bolt);
        FREEZE_PROBES.add(probe);
        helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "Ice bolt must spawn");
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(probe.startedAt >= 0, "A real projectile impact must start the freeze observation");
            helper.assertTrue(probe.failure == null, "Freeze hold failed: " + probe.failure);
            helper.assertTrue(probe.samples >= 59, "Must observe the full sixty-tick hold, not only one frame");
            helper.assertTrue(pig.getTicksFrozen() < 140, "Vanilla thaw must resume after the sixty-tick hold");
            FREEZE_PROBES.remove(probe);
            pig.discard();
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void heartMaturesCropsAndAppliesOnlyIntendedEffects(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(24.5, 2, 24.5));
        final BlockPos cropPos = new BlockPos(26, 2, 24);
        final BlockPos outsideCircle = new BlockPos(43, 2, 43);
        helper.setBlock(cropPos.below(), Blocks.FARMLAND.defaultBlockState());
        helper.setBlock(cropPos, Blocks.WHEAT.defaultBlockState());
        helper.setBlock(outsideCircle.below(), Blocks.FARMLAND.defaultBlockState());
        helper.setBlock(outsideCircle, Blocks.WHEAT.defaultBlockState());
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(22.5, 2, 24.5));
        final Creeper enemy = helper.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(28.5, 2, 24.5));
        final Pig outside = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(43.5, 2, 43.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()));
        TheKerllos.HEART_OF_ANCIENT_PLANTS.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        // Each pulse lasts three seconds. Check immediately, before vanilla decrements durations.
        helper.assertTrue(((CropBlock) Blocks.WHEAT).isMaxAge(helper.getBlockState(cropPos)),
                "A new wheat crop inside the domain must become fully mature in one use");
        helper.assertTrue(((CropBlock) Blocks.WHEAT).getAge(helper.getBlockState(outsideCircle)) == 0,
                "A crop in the AABB corner outside the circle must remain unchanged");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.DomainExpansionManager.EXPAND_TICKS == 27,
                "Domain expansion ticks must be 27 (1.5x faster than original 40 ticks)");
        assertEffect(helper, player, MobEffects.REGENERATION, 4, 60);
        helper.assertFalse(player.hasEffect(MobEffects.GLOWING), "Caster must not receive Glowing");
        helper.assertFalse(player.hasEffect(MobEffects.POISON), "Caster must not receive Poison");
        helper.assertFalse(player.hasEffect(MobEffects.WITHER), "Caster must not receive Wither");

        // All living entities other than the caster inside the domain are treated as hostile with Glowing + debuffs.
        helper.assertFalse(pig.hasEffect(MobEffects.REGENERATION),
                "Non-caster passive creatures inside the domain must not receive Regeneration");
        assertEffect(helper, pig, MobEffects.GLOWING, 0, 60);
        assertEffect(helper, pig, MobEffects.POISON, 1, 60);
        assertEffect(helper, pig, MobEffects.WITHER, 1, 60);

        assertEffect(helper, enemy, MobEffects.GLOWING, 0, 60);
        assertEffect(helper, enemy, MobEffects.POISON, 1, 60);
        assertEffect(helper, enemy, MobEffects.WITHER, 1, 60);

        helper.assertFalse(outside.hasEffect(MobEffects.REGENERATION), "Circle-exterior creatures must not be healed");
        helper.assertFalse(outside.hasEffect(MobEffects.GLOWING), "Circle-exterior creatures must not receive Glowing");
        helper.assertFalse(outside.hasEffect(MobEffects.POISON), "Circle-exterior creatures must not receive Poison");
        helper.assertFalse(outside.hasEffect(MobEffects.WITHER), "Circle-exterior creatures must not receive Wither");
        helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()),
                "Use must apply the item cooldown");
        // After 25 ticks the domain must have pulsed again: an unrefreshed three-second effect
        // would be down to ~35 ticks, a refreshed one is back near 60.
        helper.runAfterDelay(25, () -> {
            final MobEffectInstance refreshedWither = pig.getEffect(MobEffects.WITHER);
            final MobEffectInstance refreshedGlow = pig.getEffect(MobEffects.GLOWING);
            helper.assertTrue(refreshedWither != null && refreshedGlow != null,
                    "The domain must re-apply debuffs and Glowing to non-caster entities while it persists");
            helper.assertTrue(refreshedWither.getDuration() > 45 && refreshedGlow.getDuration() > 45,
                    "Debuff and Glowing effects must be refreshed by later pulses, not left to run down");
            helper.assertFalse(pig.hasEffect(MobEffects.REGENERATION),
                    "Later pulses must continue treating non-caster entities as hostile");
            pig.discard();
            enemy.discard();
            outside.discard();
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void heartWitherDamagesPoisonImmuneZombifiedPiglin(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(24.5, 2, 24.5));
        final ZombifiedPiglin target = helper.spawnWithNoFreeWill(
                EntityType.ZOMBIFIED_PIGLIN, new Vec3(27.5, 2, 24.5));
        final ZombifiedPiglin control = helper.spawnWithNoFreeWill(
                EntityType.ZOMBIFIED_PIGLIN, new Vec3(44.5, 2, 44.5));
        target.setNoGravity(true);
        control.setNoGravity(true);
        // Identical shaded, stationary environments exclude daylight/fall/contact damage.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(27 + dx, 5, 24 + dz, Blocks.STONE);
                helper.setBlock(44 + dx, 5, 44 + dz, Blocks.STONE);
            }
        }
        final float targetHealth = target.getHealth();
        final float controlHealth = control.getHealth();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()));
        TheKerllos.HEART_OF_ANCIENT_PLANTS.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(target.hasEffect(MobEffects.POISON), "Vanilla undead poison immunity must remain intact");
        assertEffect(helper, target, MobEffects.GLOWING, 0, 60);
        assertEffect(helper, target, MobEffects.WITHER, 1, 60);
        helper.assertFalse(control.hasEffect(MobEffects.GLOWING), "Circle-exterior control must receive no Glowing");
        helper.assertFalse(control.hasEffect(MobEffects.WITHER), "Circle-exterior control must receive no Wither");
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(target.isAlive(), "The target must survive long enough to measure damage");
            helper.assertTrue(target.getHealth() < targetHealth, "Wither must actually damage the poison-immune target");
            helper.assertTrue(control.getHealth() == controlHealth, "Environmental damage must not explain the result");
            helper.assertFalse(target.isOnFire(), "Daylight or fire must not explain the target's damage");
            helper.assertFalse(target.hasEffect(MobEffects.POISON), "The target must remain immune to Poison");
            helper.assertTrue(target.hasEffect(MobEffects.WITHER), "Wither must remain active after 45 ticks");
            target.discard();
            control.discard();
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 40)
    public static void abilityAndDropsCompactSyncSuite(final GameTestHelper helper) {
        checkHeartDomainPulseExemptsOnlyCasterUuidFromHostileDebuffsAndGlowing(helper);
        checkBlueIceYieldsIceShard(helper); helper.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
        checkMysticLeafDropsFromShearedLeaves(helper); helper.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
        checkGravityStaffCraftAndSourceCharge(helper);
        checkGravityStaffRequiresContinuousTankTarget(helper); helper.setBlock(new BlockPos(2, 3, 4), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 40)
    public static void recipesAttributesAndDropsTinySuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkMysticLeafFortuneMatchesVanillaOreBounds(helper);
        checkVoidReactionCoreRecipeIsRegistered(helper);
        checkVoidSacrificeAltarRecipeIsRegistered(helper);
        checkVoidManaTankRecipeIsRegistered(helper);
        checkRedglowAndBuildingCrafting(helper);
        checkSourceMasonryTagsLootAndPlacement(helper); helper.setBlock(rel, Blocks.AIR);
        checkCreativeGravityStaffFillsTankOnlyInCreative(helper); helper.setBlock(rel, Blocks.AIR);
        checkVoidBladeUsesStandardSwordAttributes(helper);
        checkSourceManaLensRecipe(helper);
        checkVoidRitualPedestalRecipeIsRegistered(helper);
        checkSourceEnrichmentBasinRecipeIsRegistered(helper);
        helper.succeed();
    }

    private static void checkHeartDomainPulseExemptsOnlyCasterUuidFromHostileDebuffsAndGlowing(final GameTestHelper helper) {
        final Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
        final Pig casterProxy = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2, 2.5));
        final Pig bystander = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 2.5));
        io.github.andrewnovkerllos.thekerllos.item.HeartOfAncientPlantsItem.applyDomainPulse(
                helper.getLevel(), center, casterProxy.getUUID(), null);
        assertEffect(helper, casterProxy, MobEffects.REGENERATION, 4, 60);
        helper.assertFalse(casterProxy.hasEffect(MobEffects.GLOWING), "Entity matching caster UUID must not glow");
        helper.assertFalse(casterProxy.hasEffect(MobEffects.POISON), "Entity matching caster UUID must not be poisoned");
        helper.assertFalse(casterProxy.hasEffect(MobEffects.WITHER), "Entity matching caster UUID must not be withered");

        helper.assertFalse(bystander.hasEffect(MobEffects.REGENERATION),
                "Other entity inside domain must not receive Regeneration");
        assertEffect(helper, bystander, MobEffects.GLOWING, 0, 60);
        assertEffect(helper, bystander, MobEffects.POISON, 1, 60);
        assertEffect(helper, bystander, MobEffects.WITHER, 1, 60);
        casterProxy.discard();
        bystander.discard();
    }

    private static void checkBlueIceYieldsIceShard(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(1.5, 2, 2.5));
        // Survival player: the drop hook intentionally skips creative instabuild.
        player.getAbilities().instabuild = false;
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.BLUE_ICE);
        // 120 independent 15% rolls: the chance of zero drops is 0.85^120, far below test flakiness.
        for (int i = 0; i < 120; i++) {
            MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(helper.getLevel(), pos,
                    Blocks.BLUE_ICE.defaultBlockState(), player));
        }
        final List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(8.0d),
                item -> item.getItem().is(TheKerllos.ICE_SHARD.get()));
        helper.assertTrue(!drops.isEmpty(), "Breaking blue ice must sometimes drop an ice shard");
        for (final ItemEntity drop : drops) {
            drop.discard();
        }
        player.discard();
    }

    private static void checkMysticLeafDropsFromShearedLeaves(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(1.5, 2, 2.5));
        player.getAbilities().instabuild = false;
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.SPRUCE_LEAVES);
        final net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(pos).inflate(8.0d);

        // Bare hand must never produce a leaf.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int i = 0; i < 60; i++) {
            MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(helper.getLevel(), pos,
                    Blocks.SPRUCE_LEAVES.defaultBlockState(), player));
        }
        helper.assertFalse(!helper.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                        item -> item.getItem().is(TheKerllos.MYSTIC_LEAF.get())).isEmpty(),
                "Breaking leaves without shears must not drop a mystic leaf");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.SHEARS));

        // Common leaves (birch here) at 5%: 300 rolls make a zero-drop outcome essentially impossible.
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.BIRCH_LEAVES);
        for (int i = 0; i < 300; i++) {
            MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(helper.getLevel(), pos,
                    Blocks.BIRCH_LEAVES.defaultBlockState(), player));
        }
        final List<ItemEntity> common = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                item -> item.getItem().is(TheKerllos.MYSTIC_LEAF.get()));
        helper.assertTrue(!common.isEmpty(), "Shearing birch leaves must sometimes drop a mystic leaf");
        for (final ItemEntity drop : common) {
            drop.discard();
        }

        // Spruce at 15%: 120 rolls is already decisive.
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.SPRUCE_LEAVES);
        for (int i = 0; i < 120; i++) {
            MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(helper.getLevel(), pos,
                    Blocks.SPRUCE_LEAVES.defaultBlockState(), player));
        }
        final List<ItemEntity> spruce = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                item -> item.getItem().is(TheKerllos.MYSTIC_LEAF.get()));
        helper.assertTrue(!spruce.isEmpty(), "Shearing spruce leaves must sometimes drop a mystic leaf");
        for (final ItemEntity drop : spruce) {
            drop.discard();
        }
        player.discard();
    }

    private static void checkMysticLeafFortuneMatchesVanillaOreBounds(final GameTestHelper helper) {
        final net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(20261108L);
        int max = 0;
        for (int i = 0; i < 2000; i++) {
            final int rolled = MysticLeafDrops.applyFortune(random, 1, 3);
            helper.assertTrue(rolled >= 1, "Fortune must never reduce a drop below one");
            helper.assertTrue(rolled <= 4, "Fortune III must cap at the vanilla ore-drop x4 multiplier");
            max = Math.max(max, rolled);
        }
        helper.assertTrue(max == 4, "Fortune III must be able to reach x4 like vanilla ores");
        helper.assertTrue(MysticLeafDrops.applyFortune(random, 1, 0) == 1,
                "Without Fortune the drop count must stay at one");
    }

    private static void checkVoidReactionCoreRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_reaction_core"));
        helper.assertTrue(recipe.isPresent(), "The void reaction core recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_REACTION_CORE.get()),
                "The recipe must output a void reaction core");
        helper.assertTrue(result.getCount() == 1, "The recipe must output exactly one core");
    }

    private static void checkVoidSacrificeAltarRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_sacrifice_altar"));
        helper.assertTrue(recipe.isPresent(), "The void sacrifice altar recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get()),
                "The recipe must output a void sacrifice altar");
    }

    private static void checkVoidManaTankRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_mana_tank"));
        helper.assertTrue(recipe.isPresent(), "The void mana tank recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_MANA_TANK_ITEM.get()),
                "The recipe must output a void mana tank");
    }

    private static net.minecraft.world.inventory.TransientCraftingContainer craftingGrid() {
        final var dummyMenu = new net.minecraft.world.inventory.AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(final net.minecraft.world.entity.player.Player player, final int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final net.minecraft.world.entity.player.Player player) {
                return false;
            }
        };
        return new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
    }

    private static void checkRedglowAndBuildingCrafting(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var grid = craftingGrid();
        for (int i = 0; i < 9; i++) {
            grid.setItem(i, new ItemStack(i == 4 ? Items.GLOWSTONE_DUST : Items.REDSTONE));
        }
        final var type = net.minecraft.world.item.crafting.RecipeType.CRAFTING;
        final var powder = level.getRecipeManager().getRecipeFor(type, grid, level).orElseThrow();
        final var result = powder.assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(TheKerllos.REDGLOW_MIXED_DUST.get()) && result.getCount() == 1,
                "八红石围一萤石应产出一份萤红混合粉");
        grid.setItem(0, ItemStack.EMPTY);
        helper.assertFalse(powder.matches(grid, level), "缺少红石不能合成混合粉");
        grid.setItem(0, new ItemStack(Items.GLOWSTONE_DUST));
        grid.setItem(4, new ItemStack(Items.REDSTONE));
        helper.assertFalse(powder.matches(grid, level), "萤石粉错位不能合成混合粉");

        final var bricks = TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get();
        final var outputs = List.of(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get(),
                TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get(), TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM.get());
        final int[][] layouts = {{0, 3, 4, 6, 7, 8}, {0, 1, 2}, {0, 1, 2, 3, 4, 5}};
        for (int i = 0; i < layouts.length; i++) {
            grid.clearContent();
            for (final int slot : layouts[i]) {
                grid.setItem(slot, new ItemStack(bricks));
            }
            final var recipe = level.getRecipeManager().getRecipeFor(type, grid, level).orElseThrow();
            final var output = recipe.assemble(grid, level.registryAccess());
            helper.assertTrue(output.is(outputs.get(i)) && output.getCount() == (i == 0 ? 4 : 6),
                    "镶晶石砖衍生配方产物或数量有误 " + output);
        }
    }

    private static void checkSourceMasonryTagsLootAndPlacement(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        final var level = helper.getLevel();
        final var stairs = TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS.get();
        final var slab = TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB.get();
        final var wall = TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL.get();
        final var pillar = TheKerllos.SOURCE_QUARTZ_PILLAR.get();
        helper.assertTrue(stairs.defaultBlockState().is(net.minecraft.tags.BlockTags.STAIRS)
                        && slab.defaultBlockState().is(net.minecraft.tags.BlockTags.SLABS)
                        && wall.defaultBlockState().is(net.minecraft.tags.BlockTags.WALLS)
                        && new ItemStack(stairs).is(net.minecraft.tags.ItemTags.STAIRS)
                        && new ItemStack(slab).is(net.minecraft.tags.ItemTags.SLABS)
                        && new ItemStack(wall).is(net.minecraft.tags.ItemTags.WALLS),
                "楼梯、台阶和墙的方块与物品标签应齐全");
        final var pick = new ItemStack(Items.IRON_PICKAXE);
        for (final var block : List.of(stairs, slab, wall, pillar, TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS.get(),
                TheKerllos.SOURCE_CHISELED_STONE_BRICKS.get())) {
            final var state = block.defaultBlockState();
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)
                    && pick.isCorrectToolForDrops(state), block + " 应可用铁镐开采");
            final var drops = net.minecraft.world.level.block.Block.getDrops(state, level, pos, null, null, pick);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1,
                    block + " 应掉落自身一件");
        }
        final var doubled = slab.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
        final var drops = net.minecraft.world.level.block.Block.getDrops(doubled, level, pos, null, null, pick);
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(slab.asItem()) && drops.get(0).getCount() == 2,
                "双台阶必须掉落两个台阶");
        final FakePlayer player = player(helper, new Vec3(0.5, 1, 0.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(pillar));
        for (final var face : net.minecraft.core.Direction.values()) {
            final var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
            final var placed = pillar.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(
                    player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit));
            helper.assertTrue(placed != null && placed.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)
                    == face.getAxis(), "石英柱轴向应与点击面一致 " + face);
        }
    }

    private static void checkCreativeGravityStaffFillsTankOnlyInCreative(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(0, 1, 0);
        helper.setBlock(relative, TheKerllos.VOID_MANA_TANK.get());
        final BlockPos pos = helper.absolutePos(relative);
        final var level = helper.getLevel();
        final var tank = (VoidManaTankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(tank != null, "虚无储罐应有方块实体");
        final FakePlayer player = player(helper, new Vec3(0.5, 2, 0.5));
        final var staff = new ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        helper.assertTrue(staff.hasFoil() && !staff.isEnchanted() && staff.getRarity() == Rarity.EPIC,
                "创造引力法杖须恒显光效并使用紫色稀有度");
        helper.assertFalse(ForgeRegistries.ITEMS.containsKey(
                new ResourceLocation(TheKerllos.MODID, "multiblock_debug_tool")), "旧多方块调试工具须注销");

        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        helper.assertTrue(player.gameMode.useItemOn(player, level, staff, InteractionHand.MAIN_HAND, hit)
                == net.minecraft.world.InteractionResult.FAIL && tank.getFluid().isEmpty(), "生存模式禁止灌魔");

        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        helper.assertTrue(player.gameMode.useItemOn(player, level, staff, InteractionHand.MAIN_HAND, hit)
                .consumesAction() && tank.fillRatio() == 1.0F, "创造模式右键应灌满空罐");
        tank.drain(VoidManaTankBlockEntity.CAPACITY, IFluidHandler.FluidAction.EXECUTE);
        final var tagged = new FluidStack(ManaFluids.VOID.source.get(), 375);
        tagged.getOrCreateTag().putBoolean("test_marker", true);
        tank.fill(tagged, IFluidHandler.FluidAction.EXECUTE);
        player.gameMode.useItemOn(player, level, staff, InteractionHand.MAIN_HAND, hit);
        player.gameMode.useItemOn(player, level, staff, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(tank.getFluid().getAmount() == 1000 && tank.getFluid().getTag().getBoolean("test_marker"),
                "补满半罐时须保留流体标签，重复操作不得超容量");
        helper.assertTrue(staff.getCount() == 1 && !staff.hasTag(), "灌罐不得消耗或充能法杖");
        player.discard();
    }

    private static void checkGravityStaffCraftAndSourceCharge(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var grid = craftingGrid();
        grid.setItem(6, new ItemStack(Items.STICK));
        grid.setItem(4, new ItemStack(Items.STICK));
        grid.setItem(2, new ItemStack(Items.GLASS_BOTTLE));
        final var recipe = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level).orElseThrow();
        final ItemStack staff = recipe.assemble(grid, level.registryAccess());
        helper.assertTrue(staff.is(TheKerllos.GRAVITY_STAFF.get()) && GravityStaffItem.modelForm(staff) == 0,
                "两根木棍与右上玻璃瓶应合成空法杖");
        final FakePlayer player = player(helper, new Vec3(2.5, 2, 2.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2));
        staff.use(level, player, InteractionHand.MAIN_HAND);
        player.doTick();
        player.releaseUsingItem();
        helper.assertTrue(player.getOffhandItem().getCount() == 2 && GravityStaffItem.modelForm(staff) == 0,
                "提前松手应保留结晶");
        staff.use(level, player, InteractionHand.MAIN_HAND);
        for (int tick = 0; tick < GravityStaffItem.CHARGE_TICKS; tick++) {
            player.doTick();
        }
        helper.assertTrue(player.getOffhandItem().getCount() == 1 && GravityStaffItem.modelForm(staff.copy()) == 0.5F,
                "蓄满应消耗一颗结晶并保存本源形态");
        staff.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertFalse(player.isUsingItem(), "同形态重复使用不能再次扣费");
        var partial = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        ManaStorage.set(ManaStorage.itemTag(partial), ManaAttribute.MANA1, 9);
        var emptyStaff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, emptyStaff);
        player.setItemInHand(InteractionHand.OFF_HAND, partial);
        emptyStaff.use(level, player, InteractionHand.MAIN_HAND);
        for (int tick = 0; tick < GravityStaffItem.CHARGE_TICKS; tick++) player.doTick();
        helper.assertTrue(player.getOffhandItem().isEmpty()
                && ManaStorage.get(ManaStorage.peekItemTag(emptyStaff), ManaAttribute.MANA1) == 9,
                "仪式余晶只能按实际余额充能");
    }

    private static void checkGravityStaffRequiresContinuousTankTarget(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos relative = new BlockPos(2, 3, 4);
        helper.setBlock(relative, TheKerllos.VOID_MANA_TANK.get());
        final var tank = (VoidManaTankBlockEntity) level.getBlockEntity(helper.absolutePos(relative));
        final FakePlayer player = player(helper, new Vec3(2.5, 2, 2.5));
        final ItemStack staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        player.setYHeadRot(0);
        final var hit = (BlockHitResult) player.pick(player.getBlockReach(), 1.0F, false);
        final var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 24), IFluidHandler.FluidAction.EXECUTE);
        staff.useOn(context);
        helper.assertFalse(player.isUsingItem(), "不足 25 mB 时不能开始充能");
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 10), IFluidHandler.FluidAction.EXECUTE);
        staff.useOn(context);
        helper.assertTrue(player.isUsingItem(), "瞄准储罐应开始充能");
        player.setYHeadRot(180);
        player.doTick();
        helper.assertTrue(!player.isUsingItem() && tank.getFluid().getAmount() == 34, "移开视线应无损中断");
        player.setYHeadRot(0);
        staff.useOn(context);
        for (int tick = 0; tick < GravityStaffItem.CHARGE_TICKS; tick++) {
            player.doTick();
        }
        helper.assertTrue(tank.getFluid().getAmount() == 9 && GravityStaffItem.modelForm(staff.copy()) == 1.0F
                && player.getOffhandItem().getCount() == 1, "虚无形态只应扣取目标储罐的 25 mB");
    }

    private static void checkVoidBladeUsesStandardSwordAttributes(final GameTestHelper helper) {
        final ItemStack blade = new ItemStack(TheKerllos.VOID_BLADE.get());
        final FakePlayer player = player(helper, new Vec3(0.5, 1, 0.5));
        final var modifiers = blade.getAttributeModifiers(EquipmentSlot.MAINHAND);
        final double damage = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)
                + modifiers.get(Attributes.ATTACK_DAMAGE).stream().mapToDouble(AttributeModifier::getAmount).sum();
        final double speed = player.getAttributeBaseValue(Attributes.ATTACK_SPEED)
                + modifiers.get(Attributes.ATTACK_SPEED).stream().mapToDouble(AttributeModifier::getAmount).sum();
        helper.assertTrue(damage == 11.0D, "虚无之刃主手伤害应为 11");
        helper.assertTrue(Math.abs(speed - 1.6D) < 0.0001D, "虚无之刃主手攻速应为 1.6");
        helper.assertTrue(blade.getMaxDamage() == Items.DIAMOND_SWORD.getMaxDamage(), "耐久应与钻石剑一致");
        helper.assertTrue(blade.is(ItemTags.SWORDS), "虚无之刃应归入原版剑标签");
    }

    private static void checkSourceManaLensRecipe(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var grid = craftingGrid();
        for (final int slot : new int[]{1, 3, 5, 7}) {
            grid.setItem(slot, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        }
        grid.setItem(4, new ItemStack(net.minecraft.world.item.Items.GLASS_PANE));
        final var recipe = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level).orElseThrow();
        final var result = recipe.assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(TheKerllos.SOURCE_MANA_LENS.get()) && result.getCount() == 1,
                "四颗本源结晶围绕玻璃板应合成一个本源魔力透镜");
        grid.setItem(0, grid.removeItemNoUpdate(1));
        helper.assertTrue(!recipe.matches(grid, level), "结晶移到角落后不应匹配");
    }

    private static void checkVoidRitualPedestalRecipeIsRegistered(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var grid = craftingGrid();
        grid.setItem(0, new ItemStack(net.minecraft.world.item.Items.POLISHED_ANDESITE_SLAB));
        grid.setItem(1, new ItemStack(net.minecraft.world.item.Items.POLISHED_ANDESITE_SLAB));
        grid.setItem(2, new ItemStack(net.minecraft.world.item.Items.POLISHED_ANDESITE_SLAB));
        grid.setItem(4, new ItemStack(net.minecraft.world.item.Items.ANDESITE_WALL));
        grid.setItem(6, new ItemStack(TheKerllos.VOID_OBSIDIAN_SLAB_ITEM.get()));
        grid.setItem(7, new ItemStack(TheKerllos.VOID_OBSIDIAN_SLAB_ITEM.get()));
        grid.setItem(8, new ItemStack(TheKerllos.VOID_OBSIDIAN_SLAB_ITEM.get()));

        final var found = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level);
        helper.assertTrue(found.isPresent(), "Void ritual pedestal crafting recipe must match");
        final ItemStack result = found.get().assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get()) && result.getCount() == 1,
                "Void ritual pedestal recipe must output 1 void_ritual_pedestal");
    }

    private static void checkSourceEnrichmentBasinRecipeIsRegistered(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var grid = craftingGrid();
        for (final int slot : new int[]{3, 5, 6, 7, 8}) {
            grid.setItem(slot, new ItemStack(Items.POLISHED_DIORITE));
        }
        grid.setItem(0, new ItemStack(Items.GOLD_NUGGET));
        grid.setItem(2, new ItemStack(Items.GOLD_NUGGET));
        grid.setItem(4, new ItemStack(Items.EMERALD));
        final var recipe = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level).orElseThrow();
        final var result = recipe.assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()) && result.getCount() == 1,
                "五块磨制闪长岩、两粒金粒和一颗绿宝石应合成一座本源富集池");
        grid.setItem(1, grid.removeItemNoUpdate(4));
        helper.assertTrue(!recipe.matches(grid, level), "绿宝石必须位于中央");
    }

    @GameTest(template = COMPACT_ARENA, timeoutTicks = 60)
    public static void isomericHoneycombDropsGuaranteeFirstNaturalNestAndResistExploits(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos floorRel = new BlockPos(2, 1, 2);
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        final BlockPos floorPos = helper.absolutePos(floorRel);
        final net.minecraft.world.phys.AABB dropBox = new net.minecraft.world.phys.AABB(pos).inflate(2.5d);
        helper.setBlock(floorRel, Blocks.STONE);
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox)
                .forEach(net.minecraft.world.entity.Entity::discard);

        final net.minecraft.server.level.ServerPlayer player = createRealSurvivalPlayer(level, "isomeric-real-player");
        player.setPos(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d);

        try {
            // 1. 人造蜂箱（BEEHIVE）走真实 destroyBlock 链路：不掉落且不消耗首次保底。
            helper.setBlock(rel, Blocks.BEEHIVE);
            helper.assertTrue(player.gameMode.destroyBlock(pos), "Survival destroyBlock on beehive must succeed");
            helper.assertTrue(collectHoneycombs(level, dropBox).isEmpty()
                            && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                    "Crafted beehive must not drop isomeric_honeycomb or consume first-break guarantee");

            // 2. 真实 BlockItem.place（ForgeHooks.onPlaceItemIntoWorld）放置蜂巢后破坏：不掉落且不消耗首次保底。
            helper.setBlock(rel, Blocks.AIR);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.BEE_NEST));
            final var placeHit = new net.minecraft.world.phys.BlockHitResult(
                    Vec3.atCenterOf(floorPos).add(0.0d, 0.5d, 0.0d), net.minecraft.core.Direction.UP, floorPos, false);
            final var placeResult = net.minecraftforge.common.ForgeHooks.onPlaceItemIntoWorld(
                    new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, placeHit));
            helper.assertTrue(placeResult.consumesAction()
                            && level.getBlockState(pos).is(Blocks.BEE_NEST)
                            && IsomericHoneycombDrops.isPlayerPlaced(level, pos),
                    "Real BlockItem placement of BEE_NEST must fire EntityPlaceEvent and mark player_placed");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertTrue(player.gameMode.destroyBlock(pos), "Destroying player-placed bee nest must succeed");
            helper.assertTrue(collectHoneycombs(level, dropBox).isEmpty()
                            && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                    "Player-placed bee nest must not drop isomeric_honeycomb or consume first-break guarantee");
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox)
                    .forEach(net.minecraft.world.entity.Entity::discard);

            // 3. 自然蜂巢 + 精准采集走真实 destroyBlock：不掉落且不消耗首次保底。
            helper.setBlock(rel, Blocks.BEE_NEST);
            final ItemStack silkAxe = new ItemStack(net.minecraft.world.item.Items.IRON_AXE);
            silkAxe.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, silkAxe);
            helper.assertTrue(player.gameMode.destroyBlock(pos), "Silk Touch destroyBlock on bee nest must succeed");
            helper.assertTrue(collectHoneycombs(level, dropBox).isEmpty()
                            && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                    "Silk Touch breaking a natural bee nest must not drop isomeric_honeycomb or consume guarantee");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox)
                    .forEach(net.minecraft.world.entity.Entity::discard);

            // 4. 关闭 doTileDrops 时破坏自然蜂巢：不掉落且不得消耗首次保底（Codex P2-02 / AGY P2-2）。
            final var tileDropsRule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
            final boolean oldDoTileDrops = tileDropsRule.get();
            try {
                tileDropsRule.set(false, level.getServer());
                helper.setBlock(rel, Blocks.BEE_NEST);
                helper.assertTrue(player.gameMode.destroyBlock(pos), "destroyBlock with doTileDrops=false must remove block");
                helper.assertTrue(collectHoneycombs(level, dropBox).isEmpty()
                                && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                        "Breaking a natural bee nest with doTileDrops=false must neither drop nor consume first guarantee");
            } finally {
                tileDropsRule.set(oldDoTileDrops, level.getServer());
            }

            // 5. BreakEvent 被其他监听器取消时：蜂巢保留、零掉落、不得消耗首次保底。
            helper.setBlock(rel, Blocks.BEE_NEST);
            final java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> canceler = e -> {
                if (e.getLevel() == level && e.getPos().equals(pos)) {
                    e.setCanceled(true);
                }
            };
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    EventPriority.LOWEST, false, net.minecraftforge.event.level.BlockEvent.BreakEvent.class, canceler);
            try {
                helper.assertFalse(player.gameMode.destroyBlock(pos),
                        "Canceled BreakEvent must abort destroyBlock");
                helper.assertTrue(level.getBlockState(pos).is(Blocks.BEE_NEST)
                                && collectHoneycombs(level, dropBox).isEmpty()
                                && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                        "Canceled BreakEvent must keep bee nest intact, drop nothing, and preserve first guarantee");
            } finally {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(canceler);
            }

            // 6. 工具 onBlockStartBreak 返回 true 拦截破坏（Codex P1-01）：蜂巢保留、零掉落、不得消耗首次保底。
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GameTestToolItems.BREAK_BLOCKER));
            helper.assertFalse(player.gameMode.destroyBlock(pos),
                    "Tool returning true from onBlockStartBreak must abort destroyBlock");
            helper.assertTrue(level.getBlockState(pos).is(Blocks.BEE_NEST)
                            && collectHoneycombs(level, dropBox).isEmpty()
                            && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                    "Intercepted onBlockStartBreak must keep bee nest intact, drop nothing, and preserve first guarantee");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            // /loot mine 使用相同的方块掉落求值入口，无论是否提供方块实体都不能提前领走保底。
            for (final boolean withEntity : new boolean[]{true, false}) {
                final var preview = net.minecraft.world.level.block.Block.getDrops(level.getBlockState(pos), level,
                        pos, withEntity ? level.getBlockEntity(pos) : null, player, new ItemStack(Items.IRON_AXE));
                helper.assertTrue(preview.stream().noneMatch(s -> s.is(TheKerllos.ISOMERIC_HONEYCOMB.get()))
                                && level.getBlockState(pos).is(Blocks.BEE_NEST)
                                && !IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                        "只查询掉落不能发蜜脾或消耗首保");
            }

            // 7. 真实玩家首次正常生存破坏自然蜂巢：移除方块、必掉 1 个异构蜜脾并持久化保底标记。
            helper.assertTrue(player.gameMode.destroyBlock(pos), "First normal natural bee nest break must succeed");
            final var firstDrops = collectHoneycombs(level, dropBox);
            helper.assertTrue(level.getBlockState(pos).isAir()
                            && firstDrops.size() == 1 && firstDrops.get(0).getItem().getCount() == 1,
                    "First natural bee nest break must remove nest and deterministically drop 1 isomeric_honeycomb");
            helper.assertTrue(IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                    "First natural bee nest break must persist the claimed flag on the player");
            firstDrops.forEach(net.minecraft.world.entity.Entity::discard);

            // 8. 死亡/重生克隆保留已领取标记，防止借死亡重置保底。
            final net.minecraft.server.level.ServerPlayer cloned =
                    createRealSurvivalPlayer(level, "isomeric-real-cloned");
            cloned.setPos(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d);
            try {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                        new net.minecraftforge.event.entity.player.PlayerEvent.Clone(cloned, player, true));
                helper.assertTrue(IsomericHoneycombDrops.hasClaimedFirstDrop(cloned),
                        "PlayerEvent.Clone must copy the first-break claimed flag across death/respawn");

                // 9. 领取保底后继续真实破坏自然蜂巢按 25% 概率掉落。
                helper.assertTrue(IsomericHoneycombDrops.winsNaturalRoll(Math.nextDown(0.25f))
                                && !IsomericHoneycombDrops.winsNaturalRoll(0.25f)
                                && !IsomericHoneycombDrops.winsNaturalRoll(Math.nextUp(0.25f)),
                        "后续掉落只接受严格小于 0.25 的随机数");
                helper.setBlock(rel, Blocks.BEE_NEST);
                helper.assertTrue(cloned.gameMode.destroyBlock(pos), "克隆玩家应能再次破坏蜂巢");
                final var rolled = collectHoneycombs(level, dropBox);
                helper.assertTrue(rolled.size() <= 1, "每次最多一份蜜脾");
                rolled.forEach(net.minecraft.world.entity.Entity::discard);
            } finally {
                cloned.discard();
            }

            // 10. 自动化只走概率分支，不写首次标记。
            final FakePlayer fake = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "isomeric-fake"));
            fake.setPos(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d);
            try {
                helper.setBlock(rel, Blocks.BEE_NEST);
                helper.assertTrue(fake.gameMode.destroyBlock(pos), "自动化玩家应能破坏蜂巢");
                helper.assertFalse(IsomericHoneycombDrops.hasClaimedFirstDrop(fake), "自动化不得写入保底");
                final var rolled = collectHoneycombs(level, dropBox);
                helper.assertTrue(rolled.size() <= 1, "自动化每次最多一份蜜脾");
                rolled.forEach(net.minecraft.world.entity.Entity::discard);
            } finally {
                fake.discard();
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static List<net.minecraft.world.entity.item.ItemEntity> collectHoneycombs(
            final ServerLevel level, final net.minecraft.world.phys.AABB box) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box,
                e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get()));
    }

    private static net.minecraft.server.level.ServerPlayer createRealSurvivalPlayer(
            final ServerLevel level, final String name) {
        final net.minecraft.server.level.ServerPlayer player = new net.minecraft.server.level.ServerPlayer(
                level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        player.connection = new ServerGamePacketListenerImpl(
                level.getServer(), new Connection(PacketFlow.SERVERBOUND), player) {
            @Override
            public void send(final net.minecraft.network.protocol.Packet<?> packet) {
                // 测试隔离：丢弃发往虚拟连接的同步包，避免无网络通道堆积。
            }
        };
        player.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    private static void switchHotbar(final FakePlayer player, final int slot) {
        // FakePlayerNetHandler overrides handleSetCarriedItem with an empty body.
        // Use the real vanilla handler for this one input, then restore the no-network handler.
        final ServerGamePacketListenerImpl original = player.connection;
        try {
            final ServerGamePacketListenerImpl vanilla = new ServerGamePacketListenerImpl(
                    player.serverLevel().getServer(), new Connection(PacketFlow.SERVERBOUND), player);
            vanilla.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(slot));
        } finally {
            player.connection = original;
        }
    }

    private static FakePlayer player(final GameTestHelper helper, final Vec3 relative) {
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ability-test"));
        final Vec3 pos = helper.absoluteVec(relative);
        player.setPos(pos.x, pos.y, pos.z);
        player.setNoGravity(true);
        // 能力功能测试默认预置充足本源与虚无魔力；魔力不足拦截由 EquipmentManaGameTests 专项覆盖。
        ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 1000);
        ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA2, 1000);
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 1000);
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA2, 1000);
        return player;
    }

    private static List<Spawn> record(final FakePlayer player) {
        final List<Spawn> spawns = new ArrayList<>();
        SPAWNS.put(player.getUUID(), spawns);
        return spawns;
    }

    private static void cleanup(final FakePlayer player, final List<Spawn> spawns) {
        player.stopUsingItem();
        for (final Spawn spawn : spawns) {
            spawn.bolt.discard();
        }
        SPAWNS.remove(player.getUUID());
        player.discard();
    }

    private static void assertEffect(final GameTestHelper helper, final LivingEntity entity,
                                     final net.minecraft.world.effect.MobEffect effect,
                                     final int amplifier, final int duration) {
        final MobEffectInstance instance = entity.getEffect(effect);
        helper.assertTrue(instance != null, "Expected effect " + effect.getDescriptionId());
        helper.assertTrue(instance.getAmplifier() == amplifier, "Wrong amplifier for " + effect.getDescriptionId());
        helper.assertTrue(instance.getDuration() == duration, "Wrong duration for " + effect.getDescriptionId());
    }

    private record Spawn(IceBolt bolt, long tick) {
    }

    private static final class FreezeProbe {
        final LivingEntity target;
        final IceBolt impactBolt;
        long startedAt = -1;
        int samples;
        String failure;

        FreezeProbe(final LivingEntity target, final IceBolt impactBolt) {
            this.target = target;
            this.impactBolt = impactBolt;
        }
    }

    /** Observes production events without invoking handlers or reproducing their state machine. */
    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class Observers {
        private Observers() {
        }

        @SubscribeEvent
        public static void onEntityJoin(final EntityJoinLevelEvent event) {
            if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof IceBolt bolt
                    && bolt.getOwner() != null) {
                final List<Spawn> list = SPAWNS.get(bolt.getOwner().getUUID());
                if (list != null) {
                    list.add(new Spawn(bolt, level.getGameTime()));
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onServerTick(final TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            final Iterator<FreezeProbe> iterator = FREEZE_PROBES.iterator();
            while (iterator.hasNext()) {
                final FreezeProbe probe = iterator.next();
                if (probe.startedAt < 0) {
                    if (!probe.impactBolt.isRemoved()) {
                        continue;
                    }
                    probe.startedAt = probe.target.level().getGameTime();
                }
                final long age = probe.target.level().getGameTime() - probe.startedAt;
                if (probe.target.isRemoved() || age >= 60) {
                    iterator.remove();
                } else {
                    probe.samples++;
                    if (probe.target.getTicksFrozen() != 140 && probe.failure == null) {
                        probe.failure = "age=" + age + ", frozen=" + probe.target.getTicksFrozen();
                    }
                }
            }
        }

        @SubscribeEvent
        public static void onServerStopped(final ServerStoppedEvent event) {
            SPAWNS.clear();
            FREEZE_PROBES.clear();
        }
    }
}
