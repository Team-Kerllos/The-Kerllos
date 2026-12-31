// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.multiblock;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

public final class ConstructAssemblyArray {
    private ConstructAssemblyArray() {}

    public record Part(BlockPos offset, BlockState state) {}
    public static final List<BlockPos> STANDS = stands();

    private static List<BlockPos> stands() {
        var offsets = new ArrayList<BlockPos>();
        // 西北、西南、东北、东南，每角依次为拐点、横臂、纵臂。
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
            offsets.add(new BlockPos(3*x, 0, 3*z));
            offsets.add(new BlockPos(2*x, 0, 3*z));
            offsets.add(new BlockPos(3*x, 0, 2*z));
        }
        return List.copyOf(offsets);
    }

    private static class Template {
        static final List<Part> PARTS = load();
    }

    public static List<Part> parts() {
        return Template.PARTS;
    }

    public static boolean optional(Part part) {
        return part.offset.getY() == 8 && part.state.is(TheKerllos.CONSTRUCT_ASSEMBLY_PLATFORM.get());
    }

    public static List<ItemStack> ingredients() {
        var counts = new LinkedHashMap<Item, Integer>();
        for (var part : parts()) if (!optional(part)) counts.merge(part.state.getBlock().asItem(), 1, Integer::sum);
        return counts.entrySet().stream().map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
    }

    private static List<Part> load() {
        try (var stream = ConstructAssemblyArray.class.getResourceAsStream(
                "/data/thekerllos/structures/construct_assembly_array.nbt")) {
            var nbt = NbtIo.readCompressed(Objects.requireNonNull(stream));
            var palette = nbt.getList("palette", Tag.TAG_COMPOUND);
            var states = new ArrayList<BlockState>();
            for (int i = 0; i < palette.size(); i++) {
                states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i)));
            }
            var blocks = nbt.getList("blocks", Tag.TAG_COMPOUND);
            var parts = new ArrayList<Part>();
            for (int i = 0; i < blocks.size(); i++) {
                var block = blocks.getCompound(i);
                var state = states.get(block.getInt("state"));
                if (state.isAir()) continue;
                var pos = block.getList("pos", Tag.TAG_INT);
                parts.add(new Part(new BlockPos(pos.getInt(0)-7, pos.getInt(1)-2, pos.getInt(2)-7), state));
            }
            if (parts.size() != 631) throw new IOException("装配阵模板与已确认的结构不符");
            return List.copyOf(parts);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取衍构装配阵", e);
        }
    }

    private static BlockState normalize(BlockState state) {
        if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.SHAPE) == StairsShape.OUTER_LEFT) {
            return state.setValue(StairBlock.SHAPE, StairsShape.OUTER_RIGHT)
                    .setValue(StairBlock.FACING, state.getValue(StairBlock.FACING).getCounterClockWise());
        }
        return state;
    }

    public static boolean allowsPort(Part part) {
        if (part.state.is(TheKerllos.DIORITE_ALLOY_BLOCK.get())) {
            return true;
        }
        int y = part.offset.getY();
        return (y == -2 || y == -1) && part.state.is(TheKerllos.CONSTRUCT_ALLOY_BRICK_STAIRS.get());
    }

    public static boolean matchesPart(Part part, BlockState current) {
        if (allowsPort(part) && current.is(TheKerllos.CONSTRUCT_PORT.get())) {
            return true;
        }
        return current == part.state || normalize(current) == normalize(part.state);
    }

    public static boolean formed(Level level, BlockPos center) {
        if (!level.hasChunksAt(center.offset(-7, -2, -7), center.offset(7, 10, 7))) return false;
        var target = new BlockPos.MutableBlockPos();
        for (var part : parts()) {
            target.setWithOffset(center, part.offset);
            var current = level.getBlockState(target);
            if (optional(part) && current.isAir()) continue;
            if (!matchesPart(part, current)) return false;
        }
        return true;
    }

    /** 创造快速搭建结果：空间越界或存在非匹配已有方块时中止放置，绝不破坏已有方块。 */
    public record BuildResult(boolean success, @Nullable BlockPos blockedPos, @Nullable Component blockingBlock,
                              boolean outOfBounds) {
        public static final BuildResult SUCCESS = new BuildResult(true, null, null, false);

        public static BuildResult outOfBounds(final BlockPos pos) {
            return new BuildResult(false, pos, null, true);
        }

        public static BuildResult blocked(final BlockPos pos, final Component blockName) {
            return new BuildResult(false, pos, blockName, false);
        }

        public Component failureMessage() {
            if (success || blockedPos == null) {
                return Component.empty();
            }
            if (outOfBounds) {
                return Component.translatable("message.thekerllos.construct_assembly_array.out_of_bounds",
                        blockedPos.getX(), blockedPos.getY(), blockedPos.getZ());
            }
            return Component.translatable("message.thekerllos.construct_assembly_array.blocked",
                    blockedPos.getX(), blockedPos.getY(), blockedPos.getZ(),
                    blockingBlock == null ? Component.empty() : blockingBlock);
        }
    }

    public static boolean canBuildInWorld(final Level level, final BlockPos centerPos) {
        for (final Part part : parts()) {
            final BlockPos target = centerPos.offset(part.offset);
            if (!BuildPlacement.accessible(level, target)) {
                return false;
            }
            final BlockState actual = level.getBlockState(target);
            if (!matchesPart(part, actual) && (!actual.isAir() || !BuildPlacement.clear(level, target, part.state))) {
                return false;
            }
        }
        return true;
    }

    public static BuildResult buildInWorld(final Level level, final BlockPos centerPos) {
        if (level.isClientSide) {
            return BuildResult.SUCCESS;
        }
        final List<Part> ordered = new ArrayList<>(parts());
        final BuildPlacement plan = new BuildPlacement();
        ordered.sort(Comparator.comparingInt(p -> p.offset.getY()));
        for (final Part part : ordered) {
            final BlockPos target = centerPos.offset(part.offset);
            if (!BuildPlacement.accessible(level, target)) {
                return BuildResult.outOfBounds(target);
            }
            final BlockState actual = level.getBlockState(target);
            if (matchesPart(part, actual)) {
                continue;
            }
            if (!actual.isAir() || !BuildPlacement.clear(level, target, part.state)) {
                return BuildResult.blocked(target, actual.isAir()
                        ? Component.translatable("message.thekerllos.build_entity") : actual.getBlock().getName());
            }
            plan.add(target, actual, part.state);
        }
        final BlockPos failed = plan.commit(level);
        return failed == null ? BuildResult.SUCCESS : BuildResult.blocked(failed,
                Component.translatable("message.thekerllos.build_failed"));
    }
}
