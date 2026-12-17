// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class VoidRitualGameTests {
    @GameTest(template = "small_arena", timeoutTicks = 140)
    public static void unorderedTankPaymentAndRemainders(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(VoidRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建虚无阵");
        var table = DemoCraftingBlockEntity.at(level, pos);
        var tanks = VoidRitualArrayMultiblock.TANK_OFFSETS;
        var first = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(tanks[0]));
        var second = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(tanks[1]));
        first.fill(new FluidStack(ManaFluids.VOID.source.get(), 40), IFluidHandler.FluidAction.EXECUTE);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "void-ritual"));
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA2, 5);
        var offsets = VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        var a = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[2]));
        var b = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[6]));
        a.setHeld(new ItemStack(Items.COAL));
        b.setHeld(new ItemStack(Items.IRON_INGOT));
        table.getItems().setStackInSlot(8, new ItemStack(Items.APPLE));
        table.getItems().setStackInSlot(0, new ItemStack(Items.STICK));
        // 仅测试注入，无正式虚无配方。
        var recipes = List.of(new RitualRecipe(false, false, List.of(Items.APPLE, Items.STICK),
                List.of(Items.IRON_INGOT, Items.COAL), 100, Items.EMERALD,
                Map.of(new RitualRecipe.Slot(RitualRecipe.Area.CORE, 4), Items.BOWL,
                        new RitualRecipe.Slot(RitualRecipe.Area.OUTER, 2), Items.GLASS_BOTTLE)));
        RitualCrafting.start(level, table, player, recipes);
        helper.assertTrue(!table.isBusy() && first.getFluid().getAmount() == 40, "不足时不可部分抽取");
        second.fill(new FluidStack(ManaFluids.VOID.source.get(), 80), IFluidHandler.FluidAction.EXECUTE);
        RitualCrafting.start(level, table, player, recipes);
        helper.assertTrue(table.isBusy() && first.getFluid().isEmpty() && second.getFluid().getAmount() == 20
                && GravityStaffItem.modelForm(staff) == 0 && a.isLocked() && a.getHeld().is(Items.COAL), "跨罐扣费，法杖归零");
        helper.assertTrue(RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[2]))
                        && RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[6])),
                "放有物品的仪式基座应在仪式期间向主方块发射粒子");
        helper.assertFalse(RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[0]))
                        || RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[1])),
                "空仪式基座在仪式期间不应向主方块发射粒子");
        table.load(table.saveWithoutMetadata());
        helper.runAfterDelay(102, () -> {
            helper.assertTrue(table.getResult().is(Items.EMERALD)
                    && ManaStorage.get(ManaStorage.peekItemTag(table.getResult()), ManaAttribute.MANA2) == 100
                    && !a.isLocked() && a.getHeld().is(Items.GLASS_BOTTLE)
                    && table.getItems().getStackInSlot(4).is(Items.BOWL), "重载后按指定位置留下副产物");
            helper.succeed();
        });
    }
}
