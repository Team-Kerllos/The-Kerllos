// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The fluids, their anchors and the crystal cauldron are wired up correctly. */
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

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void crystalCauldronAcceptsAnyFluid(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 3, 2));
        helper.setBlock(new BlockPos(2, 3, 2), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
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
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void crystalCauldronCollisionMatchesVanilla(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        helper.setBlock(new BlockPos(3, 3, 3), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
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
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 60)
    public static void cauldronReactionRequiresItemsInside(final GameTestHelper helper) {
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(7, 3, 7));
        helper.setBlock(new BlockPos(7, 3, 7), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final SourceCrystalCauldronBlockEntity cauldron =
                (SourceCrystalCauldronBlockEntity) helper.getLevel().getBlockEntity(cauldronPos);
        cauldron.setFluid(new FluidStack(Fluids.WATER, 1000));

        // Reagents dropped outside the cauldron mouth must not start the reaction.
        final ItemEntity slime = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 3.5d, cauldronPos.getY() + 0.5d, cauldronPos.getZ() + 0.5d,
                new ItemStack(Items.SLIME_BALL));
        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                cauldronPos.getX() + 3.6d, cauldronPos.getY() + 0.5d, cauldronPos.getZ() + 0.6d,
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()));
        helper.getLevel().addFreshEntity(slime);
        helper.getLevel().addFreshEntity(dust);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER),
                    "Items outside the cauldron must not convert the water");
            helper.succeed();
        });
    }

    @GameTest(template = "ability_arena", timeoutTicks = 120)
    public static void crystalCauldronConvertsWaterWithSlimeBallAndPoweredDust(
            final GameTestHelper helper) {
        // 注意：本测试必须独占一块场地——manaFluidBlockCanBePlaced 占 (4,3,4)、
        // collision 占 (3,3,3) 等，批量并行共享世界时坐标重叠会互相覆盖方块。
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(9, 3, 9));
        helper.setBlock(new BlockPos(9, 3, 9), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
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

        helper.runAfterDelay(60, () -> {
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

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void crystalCauldronRejectsUnderchargedDustAndReregistersOnLoad(
            final GameTestHelper helper) {
        final BlockPos cauldronPos = helper.absolutePos(new BlockPos(11, 3, 9));
        helper.setBlock(new BlockPos(11, 3, 9), TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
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

        helper.runAfterDelay(25, () -> {
            helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER),
                    "Undercharged dust (1 mana) must not convert cauldron water");
            helper.assertTrue(!slime.isRemoved() && !dust.isRemoved(),
                    "Reagents must not be consumed when dust lacks full mana");
            slime.discard();
            dust.discard();
            helper.succeed();
        });
    }
}
