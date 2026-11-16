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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 荧红悬浊液的自然来源：向水中同时丢入**粘液球**与**充能萤红混合粉**，
 * 水方块会直接转化为荧红悬浊液（每 10 tick 检查一次，每次消耗各 1 个、转化 1 格水源）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class RedglowSuspensionConverter {
    /** How often the world is scanned (server ticks). Keeps the per-tick cost near zero. */
    private static final int INTERVAL_TICKS = 10;
    /** Max distance between the slime ball and the powered dust to pair them up. */
    private static final double PAIR_RADIUS = 2.0d;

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

    /** Pairs every slime ball with its nearest powered dust in water and converts source blocks. */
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
            if (slime.isRemoved() || !touchesWater(level, slime)) {
                continue;
            }
            ItemEntity nearest = null;
            double nearestDistance = PAIR_RADIUS * PAIR_RADIUS;
            for (final ItemEntity dust : dusts) {
                if (dust.isRemoved() || !touchesWater(level, dust)) {
                    continue;
                }
                final double distance = slime.distanceToSqr(dust);
                if (distance <= nearestDistance) {
                    nearestDistance = distance;
                    nearest = dust;
                }
            }
            if (nearest != null && convertNearestWater(level, slime)) {
                consumeOne(slime);
                consumeOne(nearest);
                converted = true;
            }
        }
        return converted;
    }

    /** True when the item sits in or directly above a water block (items float on the surface). */
    private static boolean touchesWater(final ServerLevel level, final ItemEntity item) {
        final BlockPos pos = BlockPos.containing(item.getX(), item.getY() + 0.1d, item.getZ());
        return level.getBlockState(pos).is(Blocks.WATER)
                || level.getBlockState(pos.above()).is(Blocks.WATER)
                || level.getBlockState(pos.below()).is(Blocks.WATER);
    }

    /** Replaces the closest source water block within ±1 of the item with redglow suspension. */
    private static boolean convertNearestWater(final ServerLevel level, final ItemEntity item) {
        final BlockPos center = BlockPos.containing(item.getX(), item.getY(), item.getZ());
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            final BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.WATER) || !state.getFluidState().isSource()) {
                continue;
            }
            final double distance = pos.distSqr(center);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        if (best == null) {
            return false;
        }
        return level.setBlock(best, ManaFluids.REDGLOW_SUSPENSION.block.get().defaultBlockState(),
                Block.UPDATE_ALL);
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
