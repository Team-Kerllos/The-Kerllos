// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 无序结晶生物掉落：六种生物（末影人、烈焰人、凋零骷髅、幻翼、女巫、唤魔者）仅在玩家击杀时独立判定，
 * 遵守 doMobLoot，单次最多掉落 1 枚，不替换普通掉落；远古守卫者不参与。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DisorderCrystalDrops {
    private DisorderCrystalDrops() {
    }

    /** 返回指定生物在给定抢夺等级下的无序结晶掉落概率（0 表示不掉落）。 */
    public static double dropChance(final EntityType<?> type, final int lootingLevel) {
        final int looting = Math.max(0, lootingLevel);
        if (type == EntityType.ENDERMAN) return 0.010D + 0.005D * looting;
        if (type == EntityType.BLAZE) return 0.015D + 0.005D * looting;
        if (type == EntityType.WITHER_SKELETON) return 0.025D + 0.010D * looting;
        if (type == EntityType.PHANTOM) return 0.040D + 0.010D * looting;
        if (type == EntityType.WITCH) return 0.050D + 0.015D * looting;
        if (type == EntityType.EVOKER) return 0.150D + 0.030D * looting;
        return 0.0D;
    }

    @SubscribeEvent
    public static void onLivingDrops(final LivingDropsEvent event) {
        final LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide
                || !victim.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)
                || !(event.getSource().getEntity() instanceof Player)) {
            return;
        }
        final double chance = dropChance(victim.getType(), event.getLootingLevel());
        if (chance <= 0.0D) {
            return;
        }
        if (victim.getRandom().nextDouble() < chance) {
            event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),
                    new ItemStack(TheKerllos.DISORDER_CRYSTAL.get())));
        }
    }
}
