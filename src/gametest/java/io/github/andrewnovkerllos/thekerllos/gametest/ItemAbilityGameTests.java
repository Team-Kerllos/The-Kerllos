// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.MysticLeafDrops;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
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
    private static final String SMALL_ARENA = "small_arena";
    private static final String TINY = "tiny";
    private static final Map<UUID, List<Spawn>> SPAWNS = new HashMap<>();
    private static final List<FreezeProbe> FREEZE_PROBES = new ArrayList<>();

    private ItemAbilityGameTests() {
    }

    @GameTest(template = SMALL_ARENA, timeoutTicks = 30)
    public static void iceBoltDisappearsOnBlockImpact(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 3, 8.5));
        helper.setBlock(10, 3, 8, Blocks.STONE);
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 30)
    public static void iceBoltDisappearsOnEntityImpact(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 2, 8.5));
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 8.5));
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 30)
    public static void switchingHotbarCancelsAllOrbiters(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 2, 8.5));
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 40)
    public static void changingSelectedStackIsCaughtByServerTick(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 2, 8.5));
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 80)
    public static void fullChargeLaunchesFourAndTenFollowups(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 2, 8.5));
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 100)
    public static void iceBoltFreezeHolds140ForSixtyTicksThenThaws(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 2, 8.5));
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 8.5));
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
        assertEffect(helper, player, MobEffects.REGENERATION, 4, 60);
        assertEffect(helper, pig, MobEffects.REGENERATION, 4, 60);
        assertEffect(helper, enemy, MobEffects.POISON, 1, 60);
        assertEffect(helper, enemy, MobEffects.WITHER, 1, 60);
        helper.assertFalse(outside.hasEffect(MobEffects.REGENERATION), "Circle-exterior creatures must not be healed");
        helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()),
                "Use must apply the item cooldown");
        // After 25 ticks the domain must have pulsed again: an unrefreshed three-second effect
        // would be down to ~35 ticks, a refreshed one is back near 60.
        helper.runAfterDelay(25, () -> {
            final MobEffectInstance refreshed = pig.getEffect(MobEffects.REGENERATION);
            helper.assertTrue(refreshed != null, "The domain must re-apply effects while it persists");
            helper.assertTrue(refreshed.getDuration() > 45,
                    "The effect must have been refreshed by a later pulse, not left to run down");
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
        assertEffect(helper, target, MobEffects.WITHER, 1, 60);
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

    @GameTest(template = SMALL_ARENA, timeoutTicks = 40)
    public static void blueIceYieldsIceShard(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 3, 8.5));
        // Survival player: the drop hook intentionally skips creative instabuild.
        player.getAbilities().instabuild = false;
        final BlockPos pos = helper.absolutePos(new BlockPos(10, 3, 8));
        helper.setBlock(new BlockPos(10, 3, 8), Blocks.BLUE_ICE);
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
        helper.succeed();
    }

    @GameTest(template = SMALL_ARENA, timeoutTicks = 40)
    public static void mysticLeafDropsFromShearedLeaves(final GameTestHelper helper) {
        final FakePlayer player = player(helper, new Vec3(8.5, 3, 8.5));
        player.getAbilities().instabuild = false;
        final BlockPos pos = helper.absolutePos(new BlockPos(10, 3, 8));
        helper.setBlock(new BlockPos(10, 3, 8), Blocks.SPRUCE_LEAVES);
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
        helper.setBlock(new BlockPos(10, 3, 8), Blocks.BIRCH_LEAVES);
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
        helper.setBlock(new BlockPos(10, 3, 8), Blocks.SPRUCE_LEAVES);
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
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void mysticLeafFortuneMatchesVanillaOreBounds(final GameTestHelper helper) {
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
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void voidReactionCoreRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_reaction_core"));
        helper.assertTrue(recipe.isPresent(), "The void reaction core recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_REACTION_CORE.get()),
                "The recipe must output a void reaction core");
        helper.assertTrue(result.getCount() == 1, "The recipe must output exactly one core");
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void voidSacrificeAltarRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_sacrifice_altar"));
        helper.assertTrue(recipe.isPresent(), "The void sacrifice altar recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get()),
                "The recipe must output a void sacrifice altar");
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void voidManaTankRecipeIsRegistered(final GameTestHelper helper) {
        final var recipe = helper.getLevel().getRecipeManager()
                .byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_mana_tank"));
        helper.assertTrue(recipe.isPresent(), "The void mana tank recipe must be loaded from data");
        final ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(TheKerllos.VOID_MANA_TANK_ITEM.get()),
                "The recipe must output a void mana tank");
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void voidRitualPedestalRecipeIsRegistered(final GameTestHelper helper) {
        final var level = helper.getLevel();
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
        final var grid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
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
        helper.succeed();
    }

    @GameTest(template = TINY, timeoutTicks = 20)
    public static void sourceEnrichmentBasinRecipeIsRegistered(final GameTestHelper helper) {
        final var level = helper.getLevel();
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
        final var grid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        grid.setItem(0, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE));
        grid.setItem(2, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE));
        grid.setItem(3, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE));
        grid.setItem(4, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE_SLAB));
        grid.setItem(5, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE));
        grid.setItem(7, new ItemStack(net.minecraft.world.item.Items.SMOOTH_STONE));

        final var found = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level);
        helper.assertTrue(found.isPresent(), "Source enrichment basin crafting recipe must match");
        final ItemStack result = found.get().assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()) && result.getCount() == 1,
                "Source enrichment basin recipe must output 1 smoothstone_source_enrichment_basin");
        helper.succeed();
    }

    @GameTest(template = SMALL_ARENA, timeoutTicks = 40)
    public static void isomericHoneycombDropsGuaranteeFirstNaturalNestAndResistExploits(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos rel = new BlockPos(7, 3, 7);
        final BlockPos pos = helper.absolutePos(rel);
        final net.minecraft.world.phys.AABB dropBox = new net.minecraft.world.phys.AABB(pos).inflate(2.5d);
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox)
                .forEach(net.minecraft.world.entity.Entity::discard);

        final FakePlayer player = new FakePlayer(level,
                new GameProfile(UUID.randomUUID(), "isomeric-honeycomb-test"));

        // 1. 人造蜂箱（BEEHIVE）不掉落且不消耗首次保底。
        helper.setBlock(rel, Blocks.BEEHIVE);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                        e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get())).isEmpty()
                        && !io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                "Crafted beehive must not drop isomeric_honeycomb or consume first-break guarantee");

        // 2. 玩家放置的蜂巢（EntityPlaceEvent 标记）不掉落且不消耗首次保底。
        helper.setBlock(rel, Blocks.BEE_NEST);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                        net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, pos),
                        Blocks.AIR.defaultBlockState(), player));
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.isPlayerPlaced(level, pos),
                "EntityPlaceEvent on BEE_NEST must mark the block entity as player-placed");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                        e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get())).isEmpty()
                        && !io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                "Player-placed bee nest must not drop isomeric_honeycomb or consume first-break guarantee");

        // 3. 自然蜂巢 + 精准采集：不掉落且不消耗首次保底。
        helper.setBlock(rel, Blocks.AIR);
        helper.setBlock(rel, Blocks.BEE_NEST);
        final ItemStack silkAxe = new ItemStack(net.minecraft.world.item.Items.IRON_AXE);
        silkAxe.enchant(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, silkAxe);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                        e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get())).isEmpty()
                        && !io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                "Silk Touch breaking a natural bee nest must not drop isomeric_honeycomb or consume guarantee");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // 4. 首次破坏自然生成蜂巢（生存、无精准采集）：必定掉落 1 个异构蜜脾并记录保底已领取。
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
        final var firstDrops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get()));
        helper.assertTrue(firstDrops.size() == 1 && firstDrops.get(0).getItem().getCount() == 1,
                "First natural bee nest break must deterministically drop 1 isomeric_honeycomb");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.hasClaimedFirstDrop(player),
                "First natural bee nest break must persist the claimed flag on the player");
        firstDrops.forEach(net.minecraft.world.entity.Entity::discard);

        // 5. 死亡/重生克隆必须保留已领取标记，防止借死亡重置保底。
        final FakePlayer cloned = new FakePlayer(level,
                new GameProfile(player.getUUID(), "isomeric-honeycomb-cloned"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.player.PlayerEvent.Clone(cloned, player, true));
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.IsomericHoneycombDrops.hasClaimedFirstDrop(cloned),
                "PlayerEvent.Clone must copy the first-break claimed flag across death/respawn");

        // 6. 领取保底后继续破坏自然蜂巢按 25% 概率掉落（60 次抽样应既非 0 也非 60）。
        int subsequentDrops = 0;
        for (int i = 0; i < 60; i++) {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), cloned));
            final var rolled = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                    e -> e.getItem().is(TheKerllos.ISOMERIC_HONEYCOMB.get()));
            subsequentDrops += rolled.size();
            rolled.forEach(net.minecraft.world.entity.Entity::discard);
        }
        helper.assertTrue(subsequentDrops > 0 && subsequentDrops < 60,
                "Subsequent natural bee nest breaks must roll 25% probability, got " + subsequentDrops + "/60");

        player.discard();
        cloned.discard();
        helper.succeed();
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
