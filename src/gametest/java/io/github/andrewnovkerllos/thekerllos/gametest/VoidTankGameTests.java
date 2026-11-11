// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The void mana tank: capacity, fluid filter, level mapping and collision hull. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class VoidTankGameTests {
    private VoidTankGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void tankHoldsOneThousandMillibucketsOfVoidManaOnly(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(7, 3, 4));
        helper.setBlock(new BlockPos(7, 3, 4), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(pos);

        helper.assertTrue(tank.getFluid().isEmpty(), "A placed tank starts empty");
        helper.assertTrue(tank.getTankCapacity(0) == VoidManaTankBlockEntity.CAPACITY,
                "The tank must hold exactly 1000 mB");
        helper.assertTrue(tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 200),
                IFluidHandler.FluidAction.EXECUTE) == 0,
                "Only void mana may enter the tank");
        helper.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 200),
                IFluidHandler.FluidAction.EXECUTE) == 0,
                "Water must be rejected");
        helper.assertTrue(tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 1200),
                IFluidHandler.FluidAction.EXECUTE) == 1000,
                "Filling must clamp to the 1000 mB capacity");
        helper.assertTrue(tank.fillRatio() == 1.0f, "A full tank reports a ratio of 1");

        tank.drain(500, IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(tank.fillRatio() == 0.5f, "Half the fluid gives a ratio of 0.5");
        final float half = tank.fluidSurfaceY();
        helper.assertTrue(half > VoidManaTankBlockEntity.BOTTOM && half < VoidManaTankBlockEntity.TOP,
                "The surface must sit between the base plate and the cap");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void tankCollisionHugsTheModelShell(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(9, 3, 4);
        helper.setBlock(pos, TheKerllos.VOID_MANA_TANK.get());
        final VoxelShape shape = helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos));
        helper.assertTrue(shape.min(Direction.Axis.X) == 2.0d / 16.0d
                        && shape.max(Direction.Axis.X) == 14.0d / 16.0d,
                "Collision must hug the 12 wide model shell on X");
        helper.assertTrue(shape.min(Direction.Axis.Z) == 2.0d / 16.0d
                        && shape.max(Direction.Axis.Z) == 14.0d / 16.0d,
                "Collision must hug the model shell on Z");
        helper.assertTrue(shape.min(Direction.Axis.Y) == 0.0d
                        && shape.max(Direction.Axis.Y) == 15.0d / 16.0d,
                "Collision must hug the model height on Y");
        helper.succeed();
    }
}
