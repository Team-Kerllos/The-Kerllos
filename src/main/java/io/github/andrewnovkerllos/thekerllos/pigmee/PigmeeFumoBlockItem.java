// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 可穿戴于头盔槽的猪咪方块物品。
 */
public class PigmeeFumoBlockItem extends BlockItem implements Equipable {
    private final String tooltipKey;

    public PigmeeFumoBlockItem(final Block block, final Properties properties, final String tooltipKey) {
        super(block, properties);
        this.tooltipKey = tooltipKey;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable(this.tooltipKey + ".1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(this.tooltipKey + ".2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(this.tooltipKey + ".3").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(this.tooltipKey + ".4").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable(this.tooltipKey + ".source").withStyle(ChatFormatting.DARK_GRAY));
    }
}
