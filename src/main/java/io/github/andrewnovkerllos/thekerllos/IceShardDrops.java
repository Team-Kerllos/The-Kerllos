// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ice shard drops: packed ice 5%, blue ice 15%. Runs at LOWEST so a cancelled break
 * (another mod claiming the block) never yields an item.
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class IceShardDrops {
    private static final float PACKED_ICE_CHANCE = 0.05f;
    private static final float BLUE_ICE_CHANCE = 0.15f;

    private IceShardDrops() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(final BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        final BlockState state = event.getState();
        final float chance;
        if (state.is(Blocks.PACKED_ICE)) {
            chance = PACKED_ICE_CHANCE;
        } else if (state.is(Blocks.BLUE_ICE)) {
            chance = BLUE_ICE_CHANCE;
        } else {
            return;
        }
        final Player player = event.getPlayer();
        if (player == null || player.isCreative()) {
            return;
        }
        if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, player.getMainHandItem()) > 0) {
            return;
        }
        if (level.random.nextFloat() < chance) {
            Block.popResource(level, event.getPos(), new ItemStack(TheKerllos.ICE_SHARD.get()));
        }
    }
}
