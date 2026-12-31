// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.item.SourceBuildingItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class BuildPlacementGameTests {
    @GameTest(batch = "multiblock_autobuild", template = "tree_arena", timeoutTicks = 40)
    public static void sourceBuildingBalance(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockSurvivalPlayer();
        var brick = new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS.get());
        SourceCarrier.drainOne(brick, 5);
        var input = new SimpleContainer(brick);
        var wall = level.getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING).stream()
                .filter(r -> r.getId().getPath().equals("cut_source_crystal_stone_brick_wall_from_source_crystal_stone_bricks"))
                .findFirst().orElseThrow().assemble(input, level.registryAccess());
        wall = ItemStack.of(wall.save(new CompoundTag()));
        h.assertTrue(SourceCarrier.available(wall) == 15, "切石和重载保留余量");
        var pos = h.absolutePos(new BlockPos(8, 5, 8));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, wall);
        var result = ((BlockItem) wall.getItem()).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, wall, hit));
        h.assertTrue(result == InteractionResult.FAIL && !wall.isEmpty() && level.isEmptyBlock(pos), "余墙不得落位或扣物");
        var slab = new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB.get());
        var tag = ManaStorage.itemTag(slab);
        ManaStorage.set(tag, ManaAttribute.MANA1, 0);
        h.assertFalse(SourceBuildingItem.canPlaceBalance(slab), "显式零不得回填");
        ManaStorage.set(tag, ManaAttribute.MANA1, 10);
        h.assertTrue(SourceBuildingItem.canPlaceBalance(slab), "标准半砖应允许放置");
        ManaStorage.set(tag, ManaAttribute.MANA2, 1);
        level.setBlock(pos, TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB.get().defaultBlockState(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, slab);
        h.assertTrue(((BlockItem) slab.getItem()).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, slab, hit))
                == InteractionResult.FAIL && !slab.isEmpty(), "附带虚无的半砖不得合并");
        level.setBlock(pos, DemoRegistry.SOURCE_TABLE.get().defaultBlockState(), 3);
        player.getInventory().add(brick.copy());
        h.assertTrue(MultiblockAutoBuilder.buildFromInventory(level, pos, player) == 0, "搭建不得消耗异常余额");
        player.getInventory().add(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS.get()));
        h.assertTrue(MultiblockAutoBuilder.buildFromInventory(level, pos, player) == 1, "应跳过余砖使用标准砖");
        h.succeed();
    }

    @GameTest(batch = "multiblock_autobuild", template = "tree_arena", timeoutTicks = 40)
    public static void blockedAndUnauthorized(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(8, 5, 8));
        level.setBlock(center, TheKerllos.VOID_SACRIFICE_ALTAR.get().defaultBlockState(), 3);
        var player = h.makeMockSurvivalPlayer();
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        var material = new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get(), 4);
        player.getInventory().items.set(2, material);
        player.getAbilities().mayBuild = false;
        var ctx = new UseOnContext(level, player, InteractionHand.MAIN_HAND, staff,
                new BlockHitResult(Vec3.atCenterOf(center), Direction.UP, center, false));
        h.assertTrue(staff.onItemUseFirst(ctx) == InteractionResult.PASS && material.getCount() == 4, "无建造权限应跳过");
        player.getAbilities().mayBuild = true;
        var target = VoidSacrificeCircleMultiblock.entries().stream()
                .filter(e -> e.previewState().get().is(TheKerllos.VOID_OBSIDIAN.get())).findFirst().orElseThrow().worldPos(center);
        var cow = EntityType.COW.create(level);
        cow.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0, 0);
        level.addFreshEntity(cow);
        h.assertFalse(VoidSacrificeCircleMultiblock.buildInWorld(level, center).success(), "实体占位应阻止整阵搭建");
        h.assertTrue(MultiblockAutoBuilder.buildFromInventory(level, center, player) == 3
                && material.getCount() == 1 && level.isEmptyBlock(target), "仅跳过牛占据的格子");
        cow.discard();
        h.assertTrue(MultiblockAutoBuilder.buildFromInventory(level, center, player) == 1, "移开后可补齐");
        h.succeed();
    }

    @GameTest(batch = "multiblock_autobuild", template = "tree_arena", timeoutTicks = 40)
    public static void refusedWrites(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(8, 5, 8));
        level.setBlock(center, DemoRegistry.DEMO_BLOCK.get().defaultBlockState(), 3);
        var player = h.makeMockSurvivalPlayer();
        var sand = new ItemStack(TheKerllos.VOID_SAND_ITEM.get());
        var core = new ItemStack(TheKerllos.VOID_REACTION_CORE.get());
        player.getInventory().items.set(2, sand);
        player.getInventory().offhand.set(0, core);
        var entry = VoidRitualArrayMultiblock.entries().stream()
                .filter(e -> e.previewState().get().is(TheKerllos.VOID_SAND.get())).findFirst().orElseThrow();
        var target = entry.worldPos(center);
        level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 3);
        boolean[] attempted = {false};
        int count = MultiblockAutoBuilder.buildFromInventory(level, center, player, (pos, state) -> {
            attempted[0] = true;
            return false;
        });
        h.assertTrue(attempted[0] && count == 0 && !sand.isEmpty() && !core.isEmpty(), "拒写不得扣沙、扣核心或计数");
        var plan = new BuildPlacement();
        plan.add(target, level.getBlockState(target), entry.previewState().get());
        plan.add(target.above(3), level.getBlockState(target.above(3)), Blocks.STONE.defaultBlockState());
        var failed = plan.commit(level, (pos, state) -> pos.equals(target) && level.setBlock(pos, state, 3));
        h.assertTrue(target.above(3).equals(failed) && level.isEmptyBlock(target)
                && level.getBlockState(target.below()).is(Blocks.STONE), "仅回滚本次放置");
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1),
                item -> item.getItem().is(TheKerllos.VOID_REACTION_CORE.get())).isEmpty(), "撤回埋核沙不得掉落核心");
        h.succeed();
    }
}
