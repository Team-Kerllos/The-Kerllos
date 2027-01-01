// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * 收割者：双手虚无锻钢长镰。
 *
 * <p>基础伤害 25（玩家基础 1 + 钻石等级 3 + 21）、攻速 1.2（4.0 - 2.8）。
 * 手持时客户端隐藏副手物品并启用双手持镰姿势；主动技能「掌魂漩涡」要求主手施放且副手为空。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class ReaperItem extends SwordItem {
    public static final int COOLDOWN_TICKS = 400;
    public static final float SOUL_HARVEST_CHANCE = 0.10F;

    public ReaperItem() {
        // 玩家基础伤害 1 + 钻石等级加成 3 + 21 = 25；基础攻速 4.0 - 2.8 = 1.2。
        super(Tiers.DIAMOND, 21, -2.8F, new Properties());
    }

    @Override
    public void initializeClient(final Consumer<IClientItemExtensions> consumer) {
        consumer.accept(io.github.andrewnovkerllos.thekerllos.client.ReaperClientPose.createExtension());
    }

    private static boolean canCast(final Player player) {
        return player.isAlive() && !player.isSpectator() && !player.hasEffect(CrumbEffects.STUN.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !stack.is(this) || !canCast(player)
                || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!player.getOffhandItem().isEmpty()) {
            if (!level.isClientSide) {
                EquipmentManaService.notifyFailure(player, "message.thekerllos.reaper.offhand_occupied");
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            if (!EquipmentManaService.canAfford(player, stack, EquipmentManaRegistry.REAPER)) {
                EquipmentManaService.notifyIfInsufficient(player, stack, EquipmentManaRegistry.REAPER);
                return InteractionResultHolder.fail(stack);
            }
            final SoulVortexEntity vortex = new SoulVortexEntity(player);
            var stats=CastStats.of(stack);
            vortex.configure(stats);
            if (!level.addFreshEntity(vortex)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.REAPER)) {
                vortex.discard();
                return InteractionResultHolder.fail(stack);
            }
            player.getCooldowns().addCooldown(this, stats.ticks("cd",COOLDOWN_TICKS));
            level.playSound(null, player, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.85F, 0.85F);
            if (player instanceof ServerPlayer serverPlayer) {
                DomainNetwork.flashWeapon(serverPlayer, 0x5050C8);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** 执行一次灵魂摄取结算：清空原掉落并向击杀者发放 1 枚虚无魂晶（背包满时掉落在击杀者位置）。 */
    public static void executeSoulHarvest(final Player killer, final Collection<ItemEntity> drops) {
        drops.clear();
        final ItemStack crystal = new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get());
        if (!killer.getInventory().add(crystal)) {
            killer.drop(crystal, false);
        }
    }

    /** 灵魂摄取被动：在 LOWEST 优先级清空非首领生物原掉落物并改为发放虚无魂晶（排除首领与非镰刀远程切手）。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDrops(final LivingDropsEvent event) {
        final LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || victim instanceof Player || isSoulHarvestExcluded(victim)) {
            return;
        }
        final var source = event.getSource();
        if (!(source.getEntity() instanceof Player killer)) {
            return;
        }
        final boolean fromVortex = source.getDirectEntity() instanceof SoulVortexEntity;
        final boolean meleeWithReaper = source.getDirectEntity() == killer
                && killer.getMainHandItem().is(TheKerllos.REAPER.get());
        if (!fromVortex && !meleeWithReaper) {
            return;
        }
        if (victim.getRandom().nextFloat() < SOUL_HARVEST_CHANCE) {
            executeSoulHarvest(killer, event.getDrops());
        }
    }

    /** 排除首领（含 Forge 首领标签与远古守卫者），避免清空下界之星、深海凝珠等关键掉落。 */
    public static boolean isSoulHarvestExcluded(final LivingEntity victim) {
        return victim.getType().is(Tags.EntityTypes.BOSSES) || victim.getType() == EntityType.ELDER_GUARDIAN;
    }
}
