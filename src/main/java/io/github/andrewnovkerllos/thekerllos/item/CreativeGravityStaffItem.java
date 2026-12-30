// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 创造模式用的多方块搭建、储罐补满与武器冷却重置工具。 */
public final class CreativeGravityStaffItem extends GlintingItem {
    public CreativeGravityStaffItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
    }

    // 首次使用时注册表已就绪。按武器种类清除，即使武器已投出或移出背包也能重置。
    private static final class Weapons {
        private static final List<Item> ITEMS = ForgeRegistries.ITEMS.getValues().stream()
                .filter(item -> item instanceof SwordItem || item instanceof TridentItem
                        || item instanceof ProjectileWeaponItem || item instanceof AxeItem
                        || item instanceof HeartOfAncientPlantsItem || item instanceof UsurperItem
                        || item instanceof DisorderStarItem)
                .toList();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isCreative() || !player.isAlive() || !stack.is(this)) return InteractionResultHolder.fail(stack);
        if (player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            var cooldowns = player.getCooldowns();
            for (Item weapon : Weapons.ITEMS) {
                if (cooldowns.isOnCooldown(weapon)) cooldowns.removeCooldown(weapon);
            }
            TidalOathItem.setCooldownEnd(player, 0);
            WindPerchBowItem.setCooldownEnd(player, 0);
            FateCrossbowItem.setCooldownEnd(player, 0);
            UsurperItem.setCooldownEnd(player, 0);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null || context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        if (level.getBlockEntity(pos) instanceof ConstructionTankBlock.Tank tank) {
            if (!player.isCreative()) return InteractionResult.FAIL;
            if (!level.isClientSide) tank.refill();
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.getBlockEntity(pos) instanceof io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity core) {
            if (!player.isCreative()) return InteractionResult.FAIL;
            if (!level.isClientSide) core.refill();
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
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
                && !state.is(TheKerllos.VOID_SACRIFICE_ALTAR.get())
                && !state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())) {
            return InteractionResult.PASS;
        }
        if (!player.isCreative()) {
            return InteractionResult.FAIL;
        }
        if (state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get())) {
            if (level.isClientSide) {
                return ConstructAssemblyArray.canBuildInWorld(level, pos)
                        ? InteractionResult.sidedSuccess(true) : InteractionResult.CONSUME;
            }
            final ConstructAssemblyArray.BuildResult result = ConstructAssemblyArray.buildInWorld(level, pos);
            if (!result.success()) {
                player.displayClientMessage(result.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0f, 0.9f);
            return InteractionResult.sidedSuccess(false);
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
        tooltip.add(Component.translatable("item.thekerllos.creative_gravity_staff.reset")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.thekerllos.creative_gravity_staff.build")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.thekerllos.creative_gravity_staff.fill")
                .withStyle(ChatFormatting.GRAY));
    }
}
