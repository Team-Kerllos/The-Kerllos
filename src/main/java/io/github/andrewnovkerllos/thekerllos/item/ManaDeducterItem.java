// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 测试用魔力扣除器：右键从玩家的四项魔力值各扣 1 点，用于验证自然恢复。
 * 贴图暂时借用原版剪刀的模型。
 */
public class ManaDeducterItem extends Item {
    public ManaDeducterItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            final boolean changed = ManaRecovery.deductOne(serverPlayer);
            serverPlayer.sendSystemMessage(Component.literal(changed
                    ? "已扣除 1 点魔力（四项各 1 点）"
                    : "四项魔力值都已到最低，无法继续扣除"));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
