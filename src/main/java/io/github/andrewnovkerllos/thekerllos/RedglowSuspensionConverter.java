// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 荧红悬浊液的来源（本源镶晶炼药锅内的投水反应）：向**装着水的本源镶晶炼药锅**附近
 * 同时丢入**粘液球**与**充能萤红混合粉**，锅里的水会变成等量的荧红悬浊液。
 *
 * <p>每 10 tick 检查一次；野外水域与普通水炼药锅都不会反应。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class RedglowSuspensionConverter {
    /** How often the world is scanned (server ticks). Keeps the per-tick cost near zero. */
    private static final int INTERVAL_TICKS = 10;
    /** Max distance between the slime ball and the powered dust to pair them up. */
    private static final double PAIR_RADIUS = 2.0d;
    /** Max distance from the reagent to the crystal cauldron that reacts. */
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

    /** Pairs every slime ball with its nearest powered dust and reacts a nearby crystal cauldron. */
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

    /** Replaces the water inside the nearest 本源镶晶炼药锅 with the same amount of suspension. */
    private static boolean convertCauldronNear(final ServerLevel level, final ItemEntity item) {
        final boolean firstLog = LOGGED.add(item.getUUID());
        final BlockPos center = BlockPos.containing(item.getX(), item.getY(), item.getZ());
        for (final BlockPos pos : BlockPos.betweenClosed(
                center.offset(-CAULDRON_RADIUS, -CAULDRON_RADIUS, -CAULDRON_RADIUS),
                center.offset(CAULDRON_RADIUS, CAULDRON_RADIUS, CAULDRON_RADIUS))) {
            if (!level.getBlockState(pos).is(TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get())) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof SourceCrystalCauldronBlockEntity cauldron)) {
                continue;
            }
            final FluidStack contents = cauldron.getFluid();
            if (firstLog) {
                com.mojang.logging.LogUtils.getLogger().info(
                        "[cauldron-converter] found cauldron at {} fluid={}x{} inCauldron={}",
                        pos, contents.getFluid(), contents.getAmount(), inCauldron(item, pos));
            }
            // 配方要求把材料「投入炼药锅内」：物品必须落在锅口范围内。
            if (!inCauldron(item, pos)) {
                continue;
            }
            if (contents.isEmpty() || !contents.getFluid().isSame(Fluids.WATER)) {
                continue;
            }
            // The cauldron keeps the same fill amount, only the fluid changes.
            cauldron.setFluid(new FluidStack(ManaFluids.REDGLOW_SUSPENSION.source.get(),
                    contents.getAmount()));
            com.mojang.logging.LogUtils.getLogger().info(
                    "[cauldron-converter] converted cauldron at {} to suspension x{}",
                    pos, contents.getAmount());
            return true;
        }
        if (firstLog) {
            com.mojang.logging.LogUtils.getLogger().info(
                    "[cauldron-converter] no cauldron within {} blocks of {}", CAULDRON_RADIUS, center);
        }
        return false;
    }

    /** True when the dropped item actually sits inside the cauldron's mouth (12x12 opening). */
    private static boolean inCauldron(final ItemEntity item, final BlockPos pos) {
        final double centerX = pos.getX() + 0.5d;
        final double centerZ = pos.getZ() + 0.5d;
        return Math.abs(item.getX() - centerX) <= 0.45d
                && Math.abs(item.getZ() - centerZ) <= 0.45d
                && item.getY() >= pos.getY()
                && item.getY() <= pos.getY() + 1.5d;
    }

    /** Item entities we already logged once, so the diagnostic output cannot spam the log. */
    private static final java.util.Set<java.util.UUID> LOGGED = new java.util.HashSet<>();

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
