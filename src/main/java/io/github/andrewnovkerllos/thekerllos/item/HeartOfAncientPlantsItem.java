// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.CurseSmokeManager;
import io.github.andrewnovkerllos.thekerllos.DomainExpansionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One-shot circular blessing: Regeneration V / Poison II + Wither II for fifteen seconds. */
public class HeartOfAncientPlantsItem extends Item {
    public static final double DOMAIN_RADIUS = 20.0d;
    private static final int EFFECT_DURATION_TICKS = 300;
    private static final int COOLDOWN_TICKS = 300;
    private static final int CROP_SCAN_Y_DOWN = 3;
    private static final int CROP_SCAN_Y_UP = 6;

    public HeartOfAncientPlantsItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel serverLevel) {
            unfoldDomain(serverLevel, player);
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void unfoldDomain(final ServerLevel level, final Player player) {
        final Vec3 center = player.position();
        // Preserve the original vertical reach; only horizontal radius is made circular.
        final AABB area = player.getBoundingBox().inflate(DOMAIN_RADIUS);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), player);
        // Apply once on activation. The visual domain does not refresh effects.
        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate != player && candidate.isAlive()
                        && insideCircle(candidate.getX(), candidate.getZ(), center))) {
            if (target instanceof Enemy) {
                final boolean poisoned = target.addEffect(
                        new MobEffectInstance(MobEffects.POISON, EFFECT_DURATION_TICKS, 1), player);
                final boolean withered = target.addEffect(
                        new MobEffectInstance(MobEffects.WITHER, EFFECT_DURATION_TICKS, 1), player);
                if (poisoned || withered) {
                    CurseSmokeManager.mark(level, target, EFFECT_DURATION_TICKS);
                }
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), player);
            }
        }
        growCropsInRange(level, center);
        DomainExpansionManager.start(level, center);
    }

    private static boolean insideCircle(final double x, final double z, final Vec3 center) {
        final double dx = x - center.x;
        final double dz = z - center.z;
        return dx * dx + dz * dz <= DOMAIN_RADIUS * DOMAIN_RADIUS;
    }

    /** Read each loaded chunk once; never request generation/loading of missing chunks. */
    private void growCropsInRange(final ServerLevel level, final Vec3 center) {
        final BlockPos centerPos = BlockPos.containing(center);
        final int radius = (int) DOMAIN_RADIUS;
        final int minX = centerPos.getX() - radius;
        final int maxX = centerPos.getX() + radius;
        final int minZ = centerPos.getZ() - radius;
        final int maxZ = centerPos.getZ() + radius;
        final int minY = Math.max(level.getMinBuildHeight(), centerPos.getY() - CROP_SCAN_Y_DOWN);
        final int maxY = Math.min(level.getMaxBuildHeight() - 1, centerPos.getY() + CROP_SCAN_Y_UP);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                final LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                final int fromX = Math.max(minX, chunkX << 4);
                final int toX = Math.min(maxX, (chunkX << 4) + 15);
                final int fromZ = Math.max(minZ, chunkZ << 4);
                final int toZ = Math.min(maxZ, (chunkZ << 4) + 15);
                for (int x = fromX; x <= toX; x++) {
                    for (int z = fromZ; z <= toZ; z++) {
                        if (!insideCircle(x + 0.5d, z + 0.5d, center)) {
                            continue;
                        }
                        for (int y = minY; y <= maxY; y++) {
                            pos.set(x, y, z);
                            final BlockState state = chunk.getBlockState(pos);
                            if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                                // Notify clients/light engine only for actual growth, using the already-loaded chunk.
                                level.setBlock(pos.immutable(), crop.getStateForAge(crop.getMaxAge()), Block.UPDATE_CLIENTS);
                            }
                        }
                    }
                }
            }
        }
    }
}
