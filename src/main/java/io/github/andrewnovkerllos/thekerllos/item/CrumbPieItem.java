// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 屑派：可供食用 114 次的食物型道具，每次恢复 8 饱食度、6 饱和度并进入 10 秒冷却。
 * 若玩家本源魔力充足，消耗 50 点本源魔力击退周围敌对生物并施加 4 秒眩晕、10 秒虚弱 II 与 10 秒屑脆 II；
 * 魔力不足时仅恢复饱食度与饱和度。铁砧中可用果屑修补（每个果屑精确恢复 35 耐久）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class CrumbPieItem extends Item {
    public static final int MAX_USES = 114;
    public static final int COOLDOWN_TICKS = 200;
    public static final int RADIUS = 6;
    public static final int STUN_TICKS = 80;
    public static final int DEBUFF_TICKS = 200;
    public static final int REPAIR_PER_CRUMB = 35;
    public static final double KNOCKBACK_STRENGTH = 1.2D;

    public CrumbPieItem() {
        super(new Properties()
                .durability(MAX_USES)
                .food(new FoodProperties.Builder()
                        .nutrition(8)
                        .saturationMod(0.375F)
                        .alwaysEat()
                        .build()));
    }

    public static int remaining(final ItemStack stack) {
        return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
    }

    @Override
    public boolean isValidRepairItem(final ItemStack toRepair, final ItemStack repair) {
        return repair.is(TheKerllos.FRUIT_CRUMB.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player,
                                                  final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> lines, final TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.thekerllos.xie_pie.headline")
                .withStyle(style -> style.withColor(0xFFAE42).withBold(true)));
        lines.add(Component.translatable("tooltip.thekerllos.xie_pie.uses", remaining(stack), stack.getMaxDamage())
                .withStyle(ChatFormatting.GOLD));
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity eater) {
        // 使用副本结算原版食物回复、统计与进食音效，避免单次食用消耗整件物品。
        super.finishUsingItem(stack.copy(), level, eater);
        if (eater instanceof Player player) {
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        if (level instanceof ServerLevel server && eater instanceof Player player) {
            if (EquipmentManaService.tryConsumeSilent(player, stack, EquipmentManaRegistry.CRUMB_PIE)) {
                triggerPulse(server, player);
            }
        }
        if (eater instanceof Player player && player.getAbilities().instabuild) {
            return stack;
        }
        final int nextDamage = stack.getDamageValue() + 1;
        if (nextDamage >= stack.getMaxDamage()) {
            return ItemStack.EMPTY;
        }
        stack.setDamageValue(nextDamage);
        return stack;
    }

    private static void triggerPulse(final ServerLevel server, final Player caster) {
        final double radiusSq = (double) RADIUS * RADIUS;
        final List<LivingEntity> targets = server.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(RADIUS),
                entity -> entity instanceof Enemy && entity != caster
                        && entity.isAlive() && entity.distanceToSqr(caster) <= radiusSq);
        for (final LivingEntity target : targets) {
            double dx = caster.getX() - target.getX();
            double dz = caster.getZ() - target.getZ();
            if (dx * dx + dz * dz < 1.0E-4D) {
                dx = -Math.sin(Math.toRadians(caster.getYRot()));
                dz = Math.cos(Math.toRadians(caster.getYRot()));
            }
            target.knockback(KNOCKBACK_STRENGTH, dx, dz);
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(CrumbEffects.STUN.get(), STUN_TICKS, 0), caster);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DEBUFF_TICKS, 1), caster);
            target.addEffect(new MobEffectInstance(CrumbEffects.CRUMB_FRAGILE.get(), DEBUFF_TICKS, 1), caster);
        }
        server.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.7F, 1.35F);
        server.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(TheKerllos.FRUIT_CRUMB.get())),
                caster.getX(), caster.getY(0.5D), caster.getZ(), 28, 1.2D, 0.45D, 1.2D, 0.22D);
        if (caster instanceof ServerPlayer serverPlayer) {
            DomainNetwork.flashWeapon(serverPlayer, ManaTooltipText.colorOf(ManaAttribute.MANA1.ordinal()));
        }
    }

    /** 铁砧精确修补：每消耗 1 个果屑恢复 35 点耐久度，保留全部 NBT 与魔力。 */
    @SubscribeEvent
    public static void onAnvilUpdate(final AnvilUpdateEvent event) {
        final ItemStack left = event.getLeft();
        final ItemStack right = event.getRight();
        if (!left.is(TheKerllos.CRUMB_PIE.get()) || !right.is(TheKerllos.FRUIT_CRUMB.get())) {
            return;
        }
        final int damage = left.getDamageValue();
        if (damage <= 0 || right.isEmpty()) {
            return;
        }
        final int needed = (damage + REPAIR_PER_CRUMB - 1) / REPAIR_PER_CRUMB;
        final int used = Math.min(right.getCount(), needed);
        if (used <= 0) {
            return;
        }
        final ItemStack output = left.copy();
        output.setDamageValue(Math.max(0, damage - used * REPAIR_PER_CRUMB));
        // 最多四枚果屑加一次改名，为旧物品的高惩罚也留出五级空间。
        int prior = net.minecraft.util.Mth.clamp(left.getBaseRepairCost(), 0, 34);
        int cost = used + prior;
        final String name = event.getName();
        if (name != null && !name.isBlank() && !name.equals(left.getHoverName().getString())) {
            output.setHoverName(Component.literal(name));
            cost += 1;
        } else if ((name == null || name.isBlank()) && left.hasCustomHoverName()) {
            output.resetHoverName();
            cost += 1;
        }
        output.setRepairCost(Math.min(34, prior * 2 + 1));
        event.setOutput(output);
        event.setMaterialCost(used);
        event.setCost(cost);
    }
}
