// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;

import static io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem.HALF_DAY;

/** 只有实际睡眠才补算跳过的时段，指令改时、卸载和重新放置不补算。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class SolarTempering {
    private static final DustParticleOptions SUN = new DustParticleOptions(new Vector3f(1F, 0.74F, 0.32F), 0.8F);
    private static final DustParticleOptions MOON = new DustParticleOptions(new Vector3f(0.49F, 0.55F, 1F), 0.8F);
    private record Sleep(WeakReference<ServerLevel> level, long tick, long from, long until) {}
    private static Sleep sleep;

    private SolarTempering() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSleep(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            // 原版随后才会清除天气并推进世界时间。
            sleep = level.isRaining() || level.isThundering() ? null
                    : new Sleep(new WeakReference<>(level), level.getGameTime() + 1,
                    level.getDayTime(), event.getNewTime());
        }
    }

    static boolean exposed(ServerLevel level, BlockPos pos) {
        return level.dimension() == Level.OVERWORLD && !level.isRaining() && !level.isThundering()
                && level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                && level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) <= pos.getY() + 1;
    }

    static boolean advance(ServerLevel level, BlockPos pos, ItemStack stack, boolean continuous) {
        long time = level.getDayTime() - 1;
        long tick = level.getGameTime();
        boolean skipped = continuous && sleep != null && sleep.tick == tick && sleep.level.get() == level
                && sleep.until == time && sleep.from < time;
        if (skipped) absorbInterval(stack, sleep.from, time);
        boolean sun = Math.floorMod(time, 2 * HALF_DAY) < HALF_DAY;
        if (SourceGildedIngotItem.percent(stack, sun) == 100) return skipped;
        SourceGildedIngotItem.absorb(stack, sun, 1);
        if (Math.floorMod(tick + pos.asLong(), 12) == 0) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dx = Math.cos(angle) * 0.45, dz = Math.sin(angle) * 0.45;
            level.sendParticles(sun ? SUN : MOON, pos.getX() + 0.5 + dx, pos.getY() + 1.8,
                    pos.getZ() + 0.5 + dz, 0, -dx, -0.44, -dz, 0.16);
        }
        return true;
    }

    /** 按半日边界拆分，最多一昼夜即可填满两个计数。 */
    static void absorbInterval(ItemStack stack, long from, long until) {
        long remaining = Math.min(until - from, 2L * HALF_DAY);
        while (remaining > 0) {
            int phase = Math.floorMod(from, 2 * HALF_DAY);
            int length = (int) Math.min(remaining, HALF_DAY - phase % HALF_DAY);
            SourceGildedIngotItem.absorb(stack, phase < HALF_DAY, length);
            remaining -= length;
            from += length;
        }
    }

    static void spiral(Level level, BlockPos pos, float phase) {
        double angle = phase * Math.PI * 4;
        double radius = 0.52 * (1 - phase);
        for (int side = -1; side <= 1; side += 2) {
            level.addParticle(side == 1 ? SUN : MOON, pos.getX() + 0.5 + side * radius * Math.cos(angle),
                    pos.getY() + 1.1 + phase * 0.6, pos.getZ() + 0.5 + side * radius * Math.sin(angle), 0, 0, 0);
        }
    }
}
