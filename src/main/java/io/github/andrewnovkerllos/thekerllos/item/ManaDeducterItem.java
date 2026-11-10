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
 * 测试用魔力扣除器：普通右键从四项魔力值各扣 10 点（够看出 HUD 差值区），
 * 潜行右键各扣 1 点（用于验证每秒 1 点的自然恢复）。贴图暂时借用原版剪刀的模型。
 */
public class ManaDeducterItem extends Item {
    /** Enough to leave a visible pale gap in the HUD for a few seconds. */
    private static final int NORMAL_DEDUCT = 10;
    /** Matches one second of natural recovery, for testing that path. */
    private static final int SNEAK_DEDUCT = 1;

    public ManaDeducterItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            final int amount = serverPlayer.isShiftKeyDown() ? SNEAK_DEDUCT : NORMAL_DEDUCT;
            int deducted = 0;
            for (int i = 0; i < amount; i++) {
                if (!ManaRecovery.deductOne(serverPlayer)) {
                    break;
                }
                deducted++;
            }
            serverPlayer.sendSystemMessage(Component.literal(deducted > 0
                    ? "已扣除 " + deducted + " 点魔力（四项各 " + deducted + " 点）"
                    : "四项魔力值都已到最低，无法继续扣除"));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
