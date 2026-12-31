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
    @GameTest(template = "tree_arena", timeoutTicks = 25)
    public static void voidBladeRitualUsesRealRecipeAndSeparateManaPayments(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(16, 4, 16));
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

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void fateCrossbowVoidRitualChecksLayoutAndFullTankCost(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(16, 4, 16));
        helper.assertTrue(VoidRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建虚无阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var core = table.getItems();
        // 原版弩摆位，铁锭替换为魂焰锭。
        core.setStackInSlot(0, new ItemStack(Items.STICK));
        core.setStackInSlot(1, new ItemStack(TheKerllos.SOUL_FLAME_INGOT.get()));
        core.setStackInSlot(2, new ItemStack(Items.STICK));
        core.setStackInSlot(3, new ItemStack(Items.STRING));
        core.setStackInSlot(4, new ItemStack(Items.TRIPWIRE_HOOK));
        core.setStackInSlot(5, new ItemStack(Items.STRING));
        core.setStackInSlot(7, new ItemStack(Items.STICK));

        // 任意 4 座外围基座放虚无黑曜石，其余 4 座留空。
        final var offsets = VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        final int[] chosen = {1, 2, 5, 6};
        for (int idx : chosen) {
            ((VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[idx])))
                    .setHeld(new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        }

        final var tank = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[0]));
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 999), IFluidHandler.FluidAction.EXECUTE);
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "fate-ritual"));
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA2, 10);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);

        RitualCrafting.start(level, table, player);
        helper.assertTrue(!table.isBusy() && tank.getFluid().getAmount() == 999, "虚无魔力不足一整罐 1000 时不得启动逆命之弩仪式");

        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 1), IFluidHandler.FluidAction.EXECUTE);
        RitualCrafting.start(level, table, player);
        helper.assertTrue(table.isBusy() && tank.getFluid().isEmpty()
                        && ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA2) == 5,
                "凑满一整罐 1000 虚无魔力应启动逆命之弩仪式并另扣法杖 5 mB");

        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 96);
        helper.runAfterDelay(6, () -> {
            final var result = table.getResult();
            final var base = RitualRecipe.FATE_CROSSBOW.baseResult();
            helper.assertTrue(result.is(TheKerllos.FATE_CROSSBOW.get())
                            && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA2) == 1000
                            && ItemStack.matches(result, base),
                    "逆命之弩成品与 JEI 标准产物应携带 1000 点虚无魔力");
            final var tab = TheKerllos.KERLLOS_TAB.get();
            tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                    level.enabledFeatures(), true, level.registryAccess()));
            helper.assertTrue(tab.getDisplayItems().stream()
                            .anyMatch(stack -> stack.is(TheKerllos.FATE_CROSSBOW.get())
                                    && ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA2) == 1000),
                    "创造栏中的逆命之弩应携带 1000 点虚无魔力");
            for (int idx : chosen) {
                final var ped = (VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[idx]));
                helper.assertTrue(!ped.isLocked() && ped.getHeld().isEmpty(), "完成时消耗 4 块虚无黑曜石");
            }
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "tree_arena", timeoutTicks = 40)
    public static void moltenGoldBlastingCrystalDropAndAllWeaponRitualsAudit(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipeManager = level.getRecipeManager();

        // 1. 熔金锭必须仅在高炉生效，普通熔炉不得匹配，且继承金锭魔力；同时验证真实高炉/熔炉异魔力防混堆。
        final var gold = new ItemStack(Items.GOLD_INGOT);
        ManaStorage.set(ManaStorage.itemTag(gold), ManaAttribute.MANA1, 40);
        final var container = new net.minecraft.world.SimpleContainer(gold);
        helper.assertTrue(recipeManager.getRecipeFor(
                        net.minecraft.world.item.crafting.RecipeType.SMELTING, container, level)
                        .stream().noneMatch(r -> r.getResultItem(level.registryAccess()).is(TheKerllos.MOLTEN_GOLD_INGOT.get())),
                "普通熔炉不得把金锭烧成熔金锭");
        final var blasting = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.BLASTING, container, level);
        helper.assertTrue(blasting.isPresent(), "高炉应存在金锭煅烧为熔金锭的配方");
        final var molten = blasting.get().assemble(container, level.registryAccess());
        helper.assertTrue(molten.is(TheKerllos.MOLTEN_GOLD_INGOT.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(molten), ManaAttribute.MANA1) == 40,
                "高炉煅烧熔金锭应保留金锭魔力");

        // 1b. 真实高炉连续煅烧：正序（含魔→普通）、同值可叠堆、逆序（普通→含魔）与取走后继续，严防魔力复制或丢失。
        final var blastRel = new BlockPos(1, 2, 1);
        final var blastPos = helper.absolutePos(blastRel);
        helper.setBlock(blastRel, net.minecraft.world.level.block.Blocks.BLAST_FURNACE.defaultBlockState());
        final var blastBe = (net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity) level.getBlockEntity(blastPos);
        final var gold100a = new ItemStack(Items.GOLD_INGOT);
        ManaStorage.set(ManaStorage.itemTag(gold100a), ManaAttribute.MANA1, 100);
        blastBe.setItem(0, gold100a);
        blastBe.setItem(1, new ItemStack(Items.COAL, 16));
        for (int t = 0; t < 110; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(2).is(TheKerllos.MOLTEN_GOLD_INGOT.get())
                        && blastBe.getItem(2).getCount() == 1
                        && ManaStorage.get(ManaStorage.peekItemTag(blastBe.getItem(2)), ManaAttribute.MANA1) == 100,
                "高炉首枚含 100 本源金锭应产 1 枚含 100 本源熔金锭");

        // 正序：输出槽已有 100 本源熔金锭时放入普通金锭，必须暂停且保留新原料。
        blastBe.setItem(0, new ItemStack(Items.GOLD_INGOT));
        for (int t = 0; t < 120; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(0).is(Items.GOLD_INGOT) && blastBe.getItem(0).getCount() == 1
                        && blastBe.getItem(2).getCount() == 1
                        && ManaStorage.get(ManaStorage.peekItemTag(blastBe.getItem(2)), ManaAttribute.MANA1) == 100,
                "输出槽已有含魔熔金锭时，普通金锭不得混堆复制魔力");

        // 同值可叠堆：换入同样含 100 本源的金锭应正常叠堆为 2 枚各 100 本源。
        final var gold100b = new ItemStack(Items.GOLD_INGOT);
        ManaStorage.set(ManaStorage.itemTag(gold100b), ManaAttribute.MANA1, 100);
        blastBe.setItem(0, gold100b);
        for (int t = 0; t < 110; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(0).isEmpty() && blastBe.getItem(2).getCount() == 2
                        && ManaStorage.get(ManaStorage.peekItemTag(blastBe.getItem(2)), ManaAttribute.MANA1) == 100,
                "同魔力值的熔金锭应允许正常堆叠为 2 枚");

        // 逆序：输出槽已有普通熔金锭时放入含 100 本源金锭，必须暂停防魔力蒸发；取走旧产物后继续完成。
        blastBe.setItem(2, ItemStack.EMPTY);
        blastBe.setItem(0, new ItemStack(Items.GOLD_INGOT));
        for (int t = 0; t < 110; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(2).is(TheKerllos.MOLTEN_GOLD_INGOT.get())
                        && ManaStorage.peekItemTag(blastBe.getItem(2)).isEmpty(),
                "普通金锭应产无魔力标签熔金锭");
        final var gold100c = new ItemStack(Items.GOLD_INGOT);
        ManaStorage.set(ManaStorage.itemTag(gold100c), ManaAttribute.MANA1, 100);
        blastBe.setItem(0, gold100c);
        for (int t = 0; t < 120; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(0).is(Items.GOLD_INGOT)
                        && ManaStorage.get(ManaStorage.peekItemTag(blastBe.getItem(0)), ManaAttribute.MANA1) == 100
                        && blastBe.getItem(2).getCount() == 1,
                "输出槽已有普通熔金锭时，含魔金锭不得混堆吞魔");
        blastBe.setItem(2, ItemStack.EMPTY);
        for (int t = 0; t < 110; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, blastPos, level.getBlockState(blastPos), blastBe);
        }
        helper.assertTrue(blastBe.getItem(0).isEmpty()
                        && blastBe.getItem(2).is(TheKerllos.MOLTEN_GOLD_INGOT.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(blastBe.getItem(2)), ManaAttribute.MANA1) == 100,
                "取走旧产物后，高炉应继续完成含魔金锭煅烧");

        // 1c. 真实普通熔炉同类防混堆（本源木板 → 本源结晶）。
        final var furnaceRel = new BlockPos(2, 2, 1);
        final var furnacePos = helper.absolutePos(furnaceRel);
        helper.setBlock(furnaceRel, net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
        final var furnaceBe = (net.minecraft.world.level.block.entity.FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        final var plankVoid = new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get());
        ManaStorage.set(ManaStorage.itemTag(plankVoid), ManaAttribute.MANA2, 50);
        furnaceBe.setItem(0, plankVoid);
        furnaceBe.setItem(1, new ItemStack(Items.COAL, 16));
        for (int t = 0; t < 210; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, furnacePos, level.getBlockState(furnacePos), furnaceBe);
        }
        helper.assertTrue(furnaceBe.getItem(2).is(TheKerllos.SOURCE_CRYSTAL.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(furnaceBe.getItem(2)), ManaAttribute.MANA2) == 50,
                "熔炉应产出带 50 虚无附加魔力的本源结晶");
        furnaceBe.setItem(0, new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get()));
        for (int t = 0; t < 210; t++) {
            net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.serverTick(
                    level, furnacePos, level.getBlockState(furnacePos), furnaceBe);
        }
        helper.assertTrue(furnaceBe.getItem(0).is(TheKerllos.SOURCE_PLANKS_ITEM.get())
                        && furnaceBe.getItem(2).getCount() == 1,
                "普通熔炉输出槽已有异魔力本源结晶时，普通木板必须暂停防混堆");

        // 2. 虚无献祭台 1% 概率掉落虚无魂晶（遵守 doMobLoot，且不要求存在储罐）。
        final var dropPos = helper.absolutePos(new BlockPos(3, 2, 3));
        final var mobLootRule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
        final boolean prevMobLoot = mobLootRule.get();
        try {
            mobLootRule.set(false, level.getServer());
            helper.assertFalse(io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents
                    .tryDropVoidSoulCrystal(level, dropPos, 0.001f), "doMobLoot=false 时献祭台不得掉落虚无魂晶");
        } finally {
            mobLootRule.set(prevMobLoot, level.getServer());
        }
        helper.assertFalse(io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents
                .tryDropVoidSoulCrystal(level, dropPos, 0.01f), "掷骰 >= 0.01 不得掉落虚无魂晶");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents
                .tryDropVoidSoulCrystal(level, dropPos, 0.005f), "掷骰 < 0.01 应掉落虚无魂晶");
        final var crystalDrops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(dropPos).inflate(2),
                e -> e.getItem().is(TheKerllos.VOID_SOUL_CRYSTAL.get()));
        helper.assertTrue(crystalDrops.size() == 1, "献祭台周围应恰好生成 1 枚虚无魂晶");
        crystalDrops.forEach(net.minecraft.world.entity.Entity::discard);

        // 3. 检查全部仪式配方的槽位尺寸、JEI 标准产物魔力、光效边框及创造栏同步（含生机锭 25 本源与保留物不双算）。
        final var tab = TheKerllos.KERLLOS_TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                level.enabledFeatures(), true, level.registryAccess()));
        final var displayItems = tab.getDisplayItems();
        for (final var recipe : RitualRecipe.ALL) {
            final int expectedOuter = recipe.source() ? 12 : 8;
            helper.assertTrue(recipe.core().size() == 9 && recipe.outer().size() == expectedOuter,
                    "仪式配方槽位尺寸与界面不符：" + recipe.result());
            final var base = recipe.baseResult();
            helper.assertTrue(!base.isEmpty() && base.is(recipe.result()),
                    "仪式配方 JEI 标准产物异常：" + recipe.result());
            helper.assertTrue(displayItems.stream().anyMatch(stack -> ItemStack.matches(stack, base)),
                    "创造栏仪式产物样品应与 JEI 标准产物一致：" + recipe.result());
            if (recipe.result() != TheKerllos.VITALITY_INGOT.get()
                    && recipe.result() != TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get()
                    && recipe.result() != TheKerllos.DISORDER_STAR.get()) {
                helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.isManaFrameWeapon(base)
                                && !io.github.andrewnovkerllos.thekerllos.mana.ManaSpectrum.from(
                                        ManaStorage.peekItemTag(base), false).isEmpty()
                                && !io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildAnimatedLines(
                                        ManaStorage.peekItemTag(base), false, 0L).isEmpty(),
                        "武器标准产物应触发流光边框与魔力提示：" + recipe.result());
            }
        }
        // 含魔同槽保留物不得计入 baseResult 标准魔力。
        final var retainedProbe = new RitualRecipe(true, true,
                List.of(TheKerllos.SOURCE_CRYSTAL.get(), Items.AIR, Items.AIR,
                        Items.AIR, Items.IRON_INGOT, Items.AIR,
                        Items.AIR, Items.AIR, Items.AIR),
                java.util.Collections.nCopies(12, Items.AIR),
                100, TheKerllos.VITALITY_INGOT.get(),
                java.util.Map.of(new RitualRecipe.Slot(RitualRecipe.Area.CORE, 0), TheKerllos.SOURCE_CRYSTAL.get()));
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(retainedProbe.baseResult()), ManaAttribute.MANA1) == 100,
                "RitualRecipe.baseResult 不得把同槽保留的含魔物品重复计入成品魔力");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.USURPER.baseResult()),
                        ManaAttribute.MANA2) == 2000
                        && ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.REAPER.baseResult()),
                        ManaAttribute.MANA2) == 3000,
                "篡位者与收割者标准成品应分别携带 2000 与 3000 虚无魔力");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.DAY_NIGHT_CYCLE.baseResult()),
                        ManaAttribute.MANA1) == 3150
                        && ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.TIDAL_OATH.baseResult()),
                        ManaAttribute.MANA1) == 1550
                        && ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.WIND_PERCH_BOW.baseResult()),
                        ManaAttribute.MANA1) == 2150
                        && ManaStorage.get(ManaStorage.peekItemTag(RitualRecipe.ICE_BLADE.baseResult()),
                        ManaAttribute.MANA1) == 100,
                "本源武器标准成品魔力数值应与配方守恒一致");

        // 4. 实际启动并完成篡位者（2000）与收割者（3000）虚无仪式。
        final var pos = helper.absolutePos(new BlockPos(16, 4, 16));
        helper.assertTrue(VoidRitualArrayMultiblock.buildInWorld(level, pos).success(), "搭建虚无阵");
        final var table = DemoCraftingBlockEntity.at(level, pos);
        final var core = table.getItems();
        for (int i = 0; i < 9; i++) core.setStackInSlot(i, new ItemStack(RitualRecipe.USURPER.core().get(i)));
        final var offsets = VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
        for (int i = 0; i < 8; i++) {
            ((VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[i])))
                    .setHeld(new ItemStack(RitualRecipe.USURPER.outer().get(i)));
        }
        final var tank0 = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[0]));
        final var tank1 = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[1]));
        final var tank2 = (VoidManaTankBlockEntity) level.getBlockEntity(pos.offset(VoidRitualArrayMultiblock.TANK_OFFSETS[2]));
        tank0.fill(new FluidStack(ManaFluids.VOID.source.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
        tank1.fill(new FluidStack(ManaFluids.VOID.source.get(), 999), IFluidHandler.FluidAction.EXECUTE);
        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "void-usurper"));
        final var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA2, 10);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        RitualCrafting.start(level, table, player);
        helper.assertTrue(!table.isBusy(), "虚无魔力 1999 不足 2000 时不得启动篡位者仪式");
        tank1.fill(new FluidStack(ManaFluids.VOID.source.get(), 1), IFluidHandler.FluidAction.EXECUTE);
        RitualCrafting.start(level, table, player);
        helper.assertTrue(table.isBusy() && tank0.getFluid().isEmpty() && tank1.getFluid().isEmpty(),
                "凑满 2000 虚无魔力应启动篡位者仪式并抽空两罐");
        DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 100);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(ItemStack.matches(table.getResult(), RitualRecipe.USURPER.baseResult()),
                    "篡位者成品应与 JEI 标准产物一致（2000 虚无）");
            table.takeResult();
            for (int i = 0; i < 9; i++) core.setStackInSlot(i, new ItemStack(RitualRecipe.REAPER.core().get(i)));
            for (int i = 0; i < 8; i++) {
                ((VoidRitualPedestalBlockEntity) level.getBlockEntity(pos.offset(offsets[i])))
                        .setHeld(new ItemStack(RitualRecipe.REAPER.outer().get(i)));
            }
            tank0.fill(new FluidStack(ManaFluids.VOID.source.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
            tank1.fill(new FluidStack(ManaFluids.VOID.source.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
            tank2.fill(new FluidStack(ManaFluids.VOID.source.get(), 999), IFluidHandler.FluidAction.EXECUTE);
            RitualCrafting.start(level, table, player);
            helper.assertTrue(!table.isBusy(), "虚无魔力 2999 不足 3000 时不得启动收割者仪式");
            tank2.fill(new FluidStack(ManaFluids.VOID.source.get(), 1), IFluidHandler.FluidAction.EXECUTE);
            RitualCrafting.start(level, table, player);
            helper.assertTrue(table.isBusy() && tank0.getFluid().isEmpty()
                            && tank1.getFluid().isEmpty() && tank2.getFluid().isEmpty(),
                    "凑满 3000 虚无魔力应启动收割者仪式并抽空三罐");
            DemoRitualTestAccess.advanceRitualTicks(level, pos, table, 100);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(ItemStack.matches(table.getResult(), RitualRecipe.REAPER.baseResult()),
                        "收割者成品应与 JEI 标准产物一致（3000 虚无）");
                player.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(template = "tree_arena", timeoutTicks = 25)
    public static void unorderedTankPaymentAndRemainders(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(16, 4, 16));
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

    @GameTest(template = "tree_arena", timeoutTicks = 25)
    public static void canceledVoidRitualRefundsTanksAndPreservesDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(16, 4, 16));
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
