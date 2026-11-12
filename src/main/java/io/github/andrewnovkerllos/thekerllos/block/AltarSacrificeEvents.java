// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * 虚无献祭台的第一个献祭条件：献祭台半径 {@value #ALTAR_RADIUS} 格内有生物死亡，
 * 且台面上放着虚无反应核心时，把魔力注入以献祭台为中心 3×3 范围内的虚无魔力储罐，
 * 并让紫色粒子朝储罐飞去。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class AltarSacrificeEvents {
    /** 死亡判定半径（格）。 */
    public static final int ALTAR_RADIUS = 5;
    /** 储罐搜索范围：以献祭台为中心的 3×3×3。 */
    public static final int TANK_SEARCH_RADIUS = 1;
    /** 单次献祭注入的虚无魔力（mB）。 */
    public static final int VOID_MB_PER_SACRIFICE = 100;

    private AltarSacrificeEvents() {
    }

    @SubscribeEvent
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        final LivingEntity dead = event.getEntity();
        final BlockPos deathPos = dead.blockPosition();
        for (final BlockPos altarPos : BlockPos.betweenClosed(
                deathPos.offset(-ALTAR_RADIUS, -ALTAR_RADIUS, -ALTAR_RADIUS),
                deathPos.offset(ALTAR_RADIUS, ALTAR_RADIUS, ALTAR_RADIUS))) {
            final BlockEntity be = level.getBlockEntity(altarPos);
            if (be instanceof VoidSacrificeAltarBlockEntity altar && altar.hasCore()) {
                sacrifice(level, altarPos, altar);
            }
        }
    }

    /** 把魔力送进 3×3 内的储罐，并朝每个储罐各甩一束紫色粒子。 */
    public static void sacrifice(final ServerLevel level, final BlockPos altarPos,
                                 final VoidSacrificeAltarBlockEntity altar) {
        final List<BlockPos> tanks = new ArrayList<>();
        for (final BlockPos pos : BlockPos.betweenClosed(
                altarPos.offset(-TANK_SEARCH_RADIUS, -TANK_SEARCH_RADIUS, -TANK_SEARCH_RADIUS),
                altarPos.offset(TANK_SEARCH_RADIUS, TANK_SEARCH_RADIUS, TANK_SEARCH_RADIUS))) {
            if (level.getBlockEntity(pos) instanceof VoidManaTankBlockEntity tank) {
                final int filled = tank.fill(new FluidStack(
                                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get(),
                                VOID_MB_PER_SACRIFICE),
                        IFluidHandler.FluidAction.EXECUTE);
                if (filled > 0) {
                    tanks.add(pos.immutable());
                }
            }
        }
        final double sx = altarPos.getX() + 0.5d;
        final double sy = altarPos.getY() + 1.12d;
        final double sz = altarPos.getZ() + 0.5d;
        for (final BlockPos tank : tanks) {
            final double tx = tank.getX() + 0.5d;
            final double ty = tank.getY() + 0.5d;
            final double tz = tank.getZ() + 0.5d;
            final double vx = (tx - sx) * 0.35d;
            final double vy = (ty - sy) * 0.35d;
            final double vz = (tz - sz) * 0.35d;
            // 以高速朝储罐方向甩出粒子，形成「被吸走」的视觉。
            level.sendParticles(ParticleTypes.PORTAL, sx, sy, sz, 24, vx, vy, vz, 1.2d);
        }
        if (tanks.isEmpty()) {
            level.sendParticles(ParticleTypes.PORTAL, sx, sy, sz, 12, 0.2d, 0.2d, 0.2d, 0.05d);
        }
    }
}
