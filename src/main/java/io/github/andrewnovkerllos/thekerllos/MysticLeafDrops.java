// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Mystic leaf drops: shearing any leaf except spruce has a 5% chance, spruce leaves 15%.
 * Fortune follows the vanilla ore-drop formula, so extra drops scale like mined ores.
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class MysticLeafDrops {
    private static final float COMMON_LEAVES_CHANCE = 0.05f;
    private static final float SPRUCE_LEAVES_CHANCE = 0.15f;

    private MysticLeafDrops() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(final BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        final BlockState state = event.getState();
        final float chance;
        if (state.is(Blocks.SPRUCE_LEAVES)) {
            chance = SPRUCE_LEAVES_CHANCE;
        } else if (state.is(BlockTags.LEAVES)) {
            // Every other leaf block (oak, birch, jungle, acacia, dark oak, mangrove,
            // cherry, azalea, flowering azalea) shares the common rate.
            chance = COMMON_LEAVES_CHANCE;
        } else {
            return;
        }
        if (state.hasProperty(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.PERSISTENT)) {
            return;
        }
        final Player player = event.getPlayer();
        if (player == null || player.isCreative()) {
            return;
        }
        // Leaves only drop to main-hand shears; checking offhand would let players trigger drops
        // with zero durability loss on the shears.
        final ItemStack tool = player.getMainHandItem();
        if (!tool.is(Items.SHEARS) && !tool.is(Tags.Items.SHEARS)) {
            return;
        }
        if (level.random.nextFloat() >= chance) {
            return;
        }
        final int fortune = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE, tool);
        Block.popResource(level, event.getPos(),
                new ItemStack(TheKerllos.MYSTIC_LEAF.get(), applyFortune(level.random, 1, fortune)));
    }

    /**
     * Vanilla {@code ore_drops} bonus roll: Fortune I/II/III can multiply the drop
     * by up to x2 / x3 / x4, averaging roughly x1.33 / x1.5 / x1.75.
     */
    public static int applyFortune(final RandomSource random, final int baseCount, final int fortuneLevel) {
        if (fortuneLevel <= 0) {
            return baseCount;
        }
        final int bonus = random.nextInt(fortuneLevel + 2) - 1;
        return bonus < 0 ? baseCount : baseCount * (bonus + 1);
    }
}
