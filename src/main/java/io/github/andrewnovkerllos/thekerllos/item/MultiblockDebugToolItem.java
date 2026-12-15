// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 多方块调试工具：潜行右键多方块主控方块（本源仪式台、虚无仪式台、虚无献祭台），
 * 在任何游戏模式下均无视背包材料原地搭建对应多方块结构；全部三套多方块搭建前均严格校验可用空间，
 * 不破坏世界内已有方块。
 */
public class MultiblockDebugToolItem extends Item {
    public MultiblockDebugToolItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        if (level.getBlockState(pos).is(DemoRegistry.DEMO_BLOCK.get())) {
            if (level.isClientSide) {
                return VoidRitualArrayMultiblock.canBuildInWorld(level, pos)
                        ? InteractionResult.sidedSuccess(true) : InteractionResult.CONSUME;
            }
            final VoidRitualArrayMultiblock.BuildResult result = VoidRitualArrayMultiblock.buildInWorld(level, pos);
            if (!result.success()) {
                player.displayClientMessage(result.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0f, 0.9f);
            return InteractionResult.sidedSuccess(false);
        }
        if (level.getBlockState(pos).is(DemoRegistry.SOURCE_TABLE.get())) {
            if (level.isClientSide) {
                return SourceRitualArrayMultiblock.canBuildInWorld(level, pos)
                        ? InteractionResult.sidedSuccess(true) : InteractionResult.CONSUME;
            }
            final SourceRitualArrayMultiblock.BuildResult result = SourceRitualArrayMultiblock.buildInWorld(level, pos);
            if (!result.success()) {
                player.displayClientMessage(result.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0f, 0.9f);
            return InteractionResult.sidedSuccess(false);
        }
        if (level.getBlockState(pos).is(TheKerllos.VOID_SACRIFICE_ALTAR.get())) {
            if (level.isClientSide) {
                return VoidSacrificeCircleMultiblock.canBuildInWorld(level, pos)
                        ? InteractionResult.sidedSuccess(true) : InteractionResult.CONSUME;
            }
            final VoidSacrificeCircleMultiblock.BuildResult result =
                    VoidSacrificeCircleMultiblock.buildInWorld(level, pos);
            if (!result.success()) {
                player.displayClientMessage(result.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0f, 0.9f);
            return InteractionResult.sidedSuccess(false);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("item.thekerllos.multiblock_debug_tool.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
