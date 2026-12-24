// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 营火摄魂：仅允许在灵魂营火（{@link Blocks#SOUL_CAMPFIRE}）上烘烤铁锭产出魂焰锭。
 * 不注册原版 campfire_cooking 配方，以免普通营火误烧并避免混入原版营火 JEI 分类。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class SoulCampfireCooking {
    /** 对齐原版营火烘烤时长：600 刻（30 秒）。 */
    public static final int COOK_TIME = 600;

    private static final Field COOKING_PROGRESS =
            ObfuscationReflectionHelper.findField(CampfireBlockEntity.class, "f_59043_");
    private static final Field COOKING_TIME =
            ObfuscationReflectionHelper.findField(CampfireBlockEntity.class, "f_59044_");

    private SoulCampfireCooking() {
    }

    @SubscribeEvent
    public static void onRightClickSoulCampfire(final PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY
                || event.getEntity().isSpectator()) {
            return;
        }
        final Level level = event.getLevel();
        final BlockPos pos = event.getPos();
        final BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.SOUL_CAMPFIRE) || event.getEntity().isShiftKeyDown()) {
            return;
        }
        final ItemStack stack = event.getItemStack();
        if (!stack.is(Items.IRON_INGOT)) {
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) {
            return;
        }
        if (!hasEmptySlot(campfire)) {
            return;
        }
        if (!level.isClientSide) {
            final ItemStack toPlace = event.getEntity().getAbilities().instabuild ? stack.copy() : stack;
            if (!campfire.placeFood(event.getEntity(), toPlace, COOK_TIME)) {
                return;
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.75F, 0.9F);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    /**
     * 由 {@code CampfireBlockEntityMixin} 在服务端 {@code cookTick} 开头调用：
     * 普通进度刻交由原版单次 {@code +1} 推进（精确 600 刻 / 30 秒）；
     * 本刻推进后将达到或超过总时长时在此抢先结算为魂焰锭，避免原版因无营火配方而吐回原始铁锭；
     * 若因产物魔力超上限被拦截，则将进度回退至 {@code total - 2}，确保原版随后 {@code +1} 后仍停在 {@code total - 1} 不误弹。
     */
    public static void beforeCookTick(final Level level, final BlockPos pos, final BlockState state,
                                      final CampfireBlockEntity campfire) {
        if (level.isClientSide || !state.is(Blocks.SOUL_CAMPFIRE) || !state.getValue(CampfireBlock.LIT)) {
            return;
        }
        final int[] progress;
        final int[] total;
        try {
            progress = (int[]) COOKING_PROGRESS.get(campfire);
            total = (int[]) COOKING_TIME.get(campfire);
        } catch (final IllegalAccessException ex) {
            throw new IllegalStateException("Cannot access CampfireBlockEntity cooking arrays", ex);
        }
        boolean changed = false;
        final var items = campfire.getItems();
        for (int i = 0; i < items.size(); i++) {
            final ItemStack stack = items.get(i);
            if (stack.isEmpty() || !stack.is(Items.IRON_INGOT)) {
                continue;
            }
            if (total[i] <= 0) {
                total[i] = COOK_TIME;
            }
            if (progress[i] + 1 >= total[i]) {
                final ItemStack product = ManaConservation.assemble(
                        new ItemStack(TheKerllos.SOUL_FLAME_INGOT.get()), 0, 0, List.of(stack));
                if (product.isEmpty()) {
                    progress[i] = Math.max(0, total[i] - 2);
                    continue;
                }
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, product);
                items.set(i, ItemStack.EMPTY);
                progress[i] = 0;
                total[i] = 0;
                level.playSound(null, pos, SoundEvents.SOUL_ESCAPE, SoundSource.BLOCKS, 0.85F, 1.0F);
                changed = true;
            }
        }
        if (changed) {
            campfire.setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private static boolean hasEmptySlot(final CampfireBlockEntity campfire) {
        for (final ItemStack stack : campfire.getItems()) {
            if (stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
