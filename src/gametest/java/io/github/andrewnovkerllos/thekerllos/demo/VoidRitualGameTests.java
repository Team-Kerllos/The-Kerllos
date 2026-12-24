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
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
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
    @GameTest(template = "small_arena", timeoutTicks = 25)
    public static void voidBladeRitualUsesRealRecipeAndSeparateManaPayments(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(VoidRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建虚无阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var core = table.getItems();
        for (final int slot : new int[]{0, 2, 6, 8}) {
            core.setStackInSlot(slot, new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()));
        }
        core.setStackInSlot(1, new ItemStack(Items.ENDER_EYE));
        core.setStackInSlot(3, new ItemStack(Items.ECHO_SHARD, 2));
        core.setStackInSlot(4, new ItemStack(Items.DIAMOND_SWORD));
        ManaStorage.set(ManaStorage.itemTag(core.getStackInSlot(4)), ManaAttribute.MANA2, 7);
        core.setStackInSlot(5, new ItemStack(Items.ECHO_SHARD));
        core.setStackInSlot(7, new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        final var sand = TheKerllos.VOID_SAND_ITEM.get();
        // 故意把四块虚无沙连续摆放，偏离 JEI 的对称示范。
        final var pedestals = new VoidRitualPedestalBlockEntity[8];
        for (int i = 0; i < pedestals.length; i++) {
            final var pedestalPos = pos.offset(VoidRitualArrayMultiblock.PEDESTAL_OFFSETS[i]);
            pedestals[i] = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pedestalPos);
            pedestals[i].setHeld(new ItemStack(i < 4 ? sand : Items.ENDER_PEARL));
        }
        final var first = (VoidManaTankBlockEntity) level.getBlockEntity(
                pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[0]));
        final var second = (VoidManaTankBlockEntity) level.getBlockEntity(
                pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[1]));
        first.fill(new FluidStack(ManaFluids.VOID.source.get(), 500), IFluidHandler.FluidAction.EXECUTE);
        second.fill(new FluidStack(ManaFluids.VOID.source.get(), 249), IFluidHandler.FluidAction.EXECUTE);

        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "void-blade-ritual"));
        player.setShiftKeyDown(true);
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        final var staffMana = ManaStorage.itemTag(staff);
        ManaStorage.set(staffMana, ManaAttribute.MANA2, 10);
        ManaStorage.set(staffMana, ManaAttribute.MANA3, 11);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        final Runnable use = () -> staff.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));

        use.run();
        helper.assertTrue(!table.isBusy() && first.getFluid().getAmount() == 500
                        && second.getFluid().getAmount() == 249 && ManaStorage.get(staffMana, ManaAttribute.MANA2) == 10,
                "柱顶仅有 749 mB 时不得启动、扣罐或扣杖");
        second.fill(new FluidStack(ManaFluids.VOID.source.get(), 51), IFluidHandler.FluidAction.EXECUTE);

        core.setStackInSlot(5, new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get()));
        use.run();
        helper.assertFalse(table.isBusy(), "中央右格须放回响碎片，不能放磨制虚无黑曜石");
        core.setStackInSlot(5, new ItemStack(Items.ECHO_SHARD));
        pedestals[7].setHeld(new ItemStack(sand));
        use.run();
        helper.assertTrue(!table.isBusy() && second.getFluid().getAmount() == 300,
                "五块虚无沙和三枚末影珍珠不得启动或扣费");
        pedestals[7].setHeld(new ItemStack(Items.ENDER_PEARL));
        ManaStorage.set(staffMana, ManaAttribute.MANA2, 4);
        use.run();
        helper.assertTrue(!table.isBusy() && first.getFluid().getAmount() == 500
                        && second.getFluid().getAmount() == 300,
                "法杖不足 5 mB 时不得从储罐启动仪式");
        ManaStorage.set(staffMana, ManaAttribute.MANA2, 10);
        use.run();

        helper.assertTrue(table.isBusy() && first.getFluid().isEmpty() && second.getFluid().getAmount() == 50
                        && ManaStorage.get(staffMana, ManaAttribute.MANA2) == 5
                        && ManaStorage.get(staffMana, ManaAttribute.MANA3) == 11
                        && core.getStackInSlot(3).is(Items.ECHO_SHARD) && core.getStackInSlot(3).getCount() == 1,
                "储罐应合扣 750 mB，法杖另扣 5 mB，核心同格余料须保留");
        for (final var pedestal : pedestals) {
            helper.assertTrue(pedestal.isLocked() && !pedestal.getHeld().isEmpty(), "结算前锁定各外圈材料");
        }
        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            final var result = table.getResult();
            final var base = RitualRecipe.VOID_BLADE.baseResult();
            helper.assertTrue(result.is(TheKerllos.VOID_BLADE.get()) && result.getCount() == 1
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA2) == 757
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA3) == 0
                            && base.is(TheKerllos.VOID_BLADE.get())
                            && ManaStorage.get(ManaStorage.peekItemTag(base), ManaAttribute.MANA2) == 750,
                    "应产出继承材料魔力的虚无之刃，JEI 基础产物只计储罐的 750");
            helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.isManaFrameWeapon(base)
                            && !io.github.andrewnovkerllos.thekerllos.mana.ManaSpectrum.from(
                                    ManaStorage.peekItemTag(base), false).isEmpty()
                            && !io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildAnimatedLines(
                                    ManaStorage.peekItemTag(base), false, 0L).isEmpty(),
                    "虚无之刃标准产物应触发流光边框与魔力值提示");
            final var tab = TheKerllos.KERLLOS_TAB.get();
            tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                    level.enabledFeatures(), true, level.registryAccess()));
            final boolean hasManaVoidBlade = tab.getDisplayItems().stream()
                    .anyMatch(stack -> stack.is(TheKerllos.VOID_BLADE.get())
                            && ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA2) == 750);
            helper.assertTrue(hasManaVoidBlade, "创造栏中的虚无之刃应携带 750 点虚无魔力以显示提示与光效");
            for (final var pedestal : pedestals) {
                helper.assertTrue(!pedestal.isLocked() && pedestal.getHeld().isEmpty(), "结算后消耗全部外圈材料");
            }
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 25)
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
        // 注入专用配方验证无序核心及副产物，不影响正式虚无之刃配方。
        var recipes = List.of(new RitualRecipe(false, false, List.of(Items.APPLE, Items.STICK),
                List.of(Items.IRON_INGOT, Items.COAL), 100, Items.EMERALD,
                Map.of(new RitualRecipe.Slot(RitualRecipe.Area.CORE, 4), Items.BOWL,
                        new RitualRecipe.Slot(RitualRecipe.Area.OUTER, 2), Items.GLASS_BOTTLE)));
        RitualCrafting.start(level, table, player, recipes);
        helper.assertTrue(!table.isBusy() && first.getFluid().getAmount() == 40, "不足时不可部分抽取");
        second.fill(new FluidStack(ManaFluids.VOID.source.get(), 80), IFluidHandler.FluidAction.EXECUTE);
        RitualCrafting.start(level, table, player, recipes);
        helper.assertTrue(table.isBusy() && first.getFluid().isEmpty() && second.getFluid().getAmount() == 20
                && GravityStaffItem.modelForm(staff) == 0 && !staff.hasTag()
                && a.isLocked() && a.getHeld().is(Items.COAL), "跨罐扣费，法杖归零且清理冗余标签");
        helper.assertTrue(RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[2]))
                        && RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[6])),
                "放有物品的仪式基座应在仪式期间向主方块发射粒子");
        helper.assertFalse(RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[0]))
                        || RitualCrafting.shouldEmitBeam(level, pos.offset(offsets[1])),
                "空仪式基座在仪式期间不应向主方块发射粒子");
        table.load(table.saveWithoutMetadata());
        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(table.getResult().is(Items.EMERALD)
                    && ManaStorage.get(ManaStorage.peekItemTag(table.getResult()), ManaAttribute.MANA2) == 100
                    && !a.isLocked() && a.getHeld().is(Items.GLASS_BOTTLE)
                    && table.getItems().getStackInSlot(4).is(Items.BOWL), "重载后按指定位置留下副产物");
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 25)
    public static void canceledVoidRitualRefundsTanksAndPreservesDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(7, 4, 7));
        helper.assertTrue(VoidRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建虚无阵");
        var table = DemoCraftingBlockEntity.at(level, pos);
        var tanks = VoidRitualArrayMultiblock.TANK_OFFSETS;
        var first = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(tanks[0]));
        var second = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(tanks[1]));
        first.fill(new FluidStack(ManaFluids.VOID.source.get(), 40), IFluidHandler.FluidAction.EXECUTE);
        second.fill(new FluidStack(ManaFluids.VOID.source.get(), 80), IFluidHandler.FluidAction.EXECUTE);

        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "void-cancel"));
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA2, 10);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);

        var offsets = VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        var pedA = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[2]));
        var pedB = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[6]));
        pedA.setHeld(new ItemStack(Items.COAL));
        pedB.setHeld(new ItemStack(Items.IRON_INGOT));
        table.getItems().setStackInSlot(0, new ItemStack(Items.STICK));
        table.getItems().setStackInSlot(8, new ItemStack(Items.APPLE));

        var recipes = List.of(new RitualRecipe(false, false, List.of(Items.APPLE, Items.STICK),
                List.of(Items.IRON_INGOT, Items.COAL), 100, Items.EMERALD, Map.of()));
        RitualCrafting.start(level, table, player, recipes);
        helper.assertTrue(table.isBusy() && first.getFluid().isEmpty() && second.getFluid().getAmount() == 20,
                "虚无仪式启动应扣除跨罐 100 mB");
        // 验证已扣储罐记录经 NBT 持久化后仍可完整退回。
        table.load(table.saveWithoutMetadata());

        // 1. 中途拆换基座导致结算取消：退回两个储罐魔力并掉出已提交核心材料。
        var brokenPedPos = pos.offset(offsets[2]);
        level.removeBlock(brokenPedPos, false);
        level.setBlockAndUpdate(brokenPedPos, TheKerllos.VOID_RITUAL_PEDESTAL.get().defaultBlockState());

        var dropBox = new AABB(pos).inflate(2.5d);
        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(!table.isBusy() && table.getResult().isEmpty()
                            && first.getFluid().getAmount() == 40 && second.getFluid().getAmount() == 80
                            && !pedB.isLocked() && pedB.getHeld().is(Items.IRON_INGOT),
                    "拆换基座取消虚无仪式后应将跨罐扣除的 40/60 mB 原路退回并解锁其余基座");
            var drops = level.getEntitiesOfClass(ItemEntity.class, dropBox);
            helper.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.APPLE))
                            && drops.stream().anyMatch(e -> e.getItem().is(Items.STICK)),
                    "取消后已提交核心材料应退回掉落");
            drops.forEach(ItemEntity::discard);

            // 2. 再次启动后在 doTileDrops=false 下同步拆毁主台：既退储罐又不得静默吞没核心材料。
            var pedANew = (VoidRitualPedestalBlockEntity) level.getBlockEntity(brokenPedPos);
            pedANew.setHeld(new ItemStack(Items.COAL));
            table.getItems().setStackInSlot(0, new ItemStack(Items.STICK));
            table.getItems().setStackInSlot(8, new ItemStack(Items.APPLE));
            RitualCrafting.start(level, table, player, recipes);
            helper.assertTrue(table.isBusy() && first.getFluid().isEmpty() && second.getFluid().getAmount() == 20
                            && !staff.hasTag(),
                    "第二次启动应再次扣储罐并将法杖清净归零");

            var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
            boolean previous = rule.get();
            try {
                rule.set(false, level.getServer());
                level.removeBlock(pos, false);
            } finally {
                rule.set(previous, level.getServer());
            }
            var noDropDrops = level.getEntitiesOfClass(ItemEntity.class, dropBox);
            helper.assertTrue(first.getFluid().getAmount() == 40 && second.getFluid().getAmount() == 80
                            && noDropDrops.stream().anyMatch(e -> e.getItem().is(Items.APPLE))
                            && noDropDrops.stream().anyMatch(e -> e.getItem().is(Items.STICK)),
                    "doTileDrops=false 下拆台仍须退回虚无储罐魔力并掉出全部已提交原料");
            noDropDrops.forEach(ItemEntity::discard);
            helper.succeed();
        });
    }
}
