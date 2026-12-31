// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.item.SourceBuildingItem;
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
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * 引力法杖多方块自动搭建器：有建造权限时从玩家物品栏消耗对应方块搭建任意多方块结构；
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
        if (!player.mayBuild() || player.isSpectator()) return false;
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
            if (canPlace(level, pos, player, target) && materials(inventory, target.targetState) != null) {
                return true;
            }
        }
        return false;
    }

    /** 从玩家物品栏按层自下而上尝试补全多方块结构，返回本次实际放置的方块数。 */
    public static int buildFromInventory(final Level level, final BlockPos centerPos, final Player player) {
        return buildFromInventory(level, centerPos, player, (pos, state) -> level.setBlock(pos, state, Block.UPDATE_ALL));
    }

    static int buildFromInventory(Level level, BlockPos centerPos, Player player, BiPredicate<BlockPos, BlockState> write) {
        if (level.isClientSide || !player.mayBuild() || player.isSpectator()) {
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
            if (!canPlace(level, pos, player, target)) continue;
            final Materials selected = materials(inventory, target.targetState);
            if (selected == null || !write.test(pos, target.targetState)
                    || !level.getBlockState(pos).is(target.targetState.getBlock())) continue;
            final ItemStack consumed = selected.consume();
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

    private static boolean canPlace(Level level, BlockPos pos, Player player, Target target) {
        if (!BuildPlacement.accessible(level, pos) || !level.mayInteract(player, pos)) return false;
        BlockState actual = level.getBlockState(pos);
        if (target.matcher.test(actual) || !(actual.isAir() || actual.canBeReplaced())) return false;
        if (target.targetState.getBlock() instanceof VoidSandBlock) {
            BlockState below = level.getBlockState(pos.below());
            if (below.isAir() || below.canBeReplaced()) return false;
        }
        return BuildPlacement.clear(level, pos, target.targetState);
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

    private record Materials(ItemStack block, ItemStack core) {
        ItemStack consume() {
            if (!core.isEmpty()) core.shrink(1);
            return block.split(1);
        }
    }

    @Nullable
    private static Materials materials(Inventory inventory, BlockState state) {
        if (needsEmbeddedVoidSand(state)) {
            ItemStack embedded = find(inventory, MultiblockAutoBuilder::isEmbeddedVoidSandStack);
            if (!embedded.isEmpty()) return new Materials(embedded, ItemStack.EMPTY);
            ItemStack sand = find(inventory, s -> s.is(TheKerllos.VOID_SAND_ITEM.get()));
            ItemStack core = find(inventory, s -> s.is(TheKerllos.VOID_REACTION_CORE.get()));
            return sand.isEmpty() || core.isEmpty() ? null : new Materials(sand, core);
        }
        Item item = state.getBlock().asItem();
        ItemStack block = find(inventory, s -> s.is(item) && SourceBuildingItem.canPlaceBalance(s));
        return block.isEmpty() ? null : new Materials(block, ItemStack.EMPTY);
    }

    private static ItemStack find(Inventory inventory, Predicate<ItemStack> predicate) {
        for (ItemStack stack : inventory.items) {
            if (!stack.isEmpty() && predicate.test(stack)) return stack;
        }
        for (ItemStack stack : inventory.offhand) {
            if (!stack.isEmpty() && predicate.test(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }
}
