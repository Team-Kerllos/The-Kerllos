// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class BraveFruitItem extends Item {
    private static final int USES = 100;
    private static final int RADIUS = 6;
    private static final String EATEN = "thekerllos:eaten";

    public BraveFruitItem() {
        super(new Properties().stacksTo(1).food(new FoodProperties.Builder()
                .nutrition(5).saturationMod(0.4F).build()));
    }

    public static int remaining(final ItemStack stack) {
        return stack.hasTag() ? USES - Mth.clamp(stack.getTag().getInt(EATEN), 0, USES - 1) : USES;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.thekerllos.brave_fruit.description").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.thekerllos.brave_fruit.uses", remaining(stack), USES)
                .withStyle(ChatFormatting.GOLD));
        // 显式魔力统一由 ManaTooltip 展示，这里仅补默认合成与创造栏物品的固有值。
        if (ManaStorage.peekItemTag(stack).isEmpty()) {
            CompoundTag inherent = new CompoundTag();
            ManaStorage.set(inherent, ManaAttribute.MANA1, SourceCarrier.available(stack));
            lines.addAll(ManaTooltipText.buildAnimatedLines(inherent, false, net.minecraft.Util.getMillis()));
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
        // 原版食用会扣掉一整件，用副本结算饥饿值、饱和度、音效和统计。
        super.finishUsingItem(stack.copy(), level, eater);
        if (!(level instanceof ServerLevel server)) return stack;
        eater.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
        for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class,
                eater.getBoundingBox().inflate(RADIUS), entity -> entity instanceof Enemy && entity != eater
                        && entity.isAlive() && entity.distanceToSqr(eater) <= RADIUS * RADIUS)) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), eater);
        }
        if (eater instanceof Player player) {
            BlockPos center = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -RADIUS, -RADIUS),
                    center.offset(RADIUS, RADIUS, RADIUS))) {
                if (pos.distSqr(center) <= RADIUS * RADIUS && server.hasChunkAt(pos)) {
                    HeartOfAncientPlantsItem.matureCrop(server, player, pos, server.getBlockState(pos));
                }
            }
        }
        if (server.random.nextInt(20) == 0) eater.spawnAtLocation(TheKerllos.FRUIT_CRUMB.get());
        if (eater instanceof Player player && player.getAbilities().instabuild) return stack;
        int left = remaining(stack) - 1;
        if (left == 0) return new ItemStack(TheKerllos.BRAVE_FRUIT_SLICE.get(), 3);
        stack.getOrCreateTag().putInt(EATEN, USES - left);
        return stack;
    }
}
