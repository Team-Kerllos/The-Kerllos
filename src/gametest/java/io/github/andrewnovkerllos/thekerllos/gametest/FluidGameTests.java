// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The fluids, their anchors and the crystal cauldron are wired up correctly. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class FluidGameTests {
    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void fluidAndCauldronCoreSuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkCrystallizationBudgetsAreLocal(helper);
        checkFourManaFluidsAreRegistered(helper);
        checkManaFluidBlockCanBePlaced(helper); helper.setBlock(rel, Blocks.AIR);
        checkRedglowSuspensionIsRegistered(helper); helper.setBlock(rel, Blocks.AIR);
        checkRedglowSuspensionBucketIsRegistered(helper);
        checkRedglowCrystalUsesAmethystMiningAndDropsDust(helper);
        checkCrystalCauldronAcceptsAnyFluid(helper); helper.setBlock(rel, Blocks.AIR);
        checkCrystalCauldronCollisionMatchesVanilla(helper); helper.setBlock(rel, Blocks.AIR);
        checkCreativeScoopReplacesTheHeldBucket(helper); helper.setBlock(rel, Blocks.AIR);
        helper.succeed();
    }

    private static void checkCrystallizationBudgetsAreLocal(final GameTestHelper helper) {
        final var budget = new io.github.andrewnovkerllos.thekerllos.block.RedglowSuspensionBlock.EffectBudget();
        for (int order = 0; order < 2; order++) {
            final BlockPos near = new BlockPos(-80, 60, 0);
            final BlockPos far = new BlockPos(80, 60, 0);
            for (int i = 0; i < 30; i++) {
                helper.assertTrue(budget.next(order, (order == 0 ? near : far).above(i)) == i,
                        "同一区域的大池应共享节流计数，新刻重置");
            }
            helper.assertTrue(budget.next(order, order == 0 ? far : near) == 0, "远处连锁不能耗尽本地特效");
        }
    }

    private FluidGameTests() {
    }

    private static void checkFourManaFluidsAreRegistered(final GameTestHelper helper) {
        final List<ManaFluids.ManaFluidSet> sets = List.of(
                ManaFluids.SOURCE, ManaFluids.VOID, ManaFluids.CONSTRUCT, ManaFluids.FOURTH);
        for (final ManaFluids.ManaFluidSet set : sets) {
            helper.assertTrue(set.type.get() != null, set.id + " must have a fluid type");
            helper.assertTrue(set.source.get().isSource(set.source.get().defaultFluidState()),
                    set.id + " is registered as a source fluid");
            helper.assertTrue(!set.flowing.get().isSource(set.flowing.get().defaultFluidState()),
                    "flowing_" + set.id + " must not be a source fluid");
            helper.assertTrue(set.block.get().getFluidState(set.block.get().defaultBlockState()).isSource(),
                    set.id + " block must hold a source fluid");
        }
    }

    private static void checkManaFluidBlockCanBePlaced(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, ManaFluids.SOURCE.block.get());
        helper.assertTrue(helper.getBlockState(pos).is(ManaFluids.SOURCE.block.get()),
                "The source mana fluid block must be placeable");
    }

    private static void checkRedglowSuspensionIsRegistered(final GameTestHelper helper) {
        final ManaFluids.ManaFluidSet set = ManaFluids.REDGLOW_SUSPENSION;
        helper.assertTrue(set.type.get() != null, "redglow_suspension must have a fluid type");
        helper.assertTrue(set.source.get().isSource(set.source.get().defaultFluidState()),
                "redglow_suspension is registered as a source fluid");
        helper.assertTrue(!set.flowing.get().isSource(set.flowing.get().defaultFluidState()),
                "flowing_redglow_suspension must not be a source fluid");
        helper.assertTrue(set.block.get().getFluidState(set.block.get().defaultBlockState()).isSource(),
                "redglow_suspension block must hold a source fluid");

        final BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, set.block.get());
        helper.assertTrue(helper.getBlockState(pos).is(set.block.get()),
                "The redglow suspension block must be placeable");
    }

    private static void checkRedglowSuspensionBucketIsRegistered(final GameTestHelper helper) {
        helper.assertTrue(TheKerllos.REDGLOW_SUSPENSION_BUCKET.get()
                        instanceof net.minecraft.world.item.BucketItem,
                "redglow_suspension_bucket must be a vanilla bucket item");
    }

    @GameTest(template = "medium_arena", timeoutTicks = 20)
    public static void redglowCrystallizesOnContactWithAllFourTriggers(final GameTestHelper helper) {
        final Block suspension = ManaFluids.REDGLOW_SUSPENSION.block.get();
        final List<Block> triggers = List.of(Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.MAGMA_BLOCK);
        final BlockPos first = new BlockPos(1, 3, 4);
        for (int i = 0; i < triggers.size(); i++) {
            final BlockPos pos = first.offset(i * 2, 0, 0);
            // 同时覆盖向触发方块旁倒液体，以及后来把触发方块放到已有源头边上。
            if (i % 2 == 0) {
                helper.setBlock(pos.below(), triggers.get(i));
                helper.setBlock(pos, suspension);
            } else {
                helper.setBlock(pos, suspension);
                helper.setBlock(pos.below(), triggers.get(i));
            }
        }
        helper.runAfterDelay(3, () -> {
            for (int i = 0; i < triggers.size(); i++) {
                final BlockPos pos = first.offset(i * 2, 0, 0);
                helper.assertBlockPresent(TheKerllos.REDGLOW_CRYSTAL_BLOCK.get(), pos);
                helper.assertBlockPresent(triggers.get(i), pos.below());
            }
            helper.succeed();
        });
    }

    private static void checkRedglowCrystalUsesAmethystMiningAndDropsDust(final GameTestHelper helper) {
        final Block crystal = TheKerllos.REDGLOW_CRYSTAL_BLOCK.get();
        final BlockState state = crystal.defaultBlockState();
        final BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        final var level = helper.getLevel();
        final ItemStack pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
        final ItemStack silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(Enchantments.SILK_TOUCH, 1);
        final ItemStack fortune = new ItemStack(Items.IRON_PICKAXE);
        fortune.enchant(Enchantments.BLOCK_FORTUNE, 3);
        final BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        helper.assertTrue(state.getLightEmission(level, pos) == 0,
                "荧红结晶块世界光照应保持为 0（仅靠模型金砂做视觉自发光）");
        helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                        && state.requiresCorrectToolForDrops()
                        && state.getDestroySpeed(level, pos) == amethyst.getDestroySpeed(level, pos)
                        && pickaxe.getDestroySpeed(state) == pickaxe.getDestroySpeed(amethyst)
                        && pickaxe.isCorrectToolForDrops(state),
                "荧红结晶块应与紫水晶块一样可用木镐开采，且挖掘速度一致");
        final var harvester = new net.minecraftforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "crystal-harvester"));
        try {
            harvester.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pickaxe);
            helper.assertTrue(state.canHarvestBlock(level, pos, harvester),
                    "木镐应可通过方块采集门禁");
            for (final ItemStack wrongTool : List.of(ItemStack.EMPTY, new ItemStack(Items.IRON_SHOVEL))) {
                harvester.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, wrongTool);
                helper.assertFalse(wrongTool.isCorrectToolForDrops(state) || state.canHarvestBlock(level, pos, harvester),
                        "空手或非镐工具不得通过方块采集门禁");
            }
            // 未打 #minecraft:pickaxes 标签、但声明可采掘 mineable/pickaxe 的第三方模组工具也应正常产出粉末。
            final ItemStack drillStack = new ItemStack(GameTestToolItems.MODDED_DRILL);
            harvester.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, drillStack);
            helper.assertTrue(state.canHarvestBlock(level, pos, harvester),
                    "第三方可镐挖工具应通过方块采集门禁");
            final var table = level.getServer().getLootData().getLootTable(crystal.getLootTable());
            final List<ItemStack> drillDrops = table.getRandomItems(crystalLootParams(helper, pos, state, drillStack), 1L);
            helper.assertTrue(drillDrops.size() == 1 && drillDrops.get(0).is(TheKerllos.REDGLOW_MIXED_DUST.get())
                            && drillDrops.get(0).getCount() >= 2 && drillDrops.get(0).getCount() <= 3,
                    "战利品表不得因硬编码 #minecraft:pickaxes 导致第三方镐类工具零掉落");

            final LootParams normalLoot = crystalLootParams(helper, pos, state, pickaxe);
            final LootParams fortuneLoot = crystalLootParams(helper, pos, state, fortune);
            final List<ItemStack> silkDrops = table.getRandomItems(crystalLootParams(helper, pos, state, silk), 1L);
            helper.assertTrue(silkDrops.size() == 1 && silkDrops.get(0).is(crystal.asItem())
                            && silkDrops.get(0).getCount() == 1, "精准采集应只掉落一块结晶块");
            boolean fortuneIncreasedDrop = false;
            for (long seed = 1; seed <= 32; seed++) {
                final List<ItemStack> plain = table.getRandomItems(normalLoot, seed);
                final List<ItemStack> bonus = table.getRandomItems(fortuneLoot, seed);
                helper.assertTrue(plain.size() == 1 && plain.get(0).is(TheKerllos.REDGLOW_MIXED_DUST.get())
                                && plain.get(0).getCount() >= 2 && plain.get(0).getCount() <= 3,
                        "普通镐应掉落 2 到 3 个萤红混合粉");
                helper.assertTrue(bonus.size() == 1 && bonus.get(0).is(TheKerllos.REDGLOW_MIXED_DUST.get())
                                && bonus.get(0).getCount() >= plain.get(0).getCount() && bonus.get(0).getCount() <= 12,
                        "时运 III 应保持基础掉落量，最高 12 个");
                fortuneIncreasedDrop |= bonus.get(0).getCount() > 3;
            }
            helper.assertTrue(fortuneIncreasedDrop, "时运 III 应有机会使掉落量超过 3 个");
        } finally {
            harvester.discard();
        }
    }

    private static LootParams crystalLootParams(final GameTestHelper helper, final BlockPos pos,
                                                final BlockState state, final ItemStack tool) {
        return new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.BLOCK_STATE, state)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, tool)
                .create(LootContextParamSets.BLOCK);
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void redglowCrystallizationChainsOnlyThroughFaceConnectedSources(final GameTestHelper helper) {
        final Block suspension = ManaFluids.REDGLOW_SUSPENSION.block.get();
        final Block crystal = TheKerllos.REDGLOW_CRYSTAL_BLOCK.get();
        final BlockState flowing = suspension.defaultBlockState().setValue(LiquidBlock.LEVEL, 1);
        final BlockPos root = new BlockPos(2, 3, 4);
        final BlockPos side = root.east();
        final BlockPos upper = side.above();
        final BlockPos corner = upper.south();
        final BlockPos flowGap = side.east();
        final BlockPos isolated = flowGap.east();
        final BlockPos diagonal = root.above().north();
        for (final BlockPos pos : List.of(root, side, upper, corner, isolated, diagonal)) {
            helper.setBlock(pos, suspension);
        }
        helper.setBlock(flowGap, flowing);
        helper.setBlock(flowGap.below(), Blocks.ICE);
        helper.setBlock(isolated.east(), crystal);
        helper.setBlock(root.west(), Blocks.BLUE_ICE);
        helper.runAfterDelay(3, () -> {
            helper.assertBlockPresent(crystal, root);
            helper.assertBlockPresent(suspension, side);
        });
        helper.runAfterDelay(11, () -> {
            helper.assertBlockPresent(crystal, side);
            helper.assertBlockPresent(suspension, upper);
        });
        helper.runAfterDelay(19, () -> {
            helper.assertBlockPresent(crystal, upper);
            helper.assertBlockPresent(suspension, corner);
        });
        helper.runAfterDelay(27, () -> {
            for (final BlockPos pos : List.of(root, side, upper, corner)) {
                helper.assertBlockPresent(crystal, pos);
            }
            helper.assertBlockNotPresent(crystal, flowGap);
            for (final BlockPos pos : List.of(isolated, diagonal)) {
                helper.assertBlockPresent(suspension, pos);
                helper.assertTrue(helper.getBlockState(pos).getFluidState().isSource(), "隔开的源头应保持原状");
            }
            helper.succeed();
        });
    }

    private static void checkCrystalCauldronAcceptsAnyFluid(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final SourceCrystalCauldronBlockEntity cauldron =
                (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(cauldron != null, "the crystal cauldron must have a block entity");

        // Water, then a mana fluid: any fluid must be accepted.
        helper.assertTrue(cauldron.fill(new FluidStack(Fluids.WATER, 500),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 500,
                "the crystal cauldron must accept water");
        cauldron.setFluid(FluidStack.EMPTY);
        helper.assertTrue(cauldron.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 1000),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1000,
                "the crystal cauldron must accept source mana");
        helper.assertTrue(cauldron.fill(new FluidStack(Fluids.WATER, 1),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0,
                "a full cauldron must reject more fluid");
    }

    private static void checkCrystalCauldronCollisionMatchesVanilla(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final net.minecraft.world.phys.shapes.VoxelShape shape = helper.getLevel()
                .getBlockState(pos)
                .getShape(helper.getLevel(), pos, net.minecraft.world.phys.shapes.CollisionContext.empty());
        helper.assertTrue(shape.toAabbs().size() > 1,
                "the cauldron collision must carve out the inner cavity and feet gaps");
        final net.minecraft.world.phys.AABB bounds = shape.bounds();
        helper.assertTrue(Math.abs(bounds.maxY - 1.0d) < 1.0E-4d,
                "the cauldron must stay a full-height block");
        helper.assertTrue(bounds.minX == 0.0d && bounds.maxX == 1.0d
                        && bounds.minZ == 0.0d && bounds.maxZ == 1.0d,
                "the horizontal footprint must stay full-size");
    }

    private static void checkCreativeScoopReplacesTheHeldBucket(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(0, 1, 0);
        final BlockPos pos = helper.absolutePos(relative);
        final var block = TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get();
        helper.setBlock(relative, block);
        final var cauldron = (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(pos);
        cauldron.setFluid(new FluidStack(ManaFluids.REDGLOW_SUSPENSION.source.get(), 1000));
        final var player = new net.minecraftforge.common.util.FakePlayer(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "cauldron-test"));
        player.getAbilities().instabuild = true;
        final var hand = net.minecraft.world.InteractionHand.OFF_HAND;
        player.setItemInHand(hand, new ItemStack(Items.BUCKET, 2));
        block.use(helper.getLevel().getBlockState(pos), helper.getLevel(), pos, player, hand,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                        net.minecraft.core.Direction.UP, pos, false));
        helper.assertTrue(player.getItemInHand(hand).is(TheKerllos.REDGLOW_SUSPENSION_BUCKET.get())
                        && player.getInventory().countItem(Items.BUCKET) == 1 && cauldron.getFluid().isEmpty(),
                "Creative scoop must replace one empty bucket and keep the other");
    }

    @GameTest(template = "compact_arena", timeoutTicks = 35)
    public static void cauldronReactionRequiresItemsInside(final GameTestHelper helper) {
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final SourceCrystalCauldronBlockEntity cauldron =
                (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(cauldronPos);
        cauldron.setFluid(new FluidStack(Fluids.WATER, 1000));

        // Both valid reagents are inside the broad query box, but the dust is outside the rim.
        final ItemEntity slime = spawnReagent(helper, cauldronPos, 0.5d, new ItemStack(Items.SLIME_BALL));
        final ItemEntity dust = spawnReagent(helper, cauldronPos, 1.20d,
                SourceEnrichmentBasinBlockEntity.createChargedDust());

        helper.runAfterDelay(12, () -> {
            helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER)
                            && slime.isAlive() && dust.isAlive(),
                    "A valid reagent outside the mouth must remain unconsumed");
            dust.setPos(cauldronPos.getX() + 0.55d, cauldronPos.getY() + 0.6d, cauldronPos.getZ() + 0.5d);
            helper.runAfterDelay(12, () -> {
                helper.assertTrue(cauldron.getFluid().getFluid().isSame(ManaFluids.REDGLOW_SUSPENSION.source.get())
                                && slime.isRemoved() && dust.isRemoved(),
                        "Moving the same dust inside the mouth must start the reaction");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "compact_arena", timeoutTicks = 30)
    public static void crystalCauldronConvertsWaterWithSlimeBallAndPoweredDust(
            final GameTestHelper helper) {
        // 本测试运行在独立 compact_arena 内，避免与并行测试的坐标重叠。
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final SourceCrystalCauldronBlockEntity cauldron =
                (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(cauldronPos);
        cauldron.setFluid(new FluidStack(Fluids.WATER, 1000));

        // Reagents placed directly inside the cauldron mouth with no gravity and no velocity:
        // a free-falling item can bounce off the thin inner floor and slide out (and batch-parallel
        // tests share the world), which used to make this test flaky.
        final ItemEntity slime = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 0.5d, cauldronPos.getY() + 0.6d, cauldronPos.getZ() + 0.5d,
                new ItemStack(Items.SLIME_BALL));
        slime.setNoGravity(true);
        slime.setDeltaMovement(0.0d, 0.0d, 0.0d);
        slime.setPickUpDelay(32767);
        final ItemStack poweredDustStack = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
        io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.set(
                io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.itemTag(poweredDustStack),
                io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute.MANA1,
                io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity.CHARGED_DUST_MANA);
        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 0.55d, cauldronPos.getY() + 0.6d, cauldronPos.getZ() + 0.55d,
                poweredDustStack);
        dust.setNoGravity(true);
        dust.setDeltaMovement(0.0d, 0.0d, 0.0d);
        dust.setPickUpDelay(32767);
        helper.getLevel().addFreshEntity(slime);
        helper.getLevel().addFreshEntity(dust);

        helper.runAfterDelay(15, () -> {
            final FluidStack contents = cauldron.getFluid();
            helper.assertTrue(!contents.isEmpty()
                            && contents.getFluid().isSame(ManaFluids.REDGLOW_SUSPENSION.source.get()),
                    "Water inside the crystal cauldron must become redglow suspension");
            helper.assertTrue(contents.getAmount() == 1000,
                    "The conversion must keep the original fill amount");
            helper.assertTrue(slime.isRemoved() && dust.isRemoved(),
                    "Both reagents must be consumed by the conversion");
            helper.succeed();
        });
    }

    @GameTest(template = "compact_arena", timeoutTicks = 35)
    public static void crystalCauldronRejectsUnderchargedDustAndReregistersOnLoad(
            final GameTestHelper helper) {
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final SourceCrystalCauldronBlockEntity cauldron =
                (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(cauldronPos);
        cauldron.setFluid(new FluidStack(Fluids.WATER, 1000));
        // Simulate chunk reload: unregister then call onLoad() to verify re-registration.
        io.github.andrewnovkerllos.thekerllos.RedglowSuspensionConverter
                .unregisterWaterCauldron(helper.getLevel(), cauldronPos);
        cauldron.onLoad();

        final ItemEntity slime = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 0.5d, cauldronPos.getY() + 0.6d, cauldronPos.getZ() + 0.5d,
                new ItemStack(Items.SLIME_BALL));
        slime.setNoGravity(true);
        slime.setDeltaMovement(0.0d, 0.0d, 0.0d);
        slime.setPickUpDelay(32767);
        final ItemStack undercharged = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
        io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.set(
                io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.itemTag(undercharged),
                io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute.MANA1, 1);
        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 0.55d, cauldronPos.getY() + 0.6d, cauldronPos.getZ() + 0.55d,
                undercharged);
        dust.setNoGravity(true);
        dust.setDeltaMovement(0.0d, 0.0d, 0.0d);
        dust.setPickUpDelay(32767);
        helper.getLevel().addFreshEntity(slime);
        helper.getLevel().addFreshEntity(dust);

        helper.runAfterDelay(12, () -> {
            helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER),
                    "Undercharged dust (1 mana) must not convert cauldron water");
            helper.assertTrue(!slime.isRemoved() && !dust.isRemoved(),
                    "Reagents must not be consumed when dust lacks full mana");
            dust.discard();
            final ItemEntity charged = spawnReagent(helper, cauldronPos, 0.55d,
                    SourceEnrichmentBasinBlockEntity.createChargedDust());
            helper.runAfterDelay(12, () -> {
                helper.assertTrue(cauldron.getFluid().getFluid().isSame(ManaFluids.REDGLOW_SUSPENSION.source.get())
                                && cauldron.getFluid().getAmount() == 1000 && slime.isRemoved() && charged.isRemoved(),
                        "A reloaded cauldron must convert water and consume the charged reagents");
                helper.succeed();
            });
        });
    }

    private static ItemEntity spawnReagent(final GameTestHelper helper, final BlockPos pos,
                                          final double xOffset, final ItemStack stack) {
        final ItemEntity item = new ItemEntity(helper.getLevel(),
                pos.getX() + xOffset, pos.getY() + 0.6d, pos.getZ() + 0.5d, stack);
        item.setNoGravity(true);
        item.setDeltaMovement(0.0d, 0.0d, 0.0d);
        item.setPickUpDelay(32767);
        helper.getLevel().addFreshEntity(item);
        return item;
    }
}
