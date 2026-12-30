// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 木棍翅膀：右键已放置的普通猪咪为其装上翅膀，转化为装着木棍翅膀的猪咪。
 */
public final class WoodenPigmeeWingsItem extends Item {
    public WoodenPigmeeWingsItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        final Player player = context.getPlayer();
        final BlockState state = level.getBlockState(pos);
        if (player == null
                || !player.mayBuild()
                || !state.is(PigmeeRegistry.PIGMEE_FUMO.get())
                || !(level.getBlockEntity(pos) instanceof PigmeeFumoBlockEntity oldFumo)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        final Component customName = oldFumo.getCustomName();
        final boolean wasSpinning = oldFumo.isSpinning();
        final BlockState wingedState = PigmeeRegistry.WINGED_PIGMEE_FUMO.get().defaultBlockState()
                .setValue(PigmeeFumoBlock.FACING, state.getValue(PigmeeFumoBlock.FACING))
                .setValue(PigmeeFumoBlock.WATERLOGGED, state.getValue(PigmeeFumoBlock.WATERLOGGED));
        if (!level.setBlock(pos, wingedState, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(pos) instanceof PigmeeFumoBlockEntity newFumo) {
            newFumo.setCustomName(customName);
            newFumo.setSpinning(wasSpinning);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_ELYTRA, SoundSource.BLOCKS, 0.8f, 0.7f);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.thekerllos.wooden_pigmee_wings").withStyle(ChatFormatting.GRAY));
    }
}
