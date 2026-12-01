// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 荧红悬浊液的来源（本源镶晶炼药锅内的投水反应）：向**装着水的本源镶晶炼药锅**内
 * 同时投入**粘液球**与**充能萤红混合粉**，锅里的水会变成等量的荧红悬浊液。
 *
 * <p>每 10 tick 检查一次；野外水域与普通水炼药锅都不会反应。</p>
 *
 * <p>扫描只针对「当前装水的镶晶锅」注册表 + 锅位附近的 AABB 物品查询，不再遍历全维度
 * 全部实体；试剂必须在锅口内才消耗。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class RedglowSuspensionConverter {
    /** How often each registered cauldron is checked (server ticks). */
    private static final int INTERVAL_TICKS = 10;

    /** Water-filled crystal cauldrons per level, kept by the cauldron BE itself. */
    private static final Map<ServerLevel, Set<BlockPos>> WATER_CAULDRONS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private RedglowSuspensionConverter() {
    }

    /** The cauldron BE calls this whenever its contents change to water. */
    public static void registerWaterCauldron(final ServerLevel level, final BlockPos pos) {
        synchronized (WATER_CAULDRONS) {
            WATER_CAULDRONS.computeIfAbsent(level, ignored -> ConcurrentHashMap.newKeySet())
                    .add(pos.immutable());
        }
    }

    /** The cauldron BE calls this when its contents leave the water state (or it is removed). */
    public static void unregisterWaterCauldron(final ServerLevel level, final BlockPos pos) {
        synchronized (WATER_CAULDRONS) {
            final Set<BlockPos> positions = WATER_CAULDRONS.get(level);
            if (positions != null) {
                positions.remove(pos);
                if (positions.isEmpty()) {
                    WATER_CAULDRONS.remove(level);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WATER_CAULDRONS.remove(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event) {
        WATER_CAULDRONS.clear();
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
            final List<BlockPos> snapshot;
            synchronized (WATER_CAULDRONS) {
                final Set<BlockPos> positions = WATER_CAULDRONS.get(level);
                if (positions == null || positions.isEmpty()) {
                    continue;
                }
                snapshot = new ArrayList<>(positions);
            }
            // Copy: conversion mutates the set through the BE's setFluid callback.
            for (final BlockPos pos : snapshot) {
                // Loaded-chunk-safe lookup: getBlockEntity would force-generate a chunk for a
                // stale entry left behind when a cauldron's chunk unloads without setRemoved.
                final net.minecraft.world.level.chunk.LevelChunk chunk =
                        level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk == null
                        || !(chunk.getBlockEntities().get(pos) instanceof SourceCrystalCauldronBlockEntity cauldron)) {
                    unregisterWaterCauldron(level, pos);
                    continue;
                }
                final FluidStack contents = cauldron.getFluid();
                if (contents.isEmpty() || !contents.getFluid().isSame(Fluids.WATER)) {
                    unregisterWaterCauldron(level, pos);
                    continue;
                }
                tryConvert(level, cauldron, pos);
            }
        }
    }

    /** Looks for one slime ball + one powered dust inside the cauldron mouth and converts it. */
    private static void tryConvert(final ServerLevel level, final SourceCrystalCauldronBlockEntity cauldron,
                                   final BlockPos pos) {
        final AABB box = new AABB(pos.offset(-1, -1, -1), pos.offset(2, 2, 2));
        final List<ItemEntity> candidates = new ArrayList<>(level.getEntitiesOfClass(
                ItemEntity.class, box, item -> item.isAlive()
                        && (item.getItem().is(Items.SLIME_BALL)
                        || item.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()))));
        ItemEntity slime = null;
        ItemEntity dust = null;
        for (final ItemEntity item : candidates) {
            // 配方要求把材料「投入炼药锅内」：两种试剂都必须落在锅口范围内。
            if (!inCauldron(item, pos)) {
                continue;
            }
            if (item.getItem().is(Items.SLIME_BALL)) {
                slime = item;
            } else if (item.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get())
                    && ManaStorage.get(ManaStorage.peekItemTag(item.getItem()), ManaAttribute.MANA1)
                    >= SourceEnrichmentBasinBlockEntity.CHARGED_DUST_MANA) {
                dust = item;
            }
        }
        if (slime == null || dust == null) {
            return;
        }
        final FluidStack contents = cauldron.getFluid();
        // The cauldron keeps the same fill amount, only the fluid changes.
        cauldron.setFluid(new FluidStack(ManaFluids.REDGLOW_SUSPENSION.source.get(),
                contents.getAmount()));
        consumeOne(slime);
        consumeOne(dust);
    }

    /** True when the dropped item actually sits inside the cauldron's mouth (12x12 opening). */
    private static boolean inCauldron(final ItemEntity item, final BlockPos pos) {
        final double centerX = pos.getX() + 0.5d;
        final double centerZ = pos.getZ() + 0.5d;
        return Math.abs(item.getX() - centerX) <= 0.45d
                && Math.abs(item.getZ() - centerZ) <= 0.45d
                && item.getY() >= pos.getY() + SourceCrystalCauldronBlockEntity.FLOOR
                && item.getY() <= pos.getY() + 1.0d;
    }

    private static void consumeOne(final ItemEntity item) {
        final ItemStack stack = item.getItem().copy();
        stack.shrink(1);
        if (stack.isEmpty()) {
            item.discard();
        } else {
            item.setItem(stack);
        }
    }
}
