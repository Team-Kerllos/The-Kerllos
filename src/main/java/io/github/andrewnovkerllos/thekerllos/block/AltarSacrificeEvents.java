// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * 虚无献祭台的第一条件：献祭台半径 {@value #ALTAR_RADIUS} 格内有生物死亡，
 * 且台面放着虚无反应核心时，每次只把 {@value #VOID_MB_PER_SACRIFICE} mB 送进**一个**储罐——
 * 那座罐没满就一直喂它，满了再随机换下一座。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class AltarSacrificeEvents {
    /** 死亡判定半径（格）。 */
    public static final int ALTAR_RADIUS = 5;
    /** 储罐搜索范围：以献祭台为中心的 3×3×3。 */
    public static final int TANK_SEARCH_RADIUS = 1;
    /** 单次献祭注入的虚无魔力（mB）。 */
    public static final int VOID_MB_PER_SACRIFICE = 50;

    private AltarSacrificeEvents() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(
            final net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || !event.getEntity().isShiftKeyDown()) {
            return;
        }
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof VoidSacrificeAltarBlockEntity altar
                && !altar.getHeld().isEmpty()) {
            event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.ALLOW);
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        final LivingEntity dead = event.getEntity();
        final BlockPos deathPos = dead.blockPosition();
        // Scan loaded chunks only: getBlockEntity would force-generate any unloaded chunk in
        // the 5-block cube, stalling the death tick (and potentially crashing on the edge of
        // the world). Radius 5 spans at most the 3×3 chunks around the death position.
        final int centerX = deathPos.getX() >> 4;
        final int centerZ = deathPos.getZ() >> 4;
        final int radiusChunks = (ALTAR_RADIUS >> 4) + 1;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                final net.minecraft.world.level.chunk.LevelChunk chunk =
                        level.getChunkSource().getChunkNow(centerX + dx, centerZ + dz);
                if (chunk == null) {
                    continue;
                }
                for (final BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof VoidSacrificeAltarBlockEntity altar && altar.hasCore()
                            && be.getBlockPos().distSqr(deathPos) <= ALTAR_RADIUS * ALTAR_RADIUS) {
                        sacrifice(level, be.getBlockPos(), altar);
                    }
                }
            }
        }
    }

    /** 选一座罐（优先沿用已锁定的），把魔力注入并朝它甩粒子。 */
    public static void sacrifice(final ServerLevel level, final BlockPos altarPos,
                                 final VoidSacrificeAltarBlockEntity altar) {
        VoidManaTankBlockEntity tank = resolveTarget(level, altarPos, altar);
        if (tank == null) {
            level.sendParticles(ParticleTypes.PORTAL,
                    altarPos.getX() + 0.5d, altarPos.getY() + 1.37d, altarPos.getZ() + 0.5d,
                    8, 0.2d, 0.2d, 0.2d, 0.05d);
            return;
        }
        final int filled = tank.fill(new FluidStack(ManaFluids.VOID.source.get(), VOID_MB_PER_SACRIFICE),
                IFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0) {
            return;
        }
        final double sx = altarPos.getX() + 0.5d;
        final double sy = altarPos.getY() + 1.37d;
        final double sz = altarPos.getZ() + 0.5d;
        final BlockPos tankPos = tank.getBlockPos();
        final double vx = (tankPos.getX() + 0.5d - sx) * 0.35d;
        final double vy = (tankPos.getY() + 0.5d - sy) * 0.35d;
        final double vz = (tankPos.getZ() + 0.5d - sz) * 0.35d;
        level.sendParticles(ParticleTypes.PORTAL, sx, sy, sz, 24, vx, vy, vz, 1.2d);
    }

    /**
     * 取当前锁定的储罐；它不存在或已满时，在 3×3×3 内随机换一座并写回。
     *
     * @return 可注入的储罐，范围内没有可用储罐时返回 null
     */
    private static VoidManaTankBlockEntity resolveTarget(final ServerLevel level, final BlockPos altarPos,
                                                         final VoidSacrificeAltarBlockEntity altar) {
        final BlockPos locked = altar.getTargetTank();
        if (locked != null
                && Math.abs(locked.getX() - altarPos.getX()) <= TANK_SEARCH_RADIUS
                && Math.abs(locked.getY() - altarPos.getY()) <= TANK_SEARCH_RADIUS
                && Math.abs(locked.getZ() - altarPos.getZ()) <= TANK_SEARCH_RADIUS
                && blockEntityAt(level, locked) instanceof VoidManaTankBlockEntity existing
                && !isFull(existing)) {
            return existing;
        }
        final List<VoidManaTankBlockEntity> candidates = new ArrayList<>();
        for (final BlockPos pos : BlockPos.betweenClosed(
                altarPos.offset(-TANK_SEARCH_RADIUS, -TANK_SEARCH_RADIUS, -TANK_SEARCH_RADIUS),
                altarPos.offset(TANK_SEARCH_RADIUS, TANK_SEARCH_RADIUS, TANK_SEARCH_RADIUS))) {
            if (blockEntityAt(level, pos) instanceof VoidManaTankBlockEntity tank && !isFull(tank)) {
                candidates.add(tank);
            }
        }
        if (candidates.isEmpty()) {
            altar.setTargetTank(null);
            return null;
        }
        final VoidManaTankBlockEntity picked = candidates.get(level.random.nextInt(candidates.size()));
        altar.setTargetTank(picked.getBlockPos());
        return picked;
    }

    /** Loaded-chunk-safe BE lookup: never force-generates a chunk. */
    private static BlockEntity blockEntityAt(final ServerLevel level, final BlockPos pos) {
        final net.minecraft.world.level.chunk.LevelChunk chunk =
                level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockEntities().get(pos);
    }

    private static boolean isFull(final VoidManaTankBlockEntity tank) {
        return tank.getFluid().getAmount() >= VoidManaTankBlockEntity.CAPACITY;
    }
}
