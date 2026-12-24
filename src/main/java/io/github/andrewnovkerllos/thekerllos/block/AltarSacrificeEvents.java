// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions;
import io.github.andrewnovkerllos.thekerllos.recipe.SoulSacrificeRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 虚无献祭台的第一条件：献祭台有效死亡半径（基础 {@value #ALTAR_RADIUS} 格，成型「虚无献祭法阵」后扩大至 1.5 倍即 7.5 格）
 * 内有生物死亡、且台面放着虚无反应核心时，向以献祭台为中心 9×9（含竖向 ±{@value #TANK_SEARCH_RADIUS} 格）内的**一座**储罐
 * 发射携带 {@value #VOID_MB_PER_SACRIFICE} mB 虚无魔力的物理魔力脉冲（{@link VoidManaBurstEntity}）——
 * 那座罐没满就一直锁定它，满了再随机换下一座（优先选择路径无阻挡的储罐）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class AltarSacrificeEvents {
    /** 基础死亡判定半径（格）。 */
    public static final int ALTAR_RADIUS = 5;
    /** 成型「虚无献祭法阵」后的死亡判定半径倍率。 */
    public static final double FORMED_RADIUS_MULTIPLIER = 1.5d;
    /** 成型「虚无献祭法阵」后的死亡判定半径（7.5 格）。 */
    public static final double FORMED_ALTAR_RADIUS = ALTAR_RADIUS * FORMED_RADIUS_MULTIPLIER;
    /** 储罐搜索半径：以献祭台为中心的 9×9×9（水平 9×9，竖向 ±4）。 */
    public static final int TANK_SEARCH_RADIUS = 4;
    /** 单次献祭注入的虚无魔力（mB）。 */
    public static final int VOID_MB_PER_SACRIFICE = 50;
    /** 献祭台每次运行掉落虚无魂晶的概率（1%）。 */
    public static final float VOID_SOUL_CRYSTAL_DROP_CHANCE = 0.01f;

    private static final double BASE_RADIUS_SQR = (double) ALTAR_RADIUS * ALTAR_RADIUS;
    private static final double FORMED_RADIUS_SQR = FORMED_ALTAR_RADIUS * FORMED_ALTAR_RADIUS;
    private static final int MAX_ALTAR_RADIUS_CEIL = (int) Math.ceil(FORMED_ALTAR_RADIUS);

    private AltarSacrificeEvents() {
    }

    /** 返回献祭台当前生效的生物死亡判定半径（成型法阵 7.5 格，未成型 5.0 格）。 */
    public static double effectiveAltarRadius(final Level level, final BlockPos altarPos) {
        return VoidSacrificeCircleMultiblock.isFormed(level, altarPos) ? FORMED_ALTAR_RADIUS : ALTAR_RADIUS;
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
        final SoulSacrificeRecipe recipe = SoulSacrificeRecipe.VOID_SAND;
        final boolean compatibleSoul = recipe.matchesSoul(dead);
        SoulCircle nearest = null;
        // Scan loaded chunks only: getBlockEntity would force-generate any unloaded chunk.
        // Max radius 7.5 spans at most the 3×3 chunks around the death position.
        final int centerX = deathPos.getX() >> 4;
        final int centerZ = deathPos.getZ() >> 4;
        final int radiusChunks = (MAX_ALTAR_RADIUS_CEIL >> 4) + 1;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                final net.minecraft.world.level.chunk.LevelChunk chunk =
                        level.getChunkSource().getChunkNow(centerX + dx, centerZ + dz);
                if (chunk == null) {
                    continue;
                }
                for (final BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof VoidSacrificeAltarBlockEntity altar) || !altar.hasCore()) {
                        continue;
                    }
                    final BlockPos altarPos = be.getBlockPos();
                    final double distSqr = altarPos.distSqr(deathPos);
                    if (distSqr > FORMED_RADIUS_SQR) {
                        continue;
                    }
                    final boolean formed = (compatibleSoul || distSqr > BASE_RADIUS_SQR)
                            && VoidSacrificeCircleMultiblock.isFormed(level, altarPos);
                    if (compatibleSoul && formed) {
                        nearest = nearestSoulCircle(level, altarPos, dead, recipe, nearest);
                    }
                    if (distSqr <= BASE_RADIUS_SQR || formed) {
                        sacrifice(level, altarPos, altar);
                    }
                }
            }
        }
        if (nearest != null) {
            convertPedestals(level, nearest.pos(), recipe);
        }
    }

    private record SoulCircle(BlockPos pos, double distanceSq) {}

    @Nullable
    private static SoulCircle nearestSoulCircle(final ServerLevel level, final BlockPos altarPos,
                                                 final LivingEntity dead, final SoulSacrificeRecipe recipe,
                                                 @Nullable SoulCircle nearest) {
        final int radius = SoulSacrificeRecipe.PEDESTAL_RADIUS;
        for (final BlockPos offset : VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS) {
            final BlockPos pos = altarPos.offset(offset);
            final double distanceSq = dead.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d);
            if (distanceSq > radius * radius || (nearest != null && (distanceSq > nearest.distanceSq()
                    || (distanceSq == nearest.distanceSq() && altarPos.compareTo(nearest.pos()) >= 0)))) {
                continue;
            }
            final VoidRitualPedestalBlockEntity pedestal = unlockedVoidPedestal(level, pos);
            if (pedestal != null && !recipe.assemble(pedestal.getHeld()).isEmpty()) {
                nearest = new SoulCircle(altarPos, distanceSq);
            }
        }
        return nearest;
    }

    private static void convertPedestals(final ServerLevel level, final BlockPos altarPos,
                                         final SoulSacrificeRecipe recipe) {
        for (final BlockPos offset : VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS) {
            final BlockPos pos = altarPos.offset(offset);
            final VoidRitualPedestalBlockEntity pedestal = unlockedVoidPedestal(level, pos);
            if (pedestal == null) {
                continue;
            }
            final ItemStack product = recipe.assemble(pedestal.getHeld());
            if (product.isEmpty()) {
                continue;
            }
            pedestal.setHeld(product);
            final double x = pos.getX() + 0.5d;
            final double y = pos.getY() + 1.2d;
            final double z = pos.getZ() + 0.5d;
            level.sendParticles(new VoidAbsorptionOptions(x, y, z), x, y, z,
                    8, 0.45d, 0.25d, 0.45d, 0.0d);
        }
    }

    @Nullable
    private static VoidRitualPedestalBlockEntity unlockedVoidPedestal(final ServerLevel level, final BlockPos pos) {
        if (blockEntityAt(level, pos) instanceof VoidRitualPedestalBlockEntity pedestal
                && !pedestal.isRemoved() && pedestal.getType() == TheKerllos.VOID_RITUAL_PEDESTAL_BE.get()
                && !pedestal.isLocked()) {
            return pedestal;
        }
        return null;
    }

    /** 选一座罐（优先沿用已锁定的），发射物理化虚无魔力脉冲飞向目标储罐，并按 1% 概率在周围掉落虚无魂晶。 */
    public static void sacrifice(final ServerLevel level, final BlockPos altarPos,
                                 final VoidSacrificeAltarBlockEntity altar) {
        tryDropVoidSoulCrystal(level, altarPos, level.random.nextFloat());
        final double sx = altarPos.getX() + 0.5d;
        final double sy = altarPos.getY() + VoidManaBurstEntity.LAUNCH_Y_OFFSET;
        final double sz = altarPos.getZ() + 0.5d;
        final VoidManaTankBlockEntity tank = resolveTarget(level, altarPos, altar);
        if (tank == null) {
            level.sendParticles(new VoidAbsorptionOptions(sx, sy, sz),
                    sx, sy, sz, 8, 0.5d, 0.3d, 0.5d, 0.0d);
            return;
        }
        final VoidManaBurstEntity burst = new VoidManaBurstEntity(
                level, altarPos, tank.getBlockPos(), VOID_MB_PER_SACRIFICE);
        level.addFreshEntity(burst);
    }

    /** 若开启生物战利品掉落且掷骰命中 {@value #VOID_SOUL_CRYSTAL_DROP_CHANCE}，则在献祭台周围掉落 1 枚虚无魂晶。 */
    public static boolean tryDropVoidSoulCrystal(final ServerLevel level, final BlockPos altarPos, final float roll) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) || roll >= VOID_SOUL_CRYSTAL_DROP_CHANCE) {
            return false;
        }
        final double x = altarPos.getX() + 0.5d + (level.random.nextDouble() - 0.5d) * 1.2d;
        final double y = altarPos.getY() + 1.05d;
        final double z = altarPos.getZ() + 0.5d + (level.random.nextDouble() - 0.5d) * 1.2d;
        final var drop = new net.minecraft.world.entity.item.ItemEntity(
                level, x, y, z, new ItemStack(TheKerllos.VOID_SOUL_CRYSTAL.get()));
        drop.setDefaultPickUpDelay();
        return level.addFreshEntity(drop);
    }

    /**
     * 取当前锁定的储罐；它不存在、已满（含已在途飞向该罐的脉冲魔力量）或路径被阻挡时，
     * 在以献祭台为中心的 9×9×9 范围内按已加载区块的方块实体表检索并优先切换到路径无阻挡的储罐；
     * 若范围内所有可用储罐均被阻挡，则优先保留原锁定储罐或随机选一座以便脉冲撞墙反馈。
     *
     * @return 可注入的储罐，范围内没有可用储罐时返回 null
     */
    public static VoidManaTankBlockEntity resolveTarget(final ServerLevel level, final BlockPos altarPos,
                                                        final VoidSacrificeAltarBlockEntity altar) {
        final Map<BlockPos, Integer> inFlight = collectInFlightMana(level, altarPos);
        final BlockPos locked = altar.getTargetTank();
        VoidManaTankBlockEntity lockedAvailable = null;
        if (locked != null
                && isWithinSearchRange(altarPos, locked)
                && blockEntityAt(level, locked) instanceof VoidManaTankBlockEntity existing
                && hasRemainingCapacity(existing, inFlight)) {
            if (VoidManaBurstEntity.hasClearPath(level, altarPos, locked)) {
                return existing;
            }
            lockedAvailable = existing;
        }
        final List<VoidManaTankBlockEntity> clearCandidates = new ArrayList<>();
        final List<VoidManaTankBlockEntity> allCandidates = new ArrayList<>();
        for (final VoidManaTankBlockEntity tank : scanTanksInRange(level, altarPos)) {
            if (hasRemainingCapacity(tank, inFlight)) {
                allCandidates.add(tank);
                if (VoidManaBurstEntity.hasClearPath(level, altarPos, tank.getBlockPos())) {
                    clearCandidates.add(tank);
                }
            }
        }
        if (clearCandidates.isEmpty() && lockedAvailable != null) {
            return lockedAvailable;
        }
        final List<VoidManaTankBlockEntity> pool = clearCandidates.isEmpty() ? allCandidates : clearCandidates;
        if (pool.isEmpty()) {
            altar.setTargetTank(null);
            return null;
        }
        final VoidManaTankBlockEntity picked = pool.get(level.random.nextInt(pool.size()));
        altar.setTargetTank(picked.getBlockPos());
        return picked;
    }

    /**
     * 物理魔力脉冲撞上已满或仅部分接收的储罐后，从当前位置改道寻找同一献祭台 9×9×9 范围内
     * 另一座路径无阻挡且仍有剩余容量的储罐（排除刚刚命中的储罐）。
     */
    @Nullable
    public static VoidManaTankBlockEntity resolveRedirectTarget(final ServerLevel level,
                                                                @Nullable final BlockPos sourceAltarPos,
                                                                final BlockPos excludedTankPos,
                                                                final Vec3 redirectOrigin) {
        final BlockPos searchCenter = sourceAltarPos != null ? sourceAltarPos : excludedTankPos;
        final Map<BlockPos, Integer> inFlight = collectInFlightMana(level, searchCenter);
        final List<VoidManaTankBlockEntity> candidates = new ArrayList<>();
        for (final VoidManaTankBlockEntity tank : scanTanksInRange(level, searchCenter)) {
            final BlockPos tankPos = tank.getBlockPos();
            if (tankPos.equals(excludedTankPos) || !hasRemainingCapacity(tank, inFlight)) {
                continue;
            }
            if (VoidManaBurstEntity.hasClearPathFrom(level, redirectOrigin, tankPos, sourceAltarPos, excludedTankPos)) {
                candidates.add(tank);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        final VoidManaTankBlockEntity picked = candidates.get(level.random.nextInt(candidates.size()));
        if (sourceAltarPos != null
                && blockEntityAt(level, sourceAltarPos) instanceof VoidSacrificeAltarBlockEntity altar
                && excludedTankPos.equals(altar.getTargetTank())) {
            altar.setTargetTank(picked.getBlockPos());
        }
        return picked;
    }

    /** 仅扫描覆盖 9×9×9 搜索盒的已加载区块方块实体表（最多 2×2 个区块），避免 729 次逐格查表。 */
    private static List<VoidManaTankBlockEntity> scanTanksInRange(final ServerLevel level, final BlockPos centerPos) {
        final List<VoidManaTankBlockEntity> tanks = new ArrayList<>();
        final int minChunkX = (centerPos.getX() - TANK_SEARCH_RADIUS) >> 4;
        final int maxChunkX = (centerPos.getX() + TANK_SEARCH_RADIUS) >> 4;
        final int minChunkZ = (centerPos.getZ() - TANK_SEARCH_RADIUS) >> 4;
        final int maxChunkZ = (centerPos.getZ() + TANK_SEARCH_RADIUS) >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                final LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (final BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof VoidManaTankBlockEntity tank
                            && isWithinSearchRange(centerPos, tank.getBlockPos())) {
                        tanks.add(tank);
                    }
                }
            }
        }
        return tanks;
    }

    /** 统计当前正在飞往各目标储罐的在途脉冲总魔力量，防止同刻多死亡并发射向同一座临满储罐导致溢出蒸发。 */
    private static Map<BlockPos, Integer> collectInFlightMana(final ServerLevel level, final BlockPos centerPos) {
        final Map<BlockPos, Integer> inFlight = new HashMap<>();
        // 同一个储罐可同时落在两座相距 2 倍搜索半径的台的范围内。
        // 余量涵盖发射高度和脉冲在目标附近的改道起点。
        final AABB box = new AABB(centerPos).inflate(2.0d * TANK_SEARCH_RADIUS + 2.0d);
        for (final VoidManaBurstEntity burst : level.getEntitiesOfClass(VoidManaBurstEntity.class, box)) {
            if (!burst.isRemoved() && burst.getManaAmount() > 0 && burst.getTargetTankPos() != null) {
                inFlight.merge(burst.getTargetTankPos(), burst.getManaAmount(), Integer::sum);
            }
        }
        return inFlight;
    }

    private static boolean isWithinSearchRange(final BlockPos centerPos, final BlockPos tankPos) {
        return Math.abs(tankPos.getX() - centerPos.getX()) <= TANK_SEARCH_RADIUS
                && Math.abs(tankPos.getY() - centerPos.getY()) <= TANK_SEARCH_RADIUS
                && Math.abs(tankPos.getZ() - centerPos.getZ()) <= TANK_SEARCH_RADIUS;
    }

    /** Loaded-chunk-safe BE lookup: never force-generates a chunk. */
    private static BlockEntity blockEntityAt(final ServerLevel level, final BlockPos pos) {
        final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockEntities().get(pos);
    }

    private static boolean hasRemainingCapacity(final VoidManaTankBlockEntity tank,
                                                final Map<BlockPos, Integer> inFlight) {
        final int pending = inFlight.getOrDefault(tank.getBlockPos(), 0);
        return tank.getFluid().getAmount() + pending < VoidManaTankBlockEntity.CAPACITY;
    }
}
