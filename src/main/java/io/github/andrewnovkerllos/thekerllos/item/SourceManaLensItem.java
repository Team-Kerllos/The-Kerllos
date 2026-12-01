// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.compat.CuriosCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 本源魔力透镜：数据驱动地通过 curios:kerllos 物品标签装进凯尔洛斯饰品槽，
 * 因此本类不需要依赖 Curios 的代码。手持右键可直接穿戴，穿戴后显示魔力读数 HUD。
 */
public class SourceManaLensItem extends Item {
    public SourceManaLensItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            return switch (CuriosCompat.equipInKerllosSlot(serverPlayer, stack)) {
                case EQUIPPED -> {
                    // The equip itself is the feedback; no chat/action bar line on success.
                    if (!serverPlayer.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    yield InteractionResultHolder.consume(stack);
                }
                case SLOT_OCCUPIED -> {
                    serverPlayer.displayClientMessage(
                            Component.translatable("item.thekerllos.source_mana_lens.slot_occupied"), true);
                    yield InteractionResultHolder.fail(stack);
                }
                case NO_CURIOS -> {
                    serverPlayer.displayClientMessage(
                            Component.translatable("item.thekerllos.source_mana_lens.no_curios"), true);
                    yield InteractionResultHolder.fail(stack);
                }
                case FAILED -> {
                    serverPlayer.displayClientMessage(
                            Component.translatable("item.thekerllos.source_mana_lens.failed"), true);
                    yield InteractionResultHolder.fail(stack);
                }
            };
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("item.thekerllos.source_mana_lens.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
