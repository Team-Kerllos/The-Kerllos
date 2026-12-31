// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 瓶装源质果汁：可直接饮用立即恢复当前本源魔力上限的 10% 并返还玻璃瓶，也可用于萤红结晶砂轮洗净刻印。 */
public final class SourceFruitJuiceItem extends Item {
    public static final double RESTORE_FRACTION = 0.10D;
    private static final int DRINK_DURATION = 32;

    public SourceFruitJuiceItem() {
        super(new Properties().stacksTo(16));
    }

    /** 立即按玩家当前本源魔力有效上限的 10% 恢复本源魔力，不超过单系有效上限与全局总上限。 */
    public static int restoreSourceMana(final Player player) {
        final int cap = ManaStorage.capacityOf(player, ManaAttribute.MANA1);
        if (cap <= 0) {
            return 0;
        }
        final int restore = Math.max(1, (int) Math.round(cap * RESTORE_FRACTION));
        final int current = Math.max(0, ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1));
        final long otherTotal = ManaStorage.totalExcept(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1);
        final int maxByGlobal = (int) Math.max(0L, (long) ManaStorage.playerMax() - otherTotal);
        final int targetCap = Math.min(cap, maxByGlobal);
        final int next = Math.min(targetCap, Math.max(current, current + restore));
        if (next <= current) {
            return 0;
        }
        ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, next);
        if (player instanceof ServerPlayer serverPlayer) {
            ManaSyncService.sendIfChanged(serverPlayer);
        }
        return next - current;
    }

    @Override
    public int getUseDuration(final ItemStack stack) {
        return DRINK_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(final ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity drinker) {
        if (drinker instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.CONSUME_ITEM.trigger(serverPlayer, stack);
            serverPlayer.awardStat(Stats.ITEM_USED.get(this));
            restoreSourceMana(serverPlayer);
        } else if (!level.isClientSide && drinker instanceof Player player) {
            restoreSourceMana(player);
        }
        if (drinker instanceof Player player && !player.getAbilities().instabuild) {
            stack.shrink(1);
            final ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (stack.isEmpty()) {
                return bottle;
            }
            if (!player.getInventory().add(bottle)) {
                player.drop(bottle, false);
            }
        }
        return stack;
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> lines, final TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.thekerllos.source_fruit_juice.effect")
                .withStyle(style -> style.withColor(0x22E2A2)));
    }
}
