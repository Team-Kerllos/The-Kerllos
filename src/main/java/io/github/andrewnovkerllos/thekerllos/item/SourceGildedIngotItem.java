// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public final class SourceGildedIngotItem extends Item {
    private static final String PROGRESS = "thekerllos:tempering";
    public static final int HALF_DAY = 12000;

    public SourceGildedIngotItem() {
        super(new Properties());
    }

    public static ItemStack infused(Item item) {
        return ManaConservation.assemble(new ItemStack(item),
                SourceEnrichmentBasinBlockEntity.CAPACITY, 0, List.of());
    }

    /** 仅用于标准样品，实际转化保留原料的魔力余额。 */
    public static ItemStack sample(Item item) {
        var result = infused(item);
        return result.isEmpty() ? new ItemStack(item) : result;
    }

    private static int[] progress(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null && tag.get(PROGRESS) instanceof IntArrayTag data && data.size() == 2
                ? data.getAsIntArray() : null;
    }

    public static int percent(ItemStack stack, boolean sun) {
        int[] ticks = progress(stack);
        return ticks == null ? 0 : Math.max(0, Math.min(HALF_DAY, ticks[sun ? 0 : 1])) / (HALF_DAY / 100);
    }

    /** 基座只持有一件，原位更新独立的日月计数，避免每刻新建 NBT。 */
    public static void absorb(ItemStack stack, boolean sun, int elapsed) {
        if (elapsed <= 0) return;
        int[] ticks = progress(stack);
        if (ticks == null) {
            ticks = new int[2];
            stack.getOrCreateTag().putIntArray(PROGRESS, ticks);
        }
        int slot = sun ? 0 : 1;
        ticks[slot] = Math.min(HALF_DAY, Math.max(0, ticks[slot]) + Math.min(HALF_DAY, elapsed));
    }

    public static ItemStack finish(ItemStack stack) {
        var result = new ItemStack(TheKerllos.CONFLUENCE_INGOT.get());
        if (stack.hasTag()) result.setTag(stack.getTag().copy());
        result.removeTagKey(PROGRESS);
        return result;
    }

    public static float modelStage(ItemStack stack) {
        if (percent(stack, true) == 100) return 0.5F;
        return percent(stack, false) == 100 ? 1F : 0F;
    }

    public static Component progressLine(ItemStack stack) {
        return Component.translatable("tooltip.thekerllos.tempering.sun", percent(stack, true))
                .withStyle(s -> s.withColor(0xFCE49E))
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("tooltip.thekerllos.tempering.moon", percent(stack, false))
                        .withStyle(s -> s.withColor(0xA6B7FF)));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(progressLine(stack));
        lines.add(Component.translatable("tooltip.thekerllos.tempering.hint")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
