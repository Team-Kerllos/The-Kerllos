// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 装备主动技能的魔力消耗统一结算服务。
 *
 * <p>严格扣除玩家对应属性的当前魔力，不做跨系代偿，且永不消耗物品自身 NBT 中的魔力值。</p>
 */
public final class EquipmentManaService {
    private EquipmentManaService() {
    }

    /**
     * 计算指定玩家使用该物品施放技能的实际魔力消耗（服务端可纳入玩家天赋折扣，客户端展示可传 null）。
     */
    public static int computeEffectiveCost(@Nullable final Player player, final ItemStack stack,
                                           final ManaCost baseCost) {
        if (!TheKerllosConfig.EQUIPMENT_MANA_COST_ENABLED.get() || baseCost.baseAmount() <= 0) {
            return 0;
        }
        if (player != null && player.getAbilities().instabuild) {
            return 0;
        }
        final double globalMultiplier = TheKerllosConfig.EQUIPMENT_MANA_COST_MULTIPLIER.get();
        if (globalMultiplier <= 0.0d) {
            return 0;
        }
        double cost = baseCost.baseAmount() * globalMultiplier;
        if (player instanceof ServerPlayer serverPlayer) {
            final ManaTalent talent = ManaTalent.byId(ManaReforge.getTalent(serverPlayer));
            if (talent != ManaTalent.NONE && talent == ManaTalent.byAttribute(baseCost.attribute())) {
                cost *= Math.max(0.0d, 1.0d - TheKerllosConfig.TALENT_AFFINITY_DISCOUNT.get());
            }
        }
        cost *= EquipmentManaScaling.costMultiplier(stack, baseCost.attribute());
        return Math.max(1, (int) Math.floor(cost));
    }

    /** 只读检查玩家当前魔力是否足够支付本次技能，绝不修改玩家或物品 NBT。 */
    public static boolean canAfford(final Player player, final ItemStack stack, final ManaCost baseCost) {
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            return true;
        }
        final int available = Math.max(0,
                ManaStorage.get(ManaStorage.peekPlayerTag(player), baseCost.attribute()));
        return available >= required;
    }

    /** 若玩家魔力不足，发送动作栏提示并播放柔和低音（用于蓄力起手预检失败）。 */
    public static void notifyIfInsufficient(final Player player, final ItemStack stack, final ManaCost baseCost) {
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            return;
        }
        final int available = Math.max(0,
                ManaStorage.get(ManaStorage.peekPlayerTag(player), baseCost.attribute()));
        if (available < required) {
            notifyInsufficient(player, baseCost.attribute(), required);
        }
    }

    /**
     * 原子化校验并扣除玩家对应属性的魔力。
     *
     * @return true 表示消耗成功（含创造模式/配置免耗），false 表示魔力不足并已向施法者反馈
     */
    public static boolean tryConsume(final Player player, final ItemStack stack, final ManaCost baseCost) {
        return tryConsumeInternal(player, stack, baseCost, true);
    }

    /**
     * 静默原子化校验并扣除玩家对应属性的魔力：魔力不足时仅返回 false，不推送动作栏错误提示。
     * 适用于屑派这类魔力不足时仍可正常食用、仅降级跳过主动特效的道具。
     */
    public static boolean tryConsumeSilent(final Player player, final ItemStack stack, final ManaCost baseCost) {
        return tryConsumeInternal(player, stack, baseCost, false);
    }

    private static boolean tryConsumeInternal(final Player player, final ItemStack stack,
                                              final ManaCost baseCost, final boolean notifyOnFailure) {
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            return true;
        }
        final ManaAttribute attribute = baseCost.attribute();
        final int available = Math.max(0, ManaStorage.get(ManaStorage.peekPlayerTag(player), attribute));
        if (available < required) {
            if (notifyOnFailure) {
                notifyInsufficient(player, attribute, required);
            }
            return false;
        }
        final int floor = ManaStorage.playerMin();
        if (available - required < floor) {
            if (notifyOnFailure) {
                notifyInsufficient(player, attribute, required);
            }
            return false;
        }
        ManaStorage.set(ManaStorage.playerTag(player), attribute, available - required);
        if (player instanceof ServerPlayer serverPlayer) {
            ManaSyncService.sendIfChanged(serverPlayer);
        }
        return true;
    }

    /** 发送一般技能拒绝提示（例如虚无吞噬附近无标记目标）并播放柔和失败音效。 */
    public static void notifyFailure(final Player player, final String translationKey) {
        if (player.level().isClientSide) {
            return;
        }
        player.displayClientMessage(Component.translatable(translationKey), true);
        playFailSound(player);
    }

    private static void notifyInsufficient(final Player player, final ManaAttribute attribute, final int required) {
        if (player.level().isClientSide) {
            return;
        }
        final Component message;
        if (attribute == ManaAttribute.MANA4 && !FourthState.isKnown(player)) {
            message = Component.translatable("message.thekerllos.mana.insufficient_hidden");
        } else {
            message = Component.translatable("message.thekerllos.mana.insufficient",
                    Component.translatable("mana.thekerllos." + attribute.id()), required);
        }
        player.displayClientMessage(message, true);
        playFailSound(player);
    }

    private static void playFailSound(final Player player) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.5F, 0.7F);
    }
}
