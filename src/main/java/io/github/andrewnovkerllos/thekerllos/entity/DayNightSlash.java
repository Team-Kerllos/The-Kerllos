// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * 昼夜轮生主动「日月同辉」平衡状态期间攻击交替释放的日辉 / 月华贯穿剑气。
 * 沿释放瞬间的朝向高速直线推进 12 格，贯穿路径上的敌人并仅对每个目标造成一次伤害。
 */
public final class DayNightSlash extends Projectile {
    public static final float HALF_WIDTH = 1.45F;
    public static final float DAMAGE = 12.0F;
    public static final double RANGE = 12.0d;
    public static final int LIFE = 10;
    public static final double STEP = RANGE / LIFE;

    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(DayNightSlash.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(DayNightSlash.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_PITCH =
            SynchedEntityData.defineId(DayNightSlash.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_SOLAR =
            SynchedEntityData.defineId(DayNightSlash.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions SUN_DUST =
            new DustParticleOptions(new Vector3f(0.99F, 0.89F, 0.56F), 0.9F);
    private static final DustParticleOptions MOON_DUST =
            new DustParticleOptions(new Vector3f(0.18F, 0.38F, 0.76F), 0.9F);

    private final Set<Integer> hitIds = new HashSet<>();
    private Vec3 direction;

    public DayNightSlash(EntityType<? extends DayNightSlash> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public DayNightSlash(Player owner, float rollDegrees) {
        this(owner, rollDegrees, rollDegrees <= 0.0F);
    }

    private int castLayers;

    public DayNightSlash(Player owner, float rollDegrees, boolean solar) {
        this(owner, rollDegrees, solar, 0);
    }

    public DayNightSlash(Player owner, float rollDegrees, boolean solar, int layers) {
        this(TheKerllos.DAY_NIGHT_SLASH.get(), owner.level());
        setOwner(owner);
        float yaw = owner.getYRot();
        float pitch = owner.getXRot();
        setYRot(yaw);
        setXRot(pitch);
        entityData.set(DATA_YAW, yaw);
        entityData.set(DATA_PITCH, pitch);
        entityData.set(DATA_ROLL, rollDegrees);
        castLayers = layers;
        entityData.set(DATA_SOLAR, solar);
        direction = Vec3.directionFromRotation(pitch, yaw).normalize();
        // 从眼位起算全程，首段也参与方块碰撞，不跳过贴身玻璃板。
        Vec3 start = owner.getEyePosition();
        setPos(start);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_ROLL, -18.0F);
        entityData.define(DATA_YAW, 0.0F);
        entityData.define(DATA_PITCH, 0.0F);
        entityData.define(DATA_SOLAR, true);
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
        // 按位置推进，保留生成时锁定的朝向，避免速度同步覆写旋转角。
        setDeltaMovement(x, y, z);
    }

    public float slashYaw() {
        return entityData.get(DATA_YAW);
    }

    public float slashPitch() {
        return entityData.get(DATA_PITCH);
    }

    public float slashRoll() {
        return entityData.get(DATA_ROLL);
    }

    public boolean isSolar() {
        return entityData.get(DATA_SOLAR);
    }

    public static float alphaAt(float age) {
        float fadeIn = Mth.clamp(age / 1.5F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((LIFE - age) / 3.0F, 0.0F, 1.0F);
        return fadeIn * fadeOut;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(HALF_WIDTH + 0.6d, 1.2d, HALF_WIDTH + 0.6d);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 forward = direction != null
                ? direction
                : Vec3.directionFromRotation(slashPitch(), slashYaw()).normalize();
        if (level().isClientSide) {
            if (tickCount < LIFE) {
                Vec3 right = rightAxis(forward);
                double spread = HALF_WIDTH * 0.72d;
                DustParticleOptions dust = isSolar() ? SUN_DUST : MOON_DUST;
                Vec3 leftPos = position().add(right.scale(-spread * (0.35d + random.nextDouble() * 0.65d)));
                Vec3 rightPos = position().add(right.scale(spread * (0.35d + random.nextDouble() * 0.65d)));
                level().addParticle(dust, leftPos.x, leftPos.y, leftPos.z,
                        -forward.x * 0.04, 0.01, -forward.z * 0.04);
                level().addParticle(dust, rightPos.x, rightPos.y, rightPos.z,
                        -forward.x * 0.04, 0.01, -forward.z * 0.04);
            }
            return;
        }
        if (tickCount > LIFE || direction == null || !(getOwner() instanceof Player caster)
                || caster.level() != level()) {
            discard();
            return;
        }
        Vec3 prev = position();
        Vec3 next = prev.add(forward.scale(STEP));
        if (!level().hasChunkAt(BlockPos.containing(next))) {
            discard();
            return;
        }
        HitResult blockHit = level().clip(new ClipContext(prev, next, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        Vec3 travelEnd = blockHit.getType() == HitResult.Type.MISS ? next : blockHit.getLocation();
        pierceEntities(caster, prev, travelEnd, forward);

        if (blockHit.getType() != HitResult.Type.MISS) {
            if (level() instanceof ServerLevel serverLevel) {
                DustParticleOptions dust = isSolar() ? SUN_DUST : MOON_DUST;
                serverLevel.sendParticles(dust, travelEnd.x, travelEnd.y, travelEnd.z,
                        8, 0.22, 0.22, 0.22, 0.04);
            }
            discard();
            return;
        }
        setPos(next);
        if (tickCount >= LIFE) discard();
    }

    private void pierceEntities(Player caster, Vec3 start, Vec3 end, Vec3 forward) {
        Vec3 right = rightAxis(forward);
        Vec3 up = forward.cross(right).normalize();
        double segLen = start.distanceTo(end);
        AABB sweep = new AABB(start, end).inflate(HALF_WIDTH + 0.5d, 1.15d, HALF_WIDTH + 0.5d);
        for (Entity candidate : level().getEntities(this, sweep, e -> e instanceof LivingEntity
                && e != caster && e.isAlive() && !e.isSpectator())) {
            if (hitIds.contains(candidate.getId())) continue;
            if (caster.isAlliedTo(candidate)) continue;
            if (candidate instanceof Player targetPlayer && !caster.canHarmPlayer(targetPlayer)) continue;

            Vec3 center = candidate.getBoundingBox().getCenter();
            Vec3 rel = center.subtract(start);
            double along = rel.dot(forward);
            double rad = Math.max(candidate.getBbWidth() * 0.5d, 0.35d);
            if (along < -rad || along > segLen + rad) continue;
            double lateral = Math.abs(rel.dot(right));
            double vertical = Math.abs(rel.dot(up));
            double vLimit = Math.max(0.95d, candidate.getBbHeight() * 0.5d + 0.45d);
            if (lateral > HALF_WIDTH + rad || vertical > vLimit) continue;

            Vec3 closestOnAxis = start.add(forward.scale(Mth.clamp(along, 0.0d, segLen)));
            HitResult los = level().clip(new ClipContext(closestOnAxis, center, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            if (los.getType() != HitResult.Type.MISS) continue;

            hitIds.add(candidate.getId());
            LivingEntity living = (LivingEntity) candidate;
            if (living.hurt(damageSources().indirectMagic(this, caster), CastStats.from(this).skill(DAMAGE + castLayers))) {
                living.knockback(0.35d, -forward.x, -forward.z);
                living.hurtMarked = true;
            }
        }
    }

    private static Vec3 rightAxis(Vec3 forward) {
        Vec3 flat = new Vec3(-forward.z, 0.0d, forward.x);
        if (flat.lengthSqr() < 1.0E-5d) {
            return new Vec3(1.0d, 0.0d, 0.0d);
        }
        return flat.normalize();
    }
}
