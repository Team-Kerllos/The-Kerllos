// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 异构蜜脾掉落：
 * <ul>
 *   <li>仅针对自然生成的蜂巢（{@code minecraft:bee_nest}，不计人造蜂箱 {@code minecraft:beehive}）；</li>
 *   <li>经 {@link BlockEvent.EntityPlaceEvent} 放置的蜂巢会在方块实体持久化数据写入标记，破坏时不掉落；</li>
 *   <li>创造模式或精准采集不掉落，亦不消耗首次保底；</li>
 *   <li>每名玩家首次破坏自然蜂巢必定掉落 1 个异构蜜脾（标记随死亡/跨维克隆保留），后续每次破坏有
 *       {@value #NATURAL_DROP_CHANCE} 概率掉落 1 个。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class IsomericHoneycombDrops {
    /** 首次保底之后，破坏自然生成蜂巢的掉落概率（25%）。 */
    public static final float NATURAL_DROP_CHANCE = 0.25f;
    /** 蜂巢方块实体持久标记：true 表示非自然生成（由实体/玩家放置）。 */
    public static final String TAG_PLAYER_PLACED = "thekerllos:player_placed";
    /** 玩家持久标记：true 表示已领取首次破坏自然蜂巢的保底掉落。 */
    public static final String TAG_FIRST_CLAIMED = "thekerllos:isomeric_honeycomb_first_claimed";

    private IsomericHoneycombDrops() {
    }

    public static boolean hasClaimedFirstDrop(final Player player) {
        return player.getPersistentData().getBoolean(TAG_FIRST_CLAIMED);
    }

    public static void setClaimedFirstDrop(final Player player, final boolean claimed) {
        player.getPersistentData().putBoolean(TAG_FIRST_CLAIMED, claimed);
    }

    public static boolean isPlayerPlaced(final ServerLevel level, final BlockPos pos) {
        final BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.getPersistentData().getBoolean(TAG_PLAYER_PLACED);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlace(final BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!event.getPlacedBlock().is(Blocks.BEE_NEST)) {
            return;
        }
        final BlockEntity be = level.getBlockEntity(event.getPos());
        if (be != null) {
            be.getPersistentData().putBoolean(TAG_PLAYER_PLACED, true);
            be.setChanged();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(final BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!event.getState().is(Blocks.BEE_NEST)) {
            return;
        }
        final Player player = event.getPlayer();
        if (player == null || player.isCreative()) {
            return;
        }
        if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, player.getMainHandItem()) > 0) {
            return;
        }
        if (isPlayerPlaced(level, event.getPos())) {
            return;
        }
        final boolean firstBreak = !hasClaimedFirstDrop(player);
        if (firstBreak) {
            setClaimedFirstDrop(player, true);
            Block.popResource(level, event.getPos(), new ItemStack(TheKerllos.ISOMERIC_HONEYCOMB.get()));
            return;
        }
        if (level.random.nextFloat() < NATURAL_DROP_CHANCE) {
            Block.popResource(level, event.getPos(), new ItemStack(TheKerllos.ISOMERIC_HONEYCOMB.get()));
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(final PlayerEvent.Clone event) {
        setClaimedFirstDrop(event.getEntity(), hasClaimedFirstDrop(event.getOriginal()));
    }
}
