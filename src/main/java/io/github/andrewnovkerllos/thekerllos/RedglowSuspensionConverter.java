// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 荧红悬浊液的自然来源（炼药锅反应）：向**装着水的炼药锅**附近同时丢入
 * **粘液球**与**充能萤红混合粉**，锅里的水会直接变成荧红悬浊液流体
 * （原版炼药锅无法显示自定义流体，转化后该位置替换为流体方块本身，保留流体动态效果）。
 *
 * <p>每 10 tick 检查一次；不再处理自然水体——往野外水域丢物品不会有任何反应。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class RedglowSuspensionConverter {
    /** How often the world is scanned (server ticks). Keeps the per-tick cost near zero. */
    private static final int INTERVAL_TICKS = 10;
    /** Max distance between the slime ball and the powered dust to pair them up. */
    private static final double PAIR_RADIUS = 2.0d;
    /** Max distance from the reagent to the water cauldron that reacts. */
    private static final int CAULDRON_RADIUS = 2;

    private RedglowSuspensionConverter() {
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (final ServerLevel level : event.getServer().getAllLevels()) {
            if (level.getGameTime() % INTERVAL_TICKS != 0L) {
                continue;
            }
            convertOnce(level);
        }
    }

    /** Pairs every slime ball with its nearest powered dust and reacts a nearby water cauldron. */
    public static boolean convertOnce(final ServerLevel level) {
        final List<ItemEntity> slimes = new ArrayList<>();
        final List<ItemEntity> dusts = new ArrayList<>();
        for (final Entity entity : level.getEntities().getAll()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive() || item.isRemoved()) {
                continue;
            }
            if (item.getItem().is(Items.SLIME_BALL)) {
                slimes.add(item);
            } else if (item.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get())) {
                dusts.add(item);
            }
        }
        if (slimes.isEmpty() || dusts.isEmpty()) {
            return false;
        }
        boolean converted = false;
        for (final ItemEntity slime : slimes) {
            if (slime.isRemoved()) {
                continue;
            }
            ItemEntity nearest = null;
            double nearestDistance = PAIR_RADIUS * PAIR_RADIUS;
            for (final ItemEntity dust : dusts) {
                if (dust.isRemoved()) {
                    continue;
                }
                final double distance = slime.distanceToSqr(dust);
                if (distance <= nearestDistance) {
                    nearestDistance = distance;
                    nearest = dust;
                }
            }
            if (nearest != null && convertCauldronNear(level, slime)) {
                consumeOne(slime);
                consumeOne(nearest);
                converted = true;
            }
        }
        return converted;
    }

    /** Replaces the nearest water cauldron with the redglow suspension fluid block. */
    private static boolean convertCauldronNear(final ServerLevel level, final ItemEntity item) {
        final BlockPos center = BlockPos.containing(item.getX(), item.getY(), item.getZ());
        for (final BlockPos pos : BlockPos.betweenClosed(
                center.offset(-CAULDRON_RADIUS, -CAULDRON_RADIUS, -CAULDRON_RADIUS),
                center.offset(CAULDRON_RADIUS, CAULDRON_RADIUS, CAULDRON_RADIUS))) {
            if (!level.getBlockState(pos).is(Blocks.WATER_CAULDRON)) {
                continue;
            }
            return level.setBlock(pos,
                    ManaFluids.REDGLOW_SUSPENSION.block.get().defaultBlockState(), Block.UPDATE_ALL);
        }
        return false;
    }

    private static void consumeOne(final ItemEntity item) {
        final ItemStack stack = item.getItem();
        stack.shrink(1);
        if (stack.isEmpty()) {
            item.discard();
        } else {
            item.setItem(stack);
        }
    }
}
