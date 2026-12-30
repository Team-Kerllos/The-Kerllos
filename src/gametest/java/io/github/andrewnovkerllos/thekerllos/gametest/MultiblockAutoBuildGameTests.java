// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class MultiblockAutoBuildGameTests {
    private MultiblockAutoBuildGameTests() {
    }

    @GameTest(batch = "multiblock_autobuild", template = "tree_arena", timeoutTicks = 40)
    public static void creativeStaffBuildsConstructAssemblyArray(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(16, 4, 16));
        level.setBlock(center, TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get().defaultBlockState(), 3);
        final BlockPos blocker = center.offset(1, 0, 0);
        level.setBlock(blocker, Blocks.STONE.defaultBlockState(), 3);

        final var player = helper.makeMockPlayer();
        player.getAbilities().instabuild = true;
        player.setShiftKeyDown(true);
        final ItemStack creativeStaff = new ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, creativeStaff);

        final UseOnContext ctx = new UseOnContext(level, player, InteractionHand.MAIN_HAND, creativeStaff,
                new BlockHitResult(Vec3.atCenterOf(center), Direction.UP, center, false));
        final InteractionResult blockedResult = creativeStaff.onItemUseFirst(ctx);
        helper.assertTrue(blockedResult == InteractionResult.CONSUME, "存在阻挡方块时应拒绝搭建");
        helper.assertTrue(level.getBlockState(blocker).is(Blocks.STONE), "阻挡方块不得被破坏");
        helper.assertFalse(ConstructAssemblyArray.formed(level, center), "被阻挡时装配阵不得成型");

        level.setBlock(blocker, Blocks.AIR.defaultBlockState(), 3);
        final InteractionResult builtResult = creativeStaff.onItemUseFirst(ctx);
        helper.assertTrue(builtResult.consumesAction(), "清空阻挡后创造引力法杖应搭建衍构装配阵");
        helper.assertTrue(ConstructAssemblyArray.formed(level, center), "搭建完成后衍构装配阵必须成型");
        helper.succeed();
    }

    @GameTest(batch = "multiblock_autobuild", template = "tree_arena", timeoutTicks = 40)
    public static void gravityStaffBuildsFromInventoryInSurvivalAndCreative(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos altarPos = helper.absolutePos(new BlockPos(6, 4, 6));
        level.setBlock(altarPos, TheKerllos.VOID_SACRIFICE_ALTAR.get().defaultBlockState(), 3);

        final var survival = helper.makeMockSurvivalPlayer();
        final ItemStack staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        survival.setItemInHand(InteractionHand.MAIN_HAND, staff);
        survival.getInventory().add(new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get(), 3));
        survival.getInventory().add(new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get(), 2));
        survival.getInventory().add(new ItemStack(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get(), 1));

        final UseOnContext altarCtx = new UseOnContext(level, survival, InteractionHand.MAIN_HAND, staff,
                new BlockHitResult(Vec3.atCenterOf(altarPos), Direction.UP, altarPos, false));
        final InteractionResult partial = staff.onItemUseFirst(altarCtx);
        helper.assertTrue(partial.consumesAction(), "生存模式引力法杖右键主方块应从背包尝试搭建");
        helper.assertTrue(survival.getInventory().countItem(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get()) == 0
                        && survival.getInventory().countItem(TheKerllos.VOID_OBSIDIAN_ITEM.get()) == 0
                        && survival.getInventory().countItem(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get()) == 0,
                "背包内可用方块应全部消耗用于搭建");
        helper.assertFalse(VoidSacrificeCircleMultiblock.isFormed(level, altarPos), "材料不足时缺口应空置而非强制成型");
        final var altarBe = (VoidSacrificeAltarBlockEntity) level.getBlockEntity(altarPos);
        helper.assertTrue(altarBe != null && altarBe.getHeld().isEmpty(), "引力法杖右键献祭台搭阵时不得被误放上台面");

        // 补齐剩余必选底座材料后再次右键完成成型
        survival.getInventory().add(new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get(), 2));
        survival.getInventory().add(new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get(), 2));
        final InteractionResult complete = staff.onItemUseFirst(altarCtx);
        helper.assertTrue(complete.consumesAction(), "补齐材料后应继续补全空置位置");
        helper.assertTrue(VoidSacrificeCircleMultiblock.isFormed(level, altarPos), "补齐底座后虚无献祭法阵应成型");

        // 创造模式下普通引力法杖同样走物品栏搭建：测试虚无仪式台自动配对虚无沙+虚无反应核心埋核
        final BlockPos voidCenter = helper.absolutePos(new BlockPos(20, 4, 20));
        level.setBlock(voidCenter, DemoRegistry.DEMO_BLOCK.get().defaultBlockState(), 3);
        final var creative = helper.makeMockPlayer();
        creative.getAbilities().instabuild = true;
        final ItemStack creativeOrdinaryStaff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        creative.setItemInHand(InteractionHand.MAIN_HAND, creativeOrdinaryStaff);
        creative.getInventory().add(new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get(), 4));
        creative.getInventory().add(new ItemStack(TheKerllos.VOID_SAND_ITEM.get(), 2));
        creative.getInventory().add(new ItemStack(TheKerllos.VOID_REACTION_CORE.get(), 2));

        final UseOnContext voidCtx = new UseOnContext(level, creative, InteractionHand.MAIN_HAND, creativeOrdinaryStaff,
                new BlockHitResult(Vec3.atCenterOf(voidCenter), Direction.UP, voidCenter, false));
        final InteractionResult voidBuilt = creativeOrdinaryStaff.onItemUseFirst(voidCtx);
        helper.assertTrue(voidBuilt.consumesAction(), "创造模式使用普通引力法杖也应从物品栏搭建");
        int embeddedSand = 0;
        for (final BlockPos offset : new BlockPos[]{
                new BlockPos(0, -1, -1), new BlockPos(-1, -1, 0),
                new BlockPos(1, -1, 0), new BlockPos(0, -1, 1)}) {
            final var st = level.getBlockState(voidCenter.offset(offset));
            if (st.is(TheKerllos.VOID_SAND.get()) && st.getValue(VoidSandBlock.HAS_CORE)) {
                embeddedSand++;
            }
        }
        helper.assertTrue(embeddedSand == 2, "背包内 2 块虚无沙与 2 枚反应核心应自动配对埋入 2 格，其余空置；实际=" + embeddedSand);
        helper.assertTrue(creative.getInventory().countItem(TheKerllos.VOID_SAND_ITEM.get()) == 0
                        && creative.getInventory().countItem(TheKerllos.VOID_REACTION_CORE.get()) == 0,
                "自动埋核应消耗对应虚无沙与虚无反应核心");
        helper.succeed();
    }
}
