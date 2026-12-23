// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void tankPersistenceSuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkBreakingAFilledTankKeepsItsMana(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkPlacingTheItemRestoresTheMana(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkEmptyTankItemHasNoTooltipData(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkTankUseKeepsAcceptingOnlyVoidMana(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkCorruptStoredManaNbtReportsZero(helper);
        checkExplosionLootKeepsTheStoredMana(helper);
        helper.succeed();
    }

    private static void checkBreakingAFilledTankKeepsItsMana(final GameTestHelper helper) {
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(0, 1, 0)));
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 300),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);

        final ItemStack drop = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        drop.getOrCreateTag().put("BlockEntityTag", tank.saveWithoutMetadata());

        helper.assertTrue(VoidManaTankItem.storedMana(drop) == 300,
                "The dropped tank item must remember the stored 300 mB");
    }

    private static void checkPlacingTheItemRestoresTheMana(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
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
    }

    private static void checkEmptyTankItemHasNoTooltipData(final GameTestHelper helper) {
        final ItemStack empty = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        helper.assertTrue(VoidManaTankItem.storedMana(empty) == 0,
                "A freshly crafted tank must report 0 mB");
        helper.assertTrue(empty.getTag() == null, "A fresh tank item must not carry NBT");

        final BlockPos rel = new BlockPos(0, 1, 0);
        helper.setBlock(rel, TheKerllos.VOID_MANA_TANK.get());
        final BlockPos abs = helper.absolutePos(rel);
        final VoidManaTankBlockEntity tank = (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(abs);
        helper.assertTrue(!tank.saveWithoutMetadata().contains("Tank"),
                "An empty void tank must not write a redundant Tank tag");
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 100),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        tank.load(new CompoundTag());
        helper.assertTrue(tank.getFluid().isEmpty(),
                "Loading NBT without a Tank key must clear previous fluid");
    }

    private static void checkTankUseKeepsAcceptingOnlyVoidMana(final GameTestHelper helper) {
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(0, 1, 0)));
        final int sourceFilled = tank.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 100),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(sourceFilled == 0, "Source mana must never enter the void tank");
        final int voidFilled = tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 100),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(voidFilled == 100, "Void mana must be accepted");
    }

    private static void checkCorruptStoredManaNbtReportsZero(final GameTestHelper helper) {
        // Production shape is BlockEntityTag.Tank.{FluidName,Amount} (see saveAdditional and the
        // loot-table copy_nbt target). Build each case with that wrapper so the sanitization
        // paths in storedMana really execute.
        // Missing FluidName: placement sanitizes it away, so the tooltip must not show a fake amount.
        final ItemStack nameless = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        final CompoundTag namelessTank = new CompoundTag();
        namelessTank.putInt("Amount", 300);
        final CompoundTag namelessWrapper = new CompoundTag();
        namelessWrapper.put("Tank", namelessTank);
        nameless.getOrCreateTag().put("BlockEntityTag", namelessWrapper);
        helper.assertTrue(VoidManaTankItem.storedMana(nameless) == 0,
                "A tank NBT without a FluidName must report 0 mB");

        // Unparsable FluidName must not crash or report a fake amount.
        final ItemStack corrupt = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        final CompoundTag corruptTank = new CompoundTag();
        corruptTank.putString("FluidName", "not a valid resource location!!");
        corruptTank.putInt("Amount", 300);
        final CompoundTag corruptWrapper = new CompoundTag();
        corruptWrapper.put("Tank", corruptTank);
        corrupt.getOrCreateTag().put("BlockEntityTag", corruptWrapper);
        helper.assertTrue(VoidManaTankItem.storedMana(corrupt) == 0,
                "A tank NBT with a corrupt FluidName must report 0 mB");

        // A foreign fluid smuggled into the NBT is rejected on placement, so the tooltip is 0 too.
        final ItemStack foreign = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        final CompoundTag foreignTank = new CompoundTag();
        foreignTank.putString("FluidName", "minecraft:water");
        foreignTank.putInt("Amount", 300);
        final CompoundTag foreignWrapper = new CompoundTag();
        foreignWrapper.put("Tank", foreignTank);
        foreign.getOrCreateTag().put("BlockEntityTag", foreignWrapper);
        helper.assertTrue(VoidManaTankItem.storedMana(foreign) == 0,
                "A tank NBT holding a foreign fluid must report 0 mB");

        // The legitimate void-mana shape still reports its amount.
        final ItemStack valid = new ItemStack(TheKerllos.VOID_MANA_TANK_ITEM.get());
        final CompoundTag validTank = new CompoundTag();
        validTank.putString("FluidName", "thekerllos:mana2");
        validTank.putInt("Amount", 250);
        final CompoundTag validWrapper = new CompoundTag();
        validWrapper.put("Tank", validTank);
        valid.getOrCreateTag().put("BlockEntityTag", validWrapper);
        helper.assertTrue(VoidManaTankItem.storedMana(valid) == 250,
                "A valid void-mana tank NBT must report its 250 mB");
    }

    private static void checkExplosionLootKeepsTheStoredMana(final GameTestHelper helper) {
        // Explosions drop through the loot table, not playerDestroy: the table must copy the
        // Tank tag into BlockEntityTag.Tank (the shulker-box pattern) or an explosion silently
        // wipes the stored fluid.
        final String json;
        try (final java.io.InputStream in = TankPersistenceGameTests.class.getClassLoader()
                .getResourceAsStream("data/thekerllos/loot_tables/blocks/void_mana_tank.json")) {
            helper.assertTrue(in != null, "The tank loot table must be present on the classpath");
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (final java.io.IOException exception) {
            throw new RuntimeException("Cannot read the tank loot table", exception);
        }
        helper.assertTrue(json.contains("\"function\": \"minecraft:copy_nbt\""),
                "The tank loot table must carry a copy_nbt function");
        helper.assertTrue(json.contains("\"source\": \"Tank\"")
                        && json.contains("\"target\": \"BlockEntityTag.Tank\""),
                "copy_nbt must copy the Tank tag into BlockEntityTag.Tank");
    }

    /** 供别处引用，避免误删方块类导入。 */
    @SuppressWarnings("unused")
    private static Block tankBlock() {
        return TheKerllos.VOID_MANA_TANK.get();
    }
}
