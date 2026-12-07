// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 虚无沙物品形态：若携带 {@code BlockStateTag.has_core=true}，显示「埋有虚无反应核心的虚无沙」。
 */
public class VoidSandBlockItem extends BlockItem {
    public VoidSandBlockItem(final Block block, final Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(final ItemStack stack) {
        if (hasEmbeddedCore(stack)) {
            return Component.translatable("block.thekerllos.void_sand.with_core");
        }
        return super.getName(stack);
    }

    public static boolean hasEmbeddedCore(final ItemStack stack) {
        final CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("BlockStateTag", Tag.TAG_COMPOUND)) {
            return false;
        }
        final CompoundTag blockStateTag = tag.getCompound("BlockStateTag");
        if (blockStateTag.contains("has_core", Tag.TAG_STRING)) {
            return "true".equalsIgnoreCase(blockStateTag.getString("has_core"));
        }
        return blockStateTag.contains("has_core", Tag.TAG_ANY_NUMERIC) && blockStateTag.getBoolean("has_core");
    }

    /** 构造携带 {@code BlockStateTag.has_core=true} 的虚无沙物品，用于 Jade 图标与 JEI 材料展示。 */
    public static ItemStack createEmbeddedCoreStack(final int count) {
        final ItemStack stack = new ItemStack(
                io.github.andrewnovkerllos.thekerllos.TheKerllos.VOID_SAND_ITEM.get(), count);
        final CompoundTag blockStateTag = new CompoundTag();
        blockStateTag.putString("has_core", "true");
        stack.getOrCreateTag().put("BlockStateTag", blockStateTag);
        return stack;
    }
}
