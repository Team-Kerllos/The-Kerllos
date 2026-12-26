// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.CurseSmokeManager;
import io.github.andrewnovkerllos.thekerllos.DomainExpansionManager;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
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
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** 古植之心脉冲圆形领域：仅施法者自身获得生命恢复，范围内其余所有生物均视为敌对并施加发光、中毒与凋零。 */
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
            var stats=CastStats.of(stack);
            if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.HEART_OF_ANCIENT_PLANTS)) {
                return InteractionResultHolder.fail(stack);
            }
            unfoldDomain(serverLevel, player,stats);
            player.getCooldowns().addCooldown(this, stats.ticks("cd",COOLDOWN_TICKS));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void unfoldDomain(final ServerLevel level, final Player player,CastStats stats) {
        final Vec3 center = player.position();
        final UUID casterUuid = player.getUUID();
        applyDomainPulse(level, center, casterUuid, player,stats);
        // GameTests use a FakePlayer that is never added to the level's entity list, so the
        // pulse cannot reach it there; keep the explicit first application for the caster.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), player);
        growCropsInRange(level, center, player,stats.radius(DOMAIN_RADIUS));
        DomainExpansionManager.start(level, center, casterUuid,stats);
    }

    /**
     * 兼容 3 参入口：按传入施法者实体提取 UUID 后执行单次领域脉冲。
     */
    public static void applyDomainPulse(final ServerLevel level, final Vec3 center, @Nullable final Player source) {
        applyDomainPulse(level, center, source == null ? null : source.getUUID(), source);
    }

    /**
     * 单次领域脉冲：仅施法者自身获得生命恢复 V；范围内除施法者以外的所有存活生物均视为敌对，
     * 施加发光 + 中毒 II + 凋零 II（持续 {@link #EFFECT_DURATION_TICKS} 刻）并挂接诅咒烟雾。
     * 施放时立即触发一次，随后由 {@link DomainExpansionManager} 每秒重刷。
     */
    public static void applyDomainPulse(final ServerLevel level, final Vec3 center,
                                        @Nullable final UUID casterUuid, @Nullable final Player source) {
        applyDomainPulse(level,center,casterUuid,source,CastStats.EMPTY);
    }

    public static void applyDomainPulse(ServerLevel level, Vec3 center, @Nullable UUID casterUuid,
                                        @Nullable Player source, CastStats stats) {
        double reach=stats.radius(DOMAIN_RADIUS);
        int duration=stats.ticks("status",EFFECT_DURATION_TICKS);
        // Preserve the original vertical reach; only horizontal radius is made circular.
        final AABB area = new AABB(center.x - reach, center.y - DOMAIN_RADIUS, center.z - reach,
                center.x + reach, center.y + DOMAIN_RADIUS, center.z + reach);
        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate.isAlive() && insideCircle(candidate.getX(), candidate.getZ(), center,reach))) {
            if (casterUuid != null && casterUuid.equals(target.getUUID())) {
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, 4), source);
                continue;
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0), source);
            final boolean poisoned = target.addEffect(
                    new MobEffectInstance(MobEffects.POISON, duration, 1), source);
            final boolean withered = target.addEffect(
                    new MobEffectInstance(MobEffects.WITHER, duration, 1), source);
            if (poisoned || withered) {
                CurseSmokeManager.mark(level, target, duration);
            }
        }
    }

    private static boolean insideCircle(final double x, final double z, final Vec3 center,double reach) {
        final double dx = x - center.x;
        final double dz = z - center.z;
        return dx * dx + dz * dz <= reach * reach;
    }

    /** Read each loaded chunk once; never request generation/loading of missing chunks. */
    private void growCropsInRange(final ServerLevel level, final Vec3 center, final Player caster,double reach) {
        final BlockPos centerPos = BlockPos.containing(center);
        final int radius = (int)Math.ceil(reach);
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
                        if (!insideCircle(x + 0.5d, z + 0.5d, center,reach)) {
                            continue;
                        }
                        for (int y = minY; y <= maxY; y++) {
                            pos.set(x, y, z);
                            final BlockState state = chunk.getBlockState(pos);
                            matureCrop(level, caster, pos, state);
                        }
                    }
                }
            }
        }
    }

    static void matureCrop(final ServerLevel level, final Player caster, final BlockPos pos, final BlockState state) {
        if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
            final BlockPos targetPos = pos.immutable();
            if (!level.mayInteract(caster, targetPos)
                    || !net.minecraftforge.common.ForgeHooks.onCropsGrowPre(
                            level, targetPos, state, true)) {
                return;
            }
            final BlockState grown = state.hasProperty(CropBlock.AGE)
                    ? state.setValue(CropBlock.AGE, crop.getMaxAge())
                    : crop.getStateForAge(crop.getMaxAge());
            level.setBlock(targetPos, grown, Block.UPDATE_ALL);
            net.minecraftforge.common.ForgeHooks.onCropsGrowPost(level, targetPos, state);
        }
    }
}
