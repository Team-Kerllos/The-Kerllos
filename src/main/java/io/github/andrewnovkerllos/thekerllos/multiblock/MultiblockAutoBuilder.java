// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * 引力法杖多方块自动搭建器：无论生存、冒险或创造模式，均从玩家物品栏消耗对应方块搭建任意多方块结构；
 * 缺少方块或目标位已被非替换方块占用时直接跳过空置，不破坏已有方块。
 */
public final class MultiblockAutoBuilder {
    private MultiblockAutoBuilder() {
    }

    private record Target(BlockPos offset, BlockState targetState, Predicate<BlockState> matcher) {
    }

    public static boolean isController(final BlockState state) {
        return state.is(DemoRegistry.SOURCE_TABLE.get())
                || state.is(DemoRegistry.DEMO_BLOCK.get())
                || state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())
                || state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get());
    }

    /** 仅用于客户端判断是否至少可放下一格（避免无材料时误触发挥手）。 */
    public static boolean canPlaceAny(final Level level, final BlockPos centerPos, final Player player) {
        final List<Target> targets = collectTargets(level.getBlockState(centerPos));
        if (targets.isEmpty()) {
            return false;
        }
        final Inventory inventory = player.getInventory();
        for (final Target target : targets) {
            if (target.offset.equals(BlockPos.ZERO)) {
                continue;
            }
            final BlockPos pos = centerPos.offset(target.offset);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
                continue;
            }
            final BlockState actual = level.getBlockState(pos);
            if (target.matcher.test(actual) || !isPlaceableInto(actual)) {
                continue;
            }
            if (hasMaterial(inventory, target.targetState)) {
                return true;
            }
        }
        return false;
    }

    /** 从玩家物品栏按层自下而上尝试补全多方块结构，返回本次实际放置的方块数。 */
    public static int buildFromInventory(final Level level, final BlockPos centerPos, final Player player) {
        if (level.isClientSide) {
            return 0;
        }
        final List<Target> targets = collectTargets(level.getBlockState(centerPos));
        if (targets.isEmpty()) {
            return 0;
        }
        targets.sort(Comparator.comparingInt(t -> t.offset.getY()));
        final Inventory inventory = player.getInventory();
        int placed = 0;
        for (final Target target : targets) {
            if (target.offset.equals(BlockPos.ZERO)) {
                continue;
            }
            final BlockPos pos = centerPos.offset(target.offset);
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
                continue;
            }
            final BlockState actual = level.getBlockState(pos);
            if (target.matcher.test(actual) || !isPlaceableInto(actual)) {
                continue;
            }
            // 受重力的埋核虚无沙下方若无实心支撑则暂不放置，避免悬空坠落导致核心弹出。
            if (target.targetState.getBlock() instanceof VoidSandBlock) {
                final BlockState below = level.getBlockState(pos.below());
                if (below.isAir() || below.canBeReplaced()) {
                    continue;
                }
            }
            final ItemStack consumed = takeMaterial(inventory, target.targetState);
            if (consumed.isEmpty()) {
                continue;
            }
            level.setBlock(pos, target.targetState, Block.UPDATE_ALL);
            if (consumed.getItem() instanceof BlockItem) {
                BlockItem.updateCustomBlockEntityTag(level, player, pos, consumed);
            }
            target.targetState.getBlock().setPlacedBy(level, pos, target.targetState, player, consumed);
            placed++;
        }
        if (placed > 0) {
            inventory.setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        return placed;
    }

    private static boolean isPlaceableInto(final BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static List<Target> collectTargets(final BlockState controllerState) {
        final List<Target> list = new ArrayList<>();
        if (controllerState.is(DemoRegistry.SOURCE_TABLE.get())) {
            for (final SourceRitualArrayMultiblock.Entry e : SourceRitualArrayMultiblock.entries()) {
                list.add(new Target(new BlockPos(e.dx(), e.dy(), e.dz()), e.previewState().get(), e.matcher()));
            }
        } else if (controllerState.is(DemoRegistry.DEMO_BLOCK.get())) {
            for (final VoidRitualArrayMultiblock.Entry e : VoidRitualArrayMultiblock.entries()) {
                list.add(new Target(new BlockPos(e.dx(), e.dy(), e.dz()), e.previewState().get(), e.matcher()));
            }
        } else if (controllerState.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())) {
            for (final VoidSacrificeCircleMultiblock.Entry e : VoidSacrificeCircleMultiblock.entries()) {
                list.add(new Target(new BlockPos(e.dx(), e.dy(), e.dz()), e.previewState().get(), e.matcher()));
            }
        } else if (controllerState.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())) {
            for (final ConstructAssemblyArray.Part p : ConstructAssemblyArray.parts()) {
                list.add(new Target(p.offset(), p.state(), current -> ConstructAssemblyArray.matchesPart(p, current)));
            }
        }
        return list;
    }

    private static boolean needsEmbeddedVoidSand(final BlockState state) {
        return state.is(TheKerllos.VOID_SAND.get()) && Boolean.TRUE.equals(state.getValue(VoidSandBlock.HAS_CORE));
    }

    private static boolean isEmbeddedVoidSandStack(final ItemStack stack) {
        if (!stack.is(TheKerllos.VOID_SAND_ITEM.get())) {
            return false;
        }
        final CompoundTag blockStateTag = stack.getTagElement("BlockStateTag");
        return blockStateTag != null && "true".equals(blockStateTag.getString("has_core"));
    }

    private static boolean hasMaterial(final Inventory inventory, final BlockState state) {
        if (needsEmbeddedVoidSand(state)) {
            if (findSlot(inventory, MultiblockAutoBuilder::isEmbeddedVoidSandStack) >= 0) {
                return true;
            }
            return findSlot(inventory, s -> s.is(TheKerllos.VOID_SAND_ITEM.get()) && !isEmbeddedVoidSandStack(s)) >= 0
                    && findSlot(inventory, s -> s.is(TheKerllos.VOID_REACTION_CORE.get())) >= 0;
        }
        final Item item = state.getBlock().asItem();
        return item != net.minecraft.world.item.Items.AIR && findSlot(inventory, s -> s.is(item)) >= 0;
    }

    private static ItemStack takeMaterial(final Inventory inventory, final BlockState state) {
        if (needsEmbeddedVoidSand(state)) {
            final int embeddedSlot = findSlot(inventory, MultiblockAutoBuilder::isEmbeddedVoidSandStack);
            if (embeddedSlot >= 0) {
                return extractOne(inventory, embeddedSlot);
            }
            final int sandSlot = findSlot(inventory,
                    s -> s.is(TheKerllos.VOID_SAND_ITEM.get()) && !isEmbeddedVoidSandStack(s));
            final int coreSlot = findSlot(inventory, s -> s.is(TheKerllos.VOID_REACTION_CORE.get()));
            if (sandSlot >= 0 && coreSlot >= 0) {
                final ItemStack sand = extractOne(inventory, sandSlot);
                extractOne(inventory, coreSlot);
                return sand;
            }
            return ItemStack.EMPTY;
        }
        final Item item = state.getBlock().asItem();
        if (item == net.minecraft.world.item.Items.AIR) {
            return ItemStack.EMPTY;
        }
        final int slot = findSlot(inventory, s -> s.is(item));
        return slot >= 0 ? extractOne(inventory, slot) : ItemStack.EMPTY;
    }

    /** 索引 0..35 为主背包与快捷栏，36 为副手。 */
    private static int findSlot(final Inventory inventory, final Predicate<ItemStack> predicate) {
        for (int i = 0; i < inventory.items.size(); i++) {
            final ItemStack stack = inventory.items.get(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                return i;
            }
        }
        for (int i = 0; i < inventory.offhand.size(); i++) {
            final ItemStack stack = inventory.offhand.get(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                return inventory.items.size() + i;
            }
        }
        return -1;
    }

    private static ItemStack extractOne(final Inventory inventory, final int index) {
        final ItemStack stack = index < inventory.items.size()
                ? inventory.items.get(index)
                : inventory.offhand.get(index - inventory.items.size());
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        final ItemStack single = stack.copyWithCount(1);
        stack.shrink(1);
        return single;
    }
}
