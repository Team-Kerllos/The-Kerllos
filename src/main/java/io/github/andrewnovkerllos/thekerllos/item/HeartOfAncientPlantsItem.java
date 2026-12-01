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

/** Pulsing circular domain: friendlies heal, hostiles wither, re-applied every second for three seconds. */
public class HeartOfAncientPlantsItem extends Item {
    public static final double DOMAIN_RADIUS = 20.0d;
    /** Each pulse applies a three-second effect; the next pulse lands after one second. */
    public static final int EFFECT_DURATION_TICKS = 60;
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
        applyDomainPulse(level, center, player);
        // GameTests use a FakePlayer that is never added to the level's entity list, so the
        // pulse cannot reach it there; keep the explicit first application for the caster.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), player);
        growCropsInRange(level, center, player);
        DomainExpansionManager.start(level, center);
    }

    /**
     * One pulse of the domain: friendlies (including the caster) get Regeneration V,
     * hostiles get Poison II + Wither II, all for {@link #EFFECT_DURATION_TICKS}.
     * Called once on activation and then once per second by {@link DomainExpansionManager}.
     */
    public static void applyDomainPulse(final ServerLevel level, final Vec3 center, final Player source) {
        // Preserve the original vertical reach; only horizontal radius is made circular.
        final AABB area = new AABB(center.x - DOMAIN_RADIUS, center.y - DOMAIN_RADIUS, center.z - DOMAIN_RADIUS,
                center.x + DOMAIN_RADIUS, center.y + DOMAIN_RADIUS, center.z + DOMAIN_RADIUS);
        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate.isAlive() && insideCircle(candidate.getX(), candidate.getZ(), center))) {
            if (target instanceof Enemy) {
                final boolean poisoned = target.addEffect(
                        new MobEffectInstance(MobEffects.POISON, EFFECT_DURATION_TICKS, 1), source);
                final boolean withered = target.addEffect(
                        new MobEffectInstance(MobEffects.WITHER, EFFECT_DURATION_TICKS, 1), source);
                if (poisoned || withered) {
                    CurseSmokeManager.mark(level, target, EFFECT_DURATION_TICKS);
                }
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), source);
            }
        }
    }

    private static boolean insideCircle(final double x, final double z, final Vec3 center) {
        final double dx = x - center.x;
        final double dz = z - center.z;
        return dx * dx + dz * dz <= DOMAIN_RADIUS * DOMAIN_RADIUS;
    }

    /** Read each loaded chunk once; never request generation/loading of missing chunks. */
    private void growCropsInRange(final ServerLevel level, final Vec3 center, final Player caster) {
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
                                final BlockPos targetPos = pos.immutable();
                                if (!level.mayInteract(caster, targetPos)
                                        || !net.minecraftforge.common.ForgeHooks.onCropsGrowPre(
                                                level, targetPos, state, true)) {
                                    continue;
                                }
                                final BlockState grown = state.hasProperty(CropBlock.AGE)
                                        ? state.setValue(CropBlock.AGE, crop.getMaxAge())
                                        : crop.getStateForAge(crop.getMaxAge());
                                level.setBlock(targetPos, grown, Block.UPDATE_ALL);
                                net.minecraftforge.common.ForgeHooks.onCropsGrowPost(level, targetPos, state);
                            }
                        }
                    }
                }
            }
        }
    }
}
