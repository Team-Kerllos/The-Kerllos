// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 荧红悬浊液炼药锅：由装着水的原版炼药锅在水中转化而来，保持原有水位。
 * 空桶右键舀出一桶荧红悬浊液并留下空炼药锅。
 */
public class RedglowSuspensionCauldronBlock extends LayeredCauldronBlock {
    public RedglowSuspensionCauldronBlock(final BlockBehaviour.Properties properties) {
        // 不接收雨雪（谓词恒 false），也没有原版炼药锅的交互表。
        super(properties, precipitation -> false, java.util.Map.of());
    }

    @Override
    public boolean isFull(final BlockState state) {
        return state.getValue(LEVEL) >= 3;
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand,
                                 final BlockHitResult hit) {
        final ItemStack stack = player.getItemInHand(hand);
        if (stack.is(Items.BUCKET)) {
            if (!level.isClientSide) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                final ItemStack bucket = new ItemStack(TheKerllos.REDGLOW_SUSPENSION_BUCKET.get());
                if (!player.getInventory().add(bucket)) {
                    player.drop(bucket, false);
                }
                level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
