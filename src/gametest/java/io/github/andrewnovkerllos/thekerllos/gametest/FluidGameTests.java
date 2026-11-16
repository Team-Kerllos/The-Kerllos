// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The four mana fluids and their blocks are wired up correctly. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class FluidGameTests {
    private FluidGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void fourManaFluidsAreRegistered(final GameTestHelper helper) {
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
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void manaFluidBlockCanBePlaced(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(4, 3, 4);
        helper.setBlock(pos, ManaFluids.SOURCE.block.get());
        helper.assertTrue(helper.getBlockState(pos).is(ManaFluids.SOURCE.block.get()),
                "The source mana fluid block must be placeable");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void redglowSuspensionIsRegistered(final GameTestHelper helper) {
        final ManaFluids.ManaFluidSet set = ManaFluids.REDGLOW_SUSPENSION;
        helper.assertTrue(set.type.get() != null, "redglow_suspension must have a fluid type");
        helper.assertTrue(set.source.get().isSource(set.source.get().defaultFluidState()),
                "redglow_suspension is registered as a source fluid");
        helper.assertTrue(!set.flowing.get().isSource(set.flowing.get().defaultFluidState()),
                "flowing_redglow_suspension must not be a source fluid");
        helper.assertTrue(set.block.get().getFluidState(set.block.get().defaultBlockState()).isSource(),
                "redglow_suspension block must hold a source fluid");

        final BlockPos pos = new BlockPos(6, 3, 6);
        helper.setBlock(pos, set.block.get());
        helper.assertTrue(helper.getBlockState(pos).is(set.block.get()),
                "The redglow suspension block must be placeable");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void redglowSuspensionBucketIsRegistered(final GameTestHelper helper) {
        helper.assertTrue(TheKerllos.REDGLOW_SUSPENSION_BUCKET.get()
                        instanceof net.minecraft.world.item.BucketItem,
                "redglow_suspension_bucket must be a vanilla bucket item");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 80)
    public static void waterConvertsWithSlimeBallAndPoweredDust(final GameTestHelper helper) {
        final BlockPos water = helper.absolutePos(new BlockPos(4, 3, 4));
        helper.setBlock(new BlockPos(4, 3, 4), Blocks.WATER);
        final ItemEntity slime = new ItemEntity(helper.getLevel(),
                water.getX() + 0.5d, water.getY() + 0.5d, water.getZ() + 0.5d,
                new ItemStack(Items.SLIME_BALL));
        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                water.getX() + 0.6d, water.getY() + 0.5d, water.getZ() + 0.6d,
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()));
        helper.getLevel().addFreshEntity(slime);
        helper.getLevel().addFreshEntity(dust);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(helper.getBlockState(new BlockPos(4, 3, 4))
                            .is(ManaFluids.REDGLOW_SUSPENSION.block.get()),
                    "Water with a slime ball and powered dust must become redglow suspension");
            helper.assertTrue(slime.isRemoved() && dust.isRemoved(),
                    "Both reagents must be consumed by the conversion");
            helper.succeed();
        });
    }
}
