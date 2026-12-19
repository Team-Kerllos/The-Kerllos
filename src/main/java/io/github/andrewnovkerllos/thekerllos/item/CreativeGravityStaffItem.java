// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 创造模式用的多方块搭建与储罐补满工具。 */
public final class CreativeGravityStaffItem extends GlintingItem {
    public CreativeGravityStaffItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null || context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        if (level.getBlockEntity(pos) instanceof VoidManaTankBlockEntity tank) {
            if (!player.isCreative()) {
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                final FluidStack existing = tank.getFluid();
                final int missing = VoidManaTankBlockEntity.CAPACITY - existing.getAmount();
                if (missing > 0) {
                    final FluidStack refill = existing.isEmpty()
                            ? new FluidStack(ManaFluids.VOID.source.get(), missing)
                            : new FluidStack(existing, missing);
                    tank.fill(refill, FluidAction.EXECUTE);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        final var state = level.getBlockState(pos);
        if (!state.is(DemoRegistry.DEMO_BLOCK.get()) && !state.is(DemoRegistry.SOURCE_TABLE.get())
                && !state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())) {
            return InteractionResult.PASS;
        }
        if (!player.isCreative()) {
            return InteractionResult.FAIL;
        }
        if (state.is(DemoRegistry.DEMO_BLOCK.get())) {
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
        if (state.is(DemoRegistry.SOURCE_TABLE.get())) {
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
        if (state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())) {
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
        tooltip.add(Component.translatable("item.thekerllos.creative_gravity_staff.build")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.thekerllos.creative_gravity_staff.fill")
                .withStyle(ChatFormatting.GRAY));
    }
}
