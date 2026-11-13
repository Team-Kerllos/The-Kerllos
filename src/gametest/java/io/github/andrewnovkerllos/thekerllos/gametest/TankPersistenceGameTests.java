// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** 虚无魔力储罐：破坏时保留魔力（写入掉落物 NBT），放下后读回。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class TankPersistenceGameTests {
    private TankPersistenceGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void breakingAFilledTankKeepsItsMana(final GameTestHelper helper) {
        helper.setBlock(new BlockPos(6, 3, 6), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(6, 3, 6)));
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 300),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);

        final ItemStack drop = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        drop.getOrCreateTag().put("BlockEntityTag", tank.saveWithoutMetadata());

        helper.assertTrue(VoidManaTankItem.storedMana(drop) == 300,
                "The dropped tank item must remember the stored 300 mB");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void placingTheItemRestoresTheMana(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(10, 3, 6);
        helper.setBlock(rel, TheKerllos.VOID_MANA_TANK.get());
        final BlockPos abs = helper.absolutePos(rel);
        final VoidManaTankBlockEntity tank = (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(abs);
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 300),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        final var saved = tank.saveWithoutMetadata();

        // 模拟重新放下：新建一个空方块实体，按物品 NBT 里的存档 load 回去。
        final VoidManaTankBlockEntity fresh =
                new VoidManaTankBlockEntity(abs, helper.getLevel().getBlockState(abs));
        helper.assertTrue(fresh.getFluid().isEmpty(), "A fresh block entity must start empty");
        fresh.load(saved);
        helper.assertTrue(fresh.getFluid().getAmount() == 300,
                "Loading the saved tag must restore the 300 mB");
        helper.assertTrue(fresh.getFluid().getFluid().isSame(ManaFluids.VOID.source.get()),
                "The restored fluid must still be void mana");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void emptyTankItemHasNoTooltipData(final GameTestHelper helper) {
        final ItemStack empty = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        helper.assertTrue(VoidManaTankItem.storedMana(empty) == 0,
                "A freshly crafted tank must report 0 mB");
        helper.assertTrue(empty.getTag() == null, "A fresh tank item must not carry NBT");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void tankUseKeepsAcceptingOnlyVoidMana(final GameTestHelper helper) {
        helper.setBlock(new BlockPos(2, 3, 2), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(2, 3, 2)));
        final int sourceFilled = tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 100),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(sourceFilled == 0, "Source mana must never enter the void tank");
        final int voidFilled = tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 100),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(voidFilled == 100, "Void mana must be accepted");
        helper.succeed();
    }

    /** 供别处引用，避免误删方块类导入。 */
    @SuppressWarnings("unused")
    private static Block tankBlock() {
        return TheKerllos.VOID_MANA_TANK.get();
    }
}
