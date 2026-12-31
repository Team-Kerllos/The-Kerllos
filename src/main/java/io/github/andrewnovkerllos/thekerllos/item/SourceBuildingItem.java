// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** 普通建筑没有方块实体，挖回时只能还原单件固有本源。 */
public final class SourceBuildingItem extends BlockItem {
    public SourceBuildingItem(Block block) {
        super(block, new Properties());
    }

    public static boolean canPlaceBalance(ItemStack stack) {
        if (!(stack.getItem() instanceof SourceBuildingItem)) return true;
        var tag = ManaStorage.peekItemTag(stack);
        if (tag.isEmpty()) return true;
        int expected = SourceCarrier.inherentSource(stack.getItem());
        return ManaStorage.get(tag, ManaAttribute.MANA1) == expected && ManaStorage.total(tag) == expected;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (canPlaceBalance(context.getItemInHand())) return super.place(context);
        var player = context.getPlayer();
        if (player != null && !context.getLevel().isClientSide) {
            player.displayClientMessage(Component.translatable("message.thekerllos.nonstandard_building_mana"), true);
        }
        return InteractionResult.FAIL;
    }
}
