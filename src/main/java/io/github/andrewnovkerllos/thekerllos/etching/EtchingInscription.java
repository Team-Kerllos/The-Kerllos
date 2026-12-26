// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 蚀刻刻印定义（通用池基础数据结构）。
 *
 * <p>极性分为三类：</p>
 * <ul>
 *     <li>{@link Polarity#POSITIVE}：正面刻印，GUI 显示金色 {@code +} 图标</li>
 *     <li>{@link Polarity#NEGATIVE}：负面刻印，GUI 显示银色 {@code -} 图标</li>
 *     <li>{@link Polarity#TRADEOFF}：正负交换刻印，GUI 显示淡蓝色 {@code %} 图标</li>
 * </ul>
 */
public record EtchingInscription(
        String id,
        Polarity polarity,
        double attackDamagePct,
        double attackSpeedPct,
        double manaCostPct,
        double durabilitySaveChance,
        double damageTakenPct,
        double executeBonusPct,
        double firstStrikeBonusPct,
        double lastStandBonusPct,
        double highHpPenaltyPct,
        double killManaRestorePct) {

    public enum Polarity {
        POSITIVE("positive", ChatFormatting.GOLD, 0xF8CE79),
        NEGATIVE("negative", ChatFormatting.GRAY, 0xC6CAD8),
        TRADEOFF("tradeoff", ChatFormatting.AQUA, 0x7AD7FF);

        public final String key;
        public final ChatFormatting chatColor;
        public final int rgb;

        Polarity(final String key, final ChatFormatting chatColor, final int rgb) {
            this.key = key;
            this.chatColor = chatColor;
            this.rgb = rgb;
        }

        public MutableComponent label() {
            return Component.translatable("gui.thekerllos.etching_table.polarity." + key).withStyle(chatColor);
        }
    }

    public MutableComponent displayName() {
        var entry = InscriptionPool.get(id);
        var name = entry == null ? Component.translatable("inscription.thekerllos." + id + ".name")
                : Component.literal(entry.name());
        int rank = InscriptionRanks.rank(id);
        return name.withStyle(polarity.chatColor).append(" ").append(rank == 0
                ? Component.literal("〔旧〕").withStyle(ChatFormatting.DARK_GRAY) : InscriptionRanks.badge(rank));
    }

    public MutableComponent description() {
        var entry = InscriptionPool.get(id);
        if (entry != null) return Component.literal(entry.description()).withStyle(ChatFormatting.GRAY);
        return Component.translatable("inscription.thekerllos." + id + ".desc").withStyle(ChatFormatting.GRAY);
    }
}
