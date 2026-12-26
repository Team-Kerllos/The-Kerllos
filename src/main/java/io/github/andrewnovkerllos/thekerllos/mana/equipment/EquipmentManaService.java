// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingProfile;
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

    /** 服务端与悬浮窗共用同一组参数，避免客户端猜测天赋和服主配置。 */
    public record CostRules(double multiplier, ManaTalent talent, double affinity, double maximum, int half) {
        public int cost(ItemStack stack, ManaCost base) {
            if (multiplier <= 0 || base.baseAmount() <= 0) return 0;
            double amount = base.baseAmount() * multiplier;
            if (talent != ManaTalent.NONE && talent == ManaTalent.byAttribute(base.attribute())) {
                amount *= Math.max(0, 1 - affinity);
            }
            amount *= EquipmentManaScaling.costMultiplier(stack, base.attribute(), maximum, half);
            amount *= EtchingProfile.of(stack).manaCostMultiplier();
            return Math.max(1, (int) Math.floor(amount));
        }
    }

    public static CostRules rulesFor(@Nullable Player player) {
        boolean free = !TheKerllosConfig.EQUIPMENT_MANA_COST_ENABLED.get();
        return new CostRules(free ? 0 : TheKerllosConfig.EQUIPMENT_MANA_COST_MULTIPLIER.get(),
                player instanceof ServerPlayer server ? ManaTalent.byId(ManaReforge.getTalent(server)) : ManaTalent.NONE,
                TheKerllosConfig.TALENT_AFFINITY_DISCOUNT.get(), TheKerllosConfig.ITEM_MANA_COST_MAX_DISCOUNT.get(),
                TheKerllosConfig.ITEM_MANA_COST_HALF_SATURATION.get());
    }

    public static int computeEffectiveCost(@Nullable Player player, ItemStack stack, ManaCost baseCost) {
        return rulesFor(player).cost(stack, baseCost);
    }

    public static boolean canPay(int available, int required, int floor) {
        return required <= 0 || (long) available - required >= Math.max(0, floor);
    }

    /** 只读检查玩家当前魔力是否足够支付本次技能，绝不修改玩家或物品 NBT。 */
    public static boolean canAfford(final Player player, final ItemStack stack, final ManaCost baseCost) {
        if (!CastStats.of(stack).canPayLife(player)) return false;
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            return true;
        }
        final int available = Math.max(0,
                ManaStorage.get(ManaStorage.peekPlayerTag(player), baseCost.attribute()));
        return canPay(available, required, ManaStorage.playerMin());
    }

    /** 若玩家魔力不足，发送动作栏提示并播放柔和低音（用于蓄力起手预检失败）。 */
    public static void notifyIfInsufficient(final Player player, final ItemStack stack, final ManaCost baseCost) {
        if (!CastStats.of(stack).canPayLife(player)) {
            notifyFailure(player,"message.thekerllos.etching.health");
            return;
        }
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            return;
        }
        final int available = Math.max(0,
                ManaStorage.get(ManaStorage.peekPlayerTag(player), baseCost.attribute()));
        if (!canPay(available, required, ManaStorage.playerMin())) {
            notifyInsufficient(player, baseCost.attribute(), required);
        }
    }

    /**
     * 原子化校验并扣除玩家对应属性的魔力。
     *
     * @return true 表示消耗成功（含配置免耗），false 表示魔力不足并已向施法者反馈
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
        CastStats stats=CastStats.of(stack);
        if(!stats.canPayLife(player)){
            if(notifyOnFailure)notifyFailure(player,"message.thekerllos.etching.health");
            return false;
        }
        final int required = computeEffectiveCost(player, stack, baseCost);
        if (required <= 0) {
            stats.paid(player,stack,baseCost.attribute(),0);
            return true;
        }
        final ManaAttribute attribute = baseCost.attribute();
        final int available = Math.max(0, ManaStorage.get(ManaStorage.peekPlayerTag(player), attribute));
        if (!canPay(available, required, ManaStorage.playerMin())) {
            if (notifyOnFailure) {
                notifyInsufficient(player, attribute, required);
            }
            return false;
        }
        ManaStorage.set(ManaStorage.playerTag(player), attribute, available - required);
        stats.paid(player,stack,attribute,required);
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
