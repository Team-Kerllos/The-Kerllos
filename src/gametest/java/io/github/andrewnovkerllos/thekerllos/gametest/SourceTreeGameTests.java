// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceLeavesBlock;
import io.github.andrewnovkerllos.thekerllos.block.SourceFruitBlock;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * 本源树与本源木质套件独立回归测试：覆盖原木、树叶扩展连通支撑、1×1 与 2×2 树形生成、
 * 分枝/侧根遇阻截断防穿墙悬空、斧头去皮、可燃性、堆肥、熔炉燃料、标签、战利品表与工作台配方。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class SourceTreeGameTests {
    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void sourceFruitRegrowsAndJuiceNeedsWater(GameTestHelper helper) {
        var level = helper.getLevel();
        var rng = RandomSource.create(724);
        var leaf = TheKerllos.SOURCE_LEAVES.get().defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        BlockPos center = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(center, TheKerllos.SOURCE_LOG.get().defaultBlockState());
        for (var pos : java.util.List.of(center.west(), center.east(), center.west())) {
            var below = pos.below();
            level.setBlockAndUpdate(pos, leaf);
            level.setBlockAndUpdate(below, Blocks.STONE.defaultBlockState());
            for (int i = 0; i < 512; i++) leaf.randomTick(level, pos, rng);
            helper.assertTrue(level.getBlockState(below).is(Blocks.STONE), "坐果不得覆盖现有方块");
            level.removeBlock(below, false);
            for (int i = 0; i < 1024 && level.isEmptyBlock(below); i++) leaf.randomTick(level, pos, rng);
            var state = level.getBlockState(below);
            helper.assertTrue(state.is(TheKerllos.HANGING_SOURCE_FRUIT.get())
                    && state.getValue(SourceFruitBlock.AGE) == 0, "同一树冠多个位置、采收后应能再次坐果");
            for (int age = 0; age <= 2; age++) {
                for (int i = 0; i < 256 && state.getValue(SourceFruitBlock.AGE) < age; i++) {
                    state.randomTick(level, below, rng);
                    state = level.getBlockState(below);
                }
                var drops = Block.getDrops(state, level, below, null);
                helper.assertTrue(state.getValue(SourceFruitBlock.AGE) == age && drops.size() == 1
                        && drops.get(0).is(TheKerllos.SOURCE_FRUIT.get()) && drops.get(0).getCount() == (age == 2 ? 3 : 1),
                        "源质果掉落数量应按 1、1、3");
            }
        }
        helper.assertTrue(level.getBlockState(center.east().below()).is(TheKerllos.HANGING_SOURCE_FRUIT.get()),
                "同树可挂多果");
        level.removeBlock(center.east(), false);
        helper.assertTrue(level.isEmptyBlock(center.east().below()), "树叶消失时果实不能悬空");
        helper.assertTrue(!(TheKerllos.SOURCE_FRUIT.get() instanceof net.minecraft.world.item.BlockItem)
                && !leaf.setValue(LeavesBlock.PERSISTENT, true).isRandomlyTicking(), "源质果不能种植，人工永久叶不坐果");

        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(
                new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
                    public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
                        return ItemStack.EMPTY;
                    }
                    public boolean stillValid(net.minecraft.world.entity.player.Player player) { return true; }
                }, 3, 3);
        var recipe = (net.minecraft.world.item.crafting.CraftingRecipe) level.getRecipeManager()
                .byKey(new ResourceLocation(TheKerllos.MODID, "source_fruit_juice")).orElseThrow();
        for (int slot : new int[]{0, 8}) {
            grid.setItem(slot, new ItemStack(TheKerllos.SOURCE_FRUIT.get()));
            grid.setItem(8-slot, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER));
            helper.assertTrue(recipe.matches(grid, level)
                    && recipe.assemble(grid, level.registryAccess()).is(TheKerllos.SOURCE_FRUIT_JUICE.get())
                    && recipe.getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty), "水瓶无序合成果汁不提前返瓶");
            grid.setItem(8-slot, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING));
            helper.assertFalse(recipe.matches(grid, level), "非水药水不能合成果汁");
            grid.setItem(8-slot, new ItemStack(Items.GLASS_BOTTLE));
            helper.assertFalse(recipe.matches(grid, level), "空瓶不能合成果汁");
        }
        helper.succeed();
    }

    private SourceTreeGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void sourceWoodTinySuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkSourceLogRegisteredWithPillarAxesTagsAndDrop(helper); helper.setBlock(rel, Blocks.AIR);
        checkSourceWoodKitStrippingTagsLootAndRecipesWork(helper); helper.setBlock(rel, Blocks.AIR);
        checkSourceCrystalSmeltingOutputsMatchWoodRatiosAndExcludesSlab(helper); helper.setBlock(rel, Blocks.AIR);
        helper.succeed();
    }

    private static void checkSourceLogRegisteredWithPillarAxesTagsAndDrop(final GameTestHelper helper) {
        final Block block = TheKerllos.SOURCE_LOG.get();
        helper.assertTrue(block instanceof RotatedPillarBlock,
                "source_log must be a RotatedPillarBlock");
        final BlockPos rel = new BlockPos(0, 1, 0);
        final BlockPos abs = helper.absolutePos(rel);
        for (final Direction.Axis axis : Direction.Axis.values()) {
            final BlockState state = block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
            helper.setBlock(rel, state);
            helper.assertTrue(helper.getLevel().getBlockState(abs).getValue(RotatedPillarBlock.AXIS) == axis,
                    "source_log must preserve axis=" + axis.getName());
        }
        final BlockState yState = block.defaultBlockState();
        helper.assertTrue(yState.is(BlockTags.MINEABLE_WITH_AXE),
                "source_log must be mineable with axe");
        helper.assertTrue(yState.is(BlockTags.LOGS) && yState.is(BlockTags.LOGS_THAT_BURN),
                "source_log must belong to vanilla logs and logs_that_burn block tags");
        final ItemStack item = new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get());
        // 物品标签归入 #minecraft:logs 而非 #minecraft:logs_that_burn，避免原版木炭熔炉配方抢占本源结晶烧炼。
        helper.assertTrue(item.is(ItemTags.LOGS) && !item.is(ItemTags.LOGS_THAT_BURN),
                "source_log item must belong to #minecraft:logs and stay out of #minecraft:logs_that_burn");
        helper.assertTrue(Float.compare(yState.getDestroySpeed(helper.getLevel(), abs),
                        Blocks.OAK_LOG.defaultBlockState().getDestroySpeed(helper.getLevel(), abs)) == 0,
                "source_log destroy speed must match oak log");
        final List<ItemStack> drops = Block.getDrops(
                yState, helper.getLevel(), abs, null, null, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(TheKerllos.SOURCE_LOG_ITEM.get()),
                "source_log loot table must drop itself");
    }

    @GameTest(template = "compact_arena", timeoutTicks = 20)
    public static void sourceLeavesRegisteredWithDecayTagsAndShearsDrop(final GameTestHelper helper) {
        final Block block = TheKerllos.SOURCE_LEAVES.get();
        helper.assertTrue(block instanceof LeavesBlock, "source_leaves must be a LeavesBlock");
        final BlockPos logRel = new BlockPos(1, 2, 2);
        final BlockPos leafRel = new BlockPos(2, 2, 2);
        final BlockPos leafAbs = helper.absolutePos(leafRel);
        helper.setBlock(logRel, TheKerllos.SOURCE_LOG.get());
        helper.setBlock(leafRel, block.defaultBlockState());

        final BlockState leafState = helper.getLevel().getBlockState(leafAbs);
        helper.assertTrue(leafState.is(BlockTags.LEAVES),
                "source_leaves must belong to #minecraft:leaves block tag");
        helper.assertTrue(leafState.is(BlockTags.MINEABLE_WITH_HOE),
                "source_leaves must belong to #minecraft:mineable/hoe");
        helper.assertTrue(new ItemStack(TheKerllos.SOURCE_LEAVES_ITEM.get()).is(ItemTags.LEAVES),
                "source_leaves item must belong to #minecraft:leaves item tag");
        helper.assertTrue(Float.compare(leafState.getDestroySpeed(helper.getLevel(), leafAbs),
                        Blocks.OAK_LEAVES.defaultBlockState().getDestroySpeed(helper.getLevel(), leafAbs)) == 0,
                "source_leaves destroy speed must match oak leaves");
        helper.assertTrue(leafState.getFlammability(helper.getLevel(), leafAbs, Direction.UP) == 60
                        && leafState.getFireSpreadSpeed(helper.getLevel(), leafAbs, Direction.UP) == 30,
                "source_leaves flammability and fire spread speed must match oak leaves (60, 30)");
        helper.assertTrue(Float.compare(ComposterBlock.COMPOSTABLES.getFloat(TheKerllos.SOURCE_LEAVES_ITEM.get()),
                        0.3F) == 0,
                "source_leaves must be compostable with 0.3 chance");

        // Adjacent to source_log (#minecraft:logs), LeavesBlock.tick resolves distance=1 so leaves stay supported.
        leafState.tick(helper.getLevel(), leafAbs, helper.getLevel().random);
        helper.assertTrue(helper.getLevel().getBlockState(leafAbs).getValue(LeavesBlock.DISTANCE) == 1,
                "source_leaves next to source_log must resolve distance=1");

        // Shears and Silk Touch drop the leaf block; bare hand does not.
        final List<ItemStack> shearDrops = Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, new ItemStack(Items.SHEARS));
        helper.assertTrue(shearDrops.size() == 1 && shearDrops.get(0).is(TheKerllos.SOURCE_LEAVES_ITEM.get()),
                "Shearing source_leaves must drop itself");

        final ItemStack silkHoe = new ItemStack(Items.IRON_HOE);
        silkHoe.enchant(Enchantments.SILK_TOUCH, 1);
        final List<ItemStack> silkDrops = Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, silkHoe);
        helper.assertTrue(silkDrops.size() == 1 && silkDrops.get(0).is(TheKerllos.SOURCE_LEAVES_ITEM.get()),
                "Silk Touch on source_leaves must drop itself");

        final List<ItemStack> handDrops = Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, ItemStack.EMPTY);
        helper.assertTrue(handDrops.stream().noneMatch(s -> s.is(TheKerllos.SOURCE_LEAVES_ITEM.get())),
                "Bare-hand break must not drop source_leaves block");
        helper.succeed();
    }

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void sourceSaplingGrowsSourceTreeAndLeavesDropSapling(final GameTestHelper helper) {
        final Block saplingBlock = TheKerllos.SOURCE_SAPLING.get();
        helper.assertTrue(saplingBlock instanceof SaplingBlock, "source_sapling must be a SaplingBlock");
        final BlockPos dirtRel = new BlockPos(15, 1, 15);
        final BlockPos saplingRel = new BlockPos(15, 2, 15);
        final BlockPos saplingAbs = helper.absolutePos(saplingRel);
        helper.setBlock(dirtRel, Blocks.GRASS_BLOCK);
        final BlockState readySapling = saplingBlock.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
        helper.setBlock(saplingRel, readySapling);

        helper.assertTrue(readySapling.is(BlockTags.SAPLINGS),
                "source_sapling must belong to #minecraft:saplings block tag");
        helper.assertTrue(new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get()).is(ItemTags.SAPLINGS),
                "source_sapling item must belong to #minecraft:saplings item tag");
        helper.assertTrue(Float.compare(ComposterBlock.COMPOSTABLES.getFloat(TheKerllos.SOURCE_SAPLING_ITEM.get()),
                        0.3F) == 0,
                "source_sapling must be compostable with 0.3 chance");

        final List<ItemStack> saplingDrops = Block.getDrops(
                readySapling, helper.getLevel(), saplingAbs, null, null, ItemStack.EMPTY);
        helper.assertTrue(saplingDrops.size() == 1 && saplingDrops.get(0).is(TheKerllos.SOURCE_SAPLING_ITEM.get()),
                "source_sapling must drop itself");

        // Trigger real vanilla 1x1 tree growth via SaplingBlock.advanceTree -> SourceTreeGrower -> source_tree.
        ((SaplingBlock) saplingBlock).advanceTree(
                helper.getLevel(), saplingAbs, readySapling, RandomSource.create(20261208L));

        helper.assertTrue(helper.getLevel().getBlockState(saplingAbs.below()).is(Blocks.GRASS_BLOCK),
                "Growing a 1x1 source tree must not replace the ground block underneath");

        int trunkColumn = 0;
        for (int dy = 0; dy <= 12; dy++) {
            if (helper.getLevel().getBlockState(saplingAbs.above(dy)).is(TheKerllos.SOURCE_LOG.get())) {
                trunkColumn++;
            } else {
                break;
            }
        }
        int leaves = 0;
        int unsupportedLeaves = 0;
        int straySideLogs = 0;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = 0; dy <= 18; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    final BlockPos p = saplingAbs.offset(dx, dy, dz);
                    final BlockState s = helper.getLevel().getBlockState(p);
                    if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                        leaves++;
                        if (s.getValue(LeavesBlock.PERSISTENT)
                                || !SourceLeavesBlock.isSupported(helper.getLevel(), p, s)) {
                            unsupportedLeaves++;
                        }
                    } else if (s.is(TheKerllos.SOURCE_LOG.get()) && (dx != 0 || dz != 0)) {
                        straySideLogs++;
                    }
                }
            }
        }
        helper.assertTrue(trunkColumn >= 6 && trunkColumn <= 10,
                "1x1 source tree trunk column must be 6..10 with no extra top core, got " + trunkColumn);
        helper.assertTrue(straySideLogs == 0,
                "1x1 source tree must keep a pure straight trunk with no artificial cross/X crown ribs, stray="
                        + straySideLogs);
        helper.assertTrue(leaves >= 40, "1x1 crystal cluster crown must place source_leaves, got " + leaves);
        helper.assertTrue(unsupportedLeaves == 0,
                "Every generated 1x1 source_leaves block must be non-persistent and log-supported, unsupported="
                        + unsupportedLeaves);

        // Verify source_leaves loot table drops source_sapling when mined normally (no shears / silk touch).
        final BlockState leafState = TheKerllos.SOURCE_LEAVES.get().defaultBlockState();
        boolean droppedSapling = false;
        for (int i = 0; i < 200; i++) {
            final List<ItemStack> drops = Block.getDrops(
                    leafState, helper.getLevel(), saplingAbs, null, null, ItemStack.EMPTY);
            if (drops.stream().anyMatch(stack -> stack.is(TheKerllos.SOURCE_SAPLING_ITEM.get()))) {
                droppedSapling = true;
                break;
            }
        }
        helper.assertTrue(droppedSapling, "Breaking source_leaves normally must be able to drop source_sapling");
        helper.succeed();
    }

    @GameTest(template = "tree_arena", timeoutTicks = 120)
    public static void megaSourceTreeGrows2x2WithSideRootsBranchesAndPreservesGround(final GameTestHelper helper) {
        final SaplingBlock saplingBlock = (SaplingBlock) TheKerllos.SOURCE_SAPLING.get();
        final BlockPos originRel = new BlockPos(15, 2, 15);
        final BlockPos originAbs = helper.absolutePos(originRel);
        final BlockState readySapling = saplingBlock.defaultBlockState().setValue(SaplingBlock.STAGE, 1);

        // 3 个代表性种子，全程自包含在 32×32×32 tree_arena 内（x/z ∈ [1..30], y ∈ [2..29]）。
        final long[] seeds = {20261209L, 20261210L, 20261212L};
        int treesWithBranches = 0;
        for (int si = 0; si < seeds.length; si++) {
            final long seed = seeds[si];
            if (si > 0) {
                for (int dx = -12; dx <= 13; dx++) {
                    for (int dy = 0; dy <= 27; dy++) {
                        for (int dz = -12; dz <= 13; dz++) {
                            helper.getLevel().setBlock(originAbs.offset(dx, dy, dz),
                                    Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    helper.setBlock(originRel.offset(dx, -1, dz), Blocks.GRASS_BLOCK);
                    helper.setBlock(originRel.offset(dx, 0, dz), readySapling);
                }
            }

            saplingBlock.advanceTree(helper.getLevel(), originAbs, readySapling, RandomSource.create(seed));

            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    helper.assertTrue(helper.getLevel().getBlockState(originAbs.offset(dx, -1, dz))
                                    .is(Blocks.GRASS_BLOCK),
                            "seed=" + seed + " 2x2 mega source tree must not modify ground block at (" + dx + "," + dz + ")");
                }
            }

            for (int y = 0; y < 9; y++) {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        helper.assertTrue(helper.getLevel().getBlockState(originAbs.offset(dx, y, dz))
                                        .is(TheKerllos.SOURCE_LOG.get()),
                                "seed=" + seed + " 2x2 trunk must be solid source_log at (" + dx + "," + y + "," + dz + ")");
                    }
                }
            }

            final int[][] sideOffsets = {{-1, 0}, {-1, 1}, {2, 0}, {2, 1}, {0, -1}, {1, -1}, {0, 2}, {1, 2}};
            int sideRootCount = 0;
            for (final int[] off : sideOffsets) {
                if (helper.getLevel().getBlockState(originAbs.offset(off[0], 0, off[1])).is(TheKerllos.SOURCE_LOG.get())) {
                    sideRootCount++;
                    helper.assertFalse(helper.getLevel().getBlockState(originAbs.offset(off[0], 3, off[1]))
                                    .is(TheKerllos.SOURCE_LOG.get()),
                            "seed=" + seed + " 2x2 side root must not exceed 3 blocks tall");
                }
            }
            helper.assertTrue(sideRootCount >= 2,
                    "seed=" + seed + " 2x2 mega source tree must generate side roots, got " + sideRootCount);

            int trunkHeight = 0;
            for (int y = 0; y <= 20; y++) {
                if (helper.getLevel().getBlockState(originAbs.above(y)).is(TheKerllos.SOURCE_LOG.get())) {
                    trunkHeight++;
                } else {
                    break;
                }
            }
            helper.assertTrue(trunkHeight >= 9 && trunkHeight <= 15,
                    "seed=" + seed + " 2x2 trunk height must be 9..15, got " + trunkHeight);

            int leaves = 0;
            int unsupportedLeaves = 0;
            int outerBranchLogs = 0;
            int uncappedCrownOrTipLogs = 0;
            int topCrossOrDiagRibs = 0;
            BlockPos sampleOuterLeaf = null;
            for (int dx = -12; dx <= 13; dx++) {
                for (int dy = 0; dy <= 27; dy++) {
                    for (int dz = -12; dz <= 13; dz++) {
                        final BlockPos p = originAbs.offset(dx, dy, dz);
                        final BlockState s = helper.getLevel().getBlockState(p);
                        if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                            leaves++;
                            if (sampleOuterLeaf == null && Math.abs(dx) >= 5) {
                                sampleOuterLeaf = p;
                            }
                            if (s.getValue(LeavesBlock.PERSISTENT)
                                    || !SourceLeavesBlock.isSupported(helper.getLevel(), p, s)) {
                                unsupportedLeaves++;
                            }
                        } else if (s.is(TheKerllos.SOURCE_LOG.get())) {
                            final int distFromTrunk = Math.max(
                                    dx < 0 ? -dx : Math.max(0, dx - 1),
                                    dz < 0 ? -dz : Math.max(0, dz - 1));
                            if (dy >= 4 && dy <= 16 && distFromTrunk >= 4) {
                                outerBranchLogs++;
                            }
                            if (dy >= trunkHeight - 1 && distFromTrunk >= 1 && distFromTrunk <= 2) {
                                topCrossOrDiagRibs++;
                            }
                            final BlockState above = helper.getLevel().getBlockState(p.above());
                            final boolean isInnerBranchStem = dy >= 4 && dy <= 14 && distFromTrunk >= 1 && distFromTrunk <= 2
                                    && s.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
                            if (dy >= 4 && !isInnerBranchStem
                                    && !above.is(TheKerllos.SOURCE_LOG.get())
                                    && !above.is(TheKerllos.SOURCE_LEAVES.get())) {
                                uncappedCrownOrTipLogs++;
                            }
                        }
                    }
                }
            }
            helper.assertTrue(topCrossOrDiagRibs == 0,
                    "seed=" + seed + " 2x2 trunk top must not have fixed cross/X crown ribs, found=" + topCrossOrDiagRibs);
            helper.assertTrue(leaves >= 200,
                    "seed=" + seed + " 2x2 crystal cluster crown must place dense source_leaves, got " + leaves);
            helper.assertTrue(unsupportedLeaves == 0,
                    "seed=" + seed + " every generated 2x2 source_leaves must be log-supported, unsupported="
                            + unsupportedLeaves);
            helper.assertTrue(uncappedCrownOrTipLogs == 0,
                    "seed=" + seed + " main trunk top and upturned branch tips must all be leaf-wrapped, uncapped="
                            + uncappedCrownOrTipLogs);
            if (outerBranchLogs >= 1) {
                treesWithBranches++;
            }

            if (si == seeds.length - 1 && sampleOuterLeaf != null) {
                for (int dx = -12; dx <= 13; dx++) {
                    for (int dy = 0; dy <= 27; dy++) {
                        for (int dz = -12; dz <= 13; dz++) {
                            final BlockPos p = originAbs.offset(dx, dy, dz);
                            final BlockState s = helper.getLevel().getBlockState(p);
                            if (s.is(TheKerllos.SOURCE_LOG.get())) {
                                helper.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                            } else if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                                helper.getLevel().setBlock(p, s.setValue(LeavesBlock.DISTANCE, 7), 2);
                            }
                        }
                    }
                }
                final BlockState detached = helper.getLevel().getBlockState(sampleOuterLeaf);
                helper.assertFalse(SourceLeavesBlock.isSupported(helper.getLevel(), sampleOuterLeaf, detached),
                        "Once logs are removed, outer source_leaves must no longer be supported and will decay");
            }
        }
        helper.assertTrue(treesWithBranches >= 1,
                "At least one seeded 2x2 mega source tree must exhibit upper-middle branches extending >= 4 blocks");
        helper.succeed();
    }

    @GameTest(template = "tree_arena", timeoutTicks = 60)
    public static void denseSourceLeavesKeepSeventeenBlockSupport(final GameTestHelper helper) {
        final BlockPos center = new BlockPos(8, 10, 16);
        final BlockState leaf = TheKerllos.SOURCE_LEAVES.get().defaultBlockState();
        for (int x = -7; x <= 7; x++) {
            for (int y = -7; y <= 7; y++) {
                for (int z = -7; z <= 7; z++) {
                    if (Math.abs(x) + Math.abs(y) + Math.abs(z) <= 7) {
                        helper.setBlock(center.offset(x, y, z), leaf);
                    }
                }
            }
        }
        for (int x = 8; x <= 16; x++) {
            helper.setBlock(center.east(x), leaf.setValue(LeavesBlock.DISTANCE, Math.min(7, 17 - x)));
        }
        helper.setBlock(center.east(17), TheKerllos.SOURCE_LOG.get());
        helper.assertTrue(SourceLeavesBlock.hasExtendedLogSupport(helper.getLevel(), helper.absolutePos(center)),
                "A supported leaf must survive even behind more than 512 nearer leaves");
        helper.succeed();
    }

    @GameTest(template = "tree_arena", timeoutTicks = 60)
    public static void megaSourceTreeBlockedBranchAndRootStopWithoutFloating(final GameTestHelper helper) {
        final SaplingBlock saplingBlock = (SaplingBlock) TheKerllos.SOURCE_SAPLING.get();
        final BlockPos originRel = new BlockPos(15, 2, 15);
        final BlockPos originAbs = helper.absolutePos(originRel);
        final BlockState readySapling = saplingBlock.defaultBlockState().setValue(SaplingBlock.STAGE, 1);

        // 墙与被阻挡的侧根底格均在原版净空检查之外，保留主干生长条件。
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                helper.setBlock(originRel.offset(dx, -1, dz), Blocks.GRASS_BLOCK);
                helper.setBlock(originRel.offset(dx, 0, dz), readySapling);
            }
        }
        final int[][] sideOffsets = {{2, 0}, {2, 1}, {0, 2}, {1, 2}};
        for (final int[] off : sideOffsets) {
            helper.setBlock(originRel.offset(off[0], 0, off[1]), Blocks.STONE);
        }
        // 在 x = -3 / +4、z = -3 / +4 处建墙（y=4..16），刚好位于净空 5×5 外侧、分枝延伸路径内。
        for (int y = 4; y <= 16; y++) {
            for (int d = -3; d <= 4; d++) {
                helper.setBlock(originRel.offset(-3, y, d), Blocks.STONE);
                helper.setBlock(originRel.offset(4, y, d), Blocks.STONE);
                helper.setBlock(originRel.offset(d, y, -3), Blocks.STONE);
                helper.setBlock(originRel.offset(d, y, 4), Blocks.STONE);
            }
        }

        saplingBlock.advanceTree(helper.getLevel(), originAbs, readySapling, RandomSource.create(20261209L));

        helper.assertTrue(helper.getLevel().getBlockState(originAbs.above(6)).is(TheKerllos.SOURCE_LOG.get()),
                "The fixture must grow an actual mega trunk through the clear center");
        // 被底格石块阻挡的侧根位，上方 y=1..2 不得出现浮空侧根原木。
        for (final int[] off : sideOffsets) {
            helper.assertFalse(helper.getLevel().getBlockState(originAbs.offset(off[0], 1, off[1]))
                            .is(TheKerllos.SOURCE_LOG.get()),
                    "Blocked side root must not generate floating log at y=1");
            helper.assertFalse(helper.getLevel().getBlockState(originAbs.offset(off[0], 2, off[1]))
                            .is(TheKerllos.SOURCE_LOG.get()),
                    "Blocked side root must not generate floating log at y=2");
        }

        // 2. 石墙外侧（|dist| >= 4 且在分枝高度带 y=4..16）不得出现任何穿墙悬空原木。
        int piercedLogs = 0;
        for (int dx = -12; dx <= 13; dx++) {
            for (int dy = 4; dy <= 16; dy++) {
                for (int dz = -12; dz <= 13; dz++) {
                    if (dx >= -3 && dx <= 4 && dz >= -3 && dz <= 4) {
                        continue;
                    }
                    if (helper.getLevel().getBlockState(originAbs.offset(dx, dy, dz))
                            .is(TheKerllos.SOURCE_LOG.get())) {
                        piercedLogs++;
                    }
                }
            }
        }
        helper.assertTrue(piercedLogs == 0,
                "Branches blocked by solid walls must not pierce through and spawn floating logs outside, got "
                        + piercedLogs);
        helper.succeed();
    }

    private static void checkSourceWoodKitStrippingTagsLootAndRecipesWork(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        final BlockPos abs = helper.absolutePos(rel);

        // 1. Axe stripping preserves AXIS for both source_log -> stripped_source_log and source_wood -> stripped_source_wood.
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "source-wood-strip-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        final UseOnContext stripCtx = new UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));

        final BlockState logX = TheKerllos.SOURCE_LOG.get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        final BlockState strippedLog = logX.getToolModifiedState(stripCtx, ToolActions.AXE_STRIP, true);
        helper.assertTrue(strippedLog != null
                        && strippedLog.is(TheKerllos.STRIPPED_SOURCE_LOG.get())
                        && strippedLog.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X,
                "Stripping source_log must yield stripped_source_log preserving axis=x");

        final BlockState woodZ = TheKerllos.SOURCE_WOOD.get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        final BlockState strippedWood = woodZ.getToolModifiedState(stripCtx, ToolActions.AXE_STRIP, true);
        helper.assertTrue(strippedWood != null
                        && strippedWood.is(TheKerllos.STRIPPED_SOURCE_WOOD.get())
                        && strippedWood.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Z,
                "Stripping source_wood must yield stripped_source_wood preserving axis=z");
        player.discard();

        // 2. Flammability, fire spread speed, and furnace fuel burn time match vanilla oak wood.
        final Block[] logVariants = {
                TheKerllos.SOURCE_LOG.get(), TheKerllos.SOURCE_WOOD.get(),
                TheKerllos.STRIPPED_SOURCE_LOG.get(), TheKerllos.STRIPPED_SOURCE_WOOD.get()
        };
        for (final Block b : logVariants) {
            final BlockState st = b.defaultBlockState();
            helper.assertTrue(st.getFlammability(helper.getLevel(), abs, Direction.UP) == 5
                            && st.getFireSpreadSpeed(helper.getLevel(), abs, Direction.UP) == 5,
                    b + " flammability/spread must match oak log (5, 5)");
        }
        final Block[] plankVariants = {
                TheKerllos.SOURCE_PLANKS.get(), TheKerllos.SOURCE_STAIRS.get(),
                TheKerllos.SOURCE_SLAB.get(), TheKerllos.SOURCE_FENCE.get(),
                TheKerllos.SOURCE_FENCE_GATE.get()
        };
        for (final Block b : plankVariants) {
            final BlockState st = b.defaultBlockState();
            helper.assertTrue(st.getFlammability(helper.getLevel(), abs, Direction.UP) == 20
                            && st.getFireSpreadSpeed(helper.getLevel(), abs, Direction.UP) == 5,
                    b + " flammability/spread must match oak planks (20, 5)");
        }
        helper.assertTrue(ForgeHooks.getBurnTime(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), RecipeType.SMELTING) == 300
                        && ForgeHooks.getBurnTime(new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get()), RecipeType.SMELTING) == 300
                        && ForgeHooks.getBurnTime(new ItemStack(TheKerllos.SOURCE_SLAB_ITEM.get()), RecipeType.SMELTING) == 150
                        && ForgeHooks.getBurnTime(new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get()), RecipeType.SMELTING) == 100,
                "Source wood items must work as furnace fuel via vanilla item tags");

        // 3. Vanilla block & item tags.
        helper.assertTrue(TheKerllos.SOURCE_WOOD.get().defaultBlockState().is(BlockTags.LOGS_THAT_BURN)
                        && TheKerllos.STRIPPED_SOURCE_LOG.get().defaultBlockState().is(BlockTags.LOGS)
                        && TheKerllos.STRIPPED_SOURCE_WOOD.get().defaultBlockState().is(BlockTags.LOGS),
                "All source log/wood variants must belong to vanilla log tags");
        helper.assertTrue(TheKerllos.SOURCE_PLANKS.get().defaultBlockState().is(BlockTags.PLANKS)
                        && new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get()).is(ItemTags.PLANKS),
                "source_planks must belong to #minecraft:planks");
        helper.assertTrue(TheKerllos.SOURCE_STAIRS.get().defaultBlockState().is(BlockTags.WOODEN_STAIRS)
                        && TheKerllos.SOURCE_SLAB.get().defaultBlockState().is(BlockTags.WOODEN_SLABS)
                        && TheKerllos.SOURCE_FENCE.get().defaultBlockState().is(BlockTags.WOODEN_FENCES)
                        && TheKerllos.SOURCE_FENCE_GATE.get().defaultBlockState().is(BlockTags.FENCE_GATES)
                        && TheKerllos.SOURCE_PRESSURE_PLATE.get().defaultBlockState().is(BlockTags.WOODEN_PRESSURE_PLATES)
                        && TheKerllos.SOURCE_BUTTON.get().defaultBlockState().is(BlockTags.WOODEN_BUTTONS),
                "All source wood building blocks must carry their vanilla wooden tags");
        helper.assertTrue(TheKerllos.SOURCE_PLANKS.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE)
                        && TheKerllos.SOURCE_FENCE.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE)
                        && TheKerllos.SOURCE_BUTTON.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE),
                "Source wood kit blocks must be mineable with axe");

        // 4. Loot tables: double slab drops 2.
        final BlockState doubleSlab = TheKerllos.SOURCE_SLAB.get().defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        helper.setBlock(rel, doubleSlab);
        final List<ItemStack> doubleDrops = Block.getDrops(
                doubleSlab, helper.getLevel(), abs, null, null, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(doubleDrops.size() == 1
                        && doubleDrops.get(0).is(TheKerllos.SOURCE_SLAB_ITEM.get())
                        && doubleDrops.get(0).getCount() == 2,
                "Double source_slab must drop 2 slabs");

        // 5. All 9 wood crafting recipes are registered with vanilla output counts.
        final var recipes = helper.getLevel().getRecipeManager();
        final var regAccess = helper.getLevel().registryAccess();
        final String[] recipeIds = {
                "source_planks", "source_wood", "stripped_source_wood",
                "source_stairs", "source_slab", "source_fence",
                "source_fence_gate", "source_pressure_plate", "source_button"
        };
        final int[] expectedCounts = {4, 3, 3, 4, 6, 3, 1, 1, 1};
        for (int i = 0; i < recipeIds.length; i++) {
            final var r = recipes.byKey(new ResourceLocation(TheKerllos.MODID, recipeIds[i]));
            helper.assertTrue(r.isPresent(), "Missing crafting recipe thekerllos:" + recipeIds[i]);
            helper.assertTrue(r.get().getResultItem(regAccess).getCount() == expectedCounts[i],
                    "Recipe " + recipeIds[i] + " must output count " + expectedCounts[i]);
        }
    }

    private static void checkSourceCrystalSmeltingOutputsMatchWoodRatiosAndExcludesSlab(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipes = level.getRecipeManager();
        final var regAccess = level.registryAccess();

        // 1. 4x 本源结晶：4 种原木/本源木（均锁定为 4，且不被原版木炭配方抢占，同时保留 300 刻燃料时长）。
        final net.minecraft.world.item.Item[] fourYield = {
                TheKerllos.SOURCE_LOG_ITEM.get(),
                TheKerllos.STRIPPED_SOURCE_LOG_ITEM.get(),
                TheKerllos.SOURCE_WOOD_ITEM.get(),
                TheKerllos.STRIPPED_SOURCE_WOOD_ITEM.get()
        };
        for (final net.minecraft.world.item.Item item : fourYield) {
            final var input = new net.minecraft.world.SimpleContainer(new ItemStack(item));
            final var allMatches = recipes.getRecipesFor(RecipeType.SMELTING, input, level);
            helper.assertTrue(allMatches.size() == 1,
                    item + " must match exactly 1 smelting recipe (no vanilla charcoal conflict), got " + allMatches.size());
            final ItemStack out = allMatches.get(0).assemble(input, regAccess);
            helper.assertTrue(out.is(TheKerllos.SOURCE_CRYSTAL.get()) && out.getCount() == 4,
                    item + " must smelt into 4 source_crystal, got " + out);
            helper.assertTrue(ForgeHooks.getBurnTime(new ItemStack(item), RecipeType.SMELTING) == 300,
                    item + " must still work as 300-tick furnace fuel");
        }

        // 2. 2x 本源结晶：本源木压力板、本源木栅栏门。
        final net.minecraft.world.item.Item[] twoYield = {
                TheKerllos.SOURCE_PRESSURE_PLATE_ITEM.get(),
                TheKerllos.SOURCE_FENCE_GATE_ITEM.get()
        };
        for (final net.minecraft.world.item.Item item : twoYield) {
            final var input = new net.minecraft.world.SimpleContainer(new ItemStack(item));
            final var found = recipes.getRecipeFor(RecipeType.SMELTING, input, level);
            helper.assertTrue(found.isPresent(), item + " must have a smelting recipe");
            final ItemStack out = found.get().assemble(input, regAccess);
            helper.assertTrue(out.is(TheKerllos.SOURCE_CRYSTAL.get()) && out.getCount() == 2,
                    item + " must smelt into 2 source_crystal, got " + out);
        }

        // 3. 1x 本源结晶：本源木板、按钮、楼梯（向下取整）、栅栏（向下取整）。
        final net.minecraft.world.item.Item[] oneYield = {
                TheKerllos.SOURCE_PLANKS_ITEM.get(),
                TheKerllos.SOURCE_BUTTON_ITEM.get(),
                TheKerllos.SOURCE_STAIRS_ITEM.get(),
                TheKerllos.SOURCE_FENCE_ITEM.get()
        };
        for (final net.minecraft.world.item.Item item : oneYield) {
            final var input = new net.minecraft.world.SimpleContainer(new ItemStack(item));
            final var found = recipes.getRecipeFor(RecipeType.SMELTING, input, level);
            helper.assertTrue(found.isPresent(), item + " must have a smelting recipe");
            final ItemStack out = found.get().assemble(input, regAccess);
            helper.assertTrue(out.is(TheKerllos.SOURCE_CRYSTAL.get()) && out.getCount() == 1,
                    item + " must smelt into 1 source_crystal, got " + out);
        }

        // 4. 本源木台阶不参与烧炼。
        final var slabInput = new net.minecraft.world.SimpleContainer(new ItemStack(TheKerllos.SOURCE_SLAB_ITEM.get()));
        helper.assertTrue(recipes.getRecipeFor(RecipeType.SMELTING, slabInput, level).isEmpty(),
                "source_slab must NOT have a smelting recipe");

        // 5. 真实原版熔炉烧炼端到端验证：烧 1 块本源原木，输出槽实际产出 4 个本源结晶。
        final BlockPos furnaceRel = new BlockPos(0, 1, 0);
        final BlockPos furnacePos = helper.absolutePos(furnaceRel);
        helper.setBlock(furnaceRel, Blocks.FURNACE);
        final var furnace = (net.minecraft.world.level.block.entity.FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(furnace != null, "Furnace block entity must exist");
        furnace.setItem(0, new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get(), 1));
        furnace.setItem(1, new ItemStack(Items.COAL, 1));
        final BlockState furnaceState = level.getBlockState(furnacePos);
        for (int t = 0; t < 205; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, furnacePos, furnaceState, furnace);
        }
        final ItemStack smelted = furnace.getItem(2);
        helper.assertTrue(smelted.is(TheKerllos.SOURCE_CRYSTAL.get()) && smelted.getCount() == 4,
                "Real vanilla furnace smelting 1 source_log must output 4 source_crystal, got " + smelted);
    }
}
