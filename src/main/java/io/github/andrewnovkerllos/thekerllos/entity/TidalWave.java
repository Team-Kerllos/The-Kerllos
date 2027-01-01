// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

public final class TidalWave extends Projectile {
    public static final float HALF_WIDTH = 5F;
    private static final float MAX_HEIGHT = 7F;
    private static final double STEP = 0.5;
    private static final double HALF_DEPTH = 0.55;
    private static final int LIFE = 24;
    private final Set<Integer> hit = new HashSet<>();
    private Vec3 direction;
    private double baseY = Double.NaN;
    private int layers;
    public static final float VISUAL_SCALE = 1.75F;
    private boolean surfing;

    private static final EntityDataAccessor<Float> EXTENT = SynchedEntityData.defineId(TidalWave.class, EntityDataSerializers.FLOAT);

    public float extent() { return entityData.get(EXTENT); }

    public void configure(CastStats stats) {
        stats.attach(this);
        entityData.set(EXTENT,stats.radius(HALF_WIDTH));
    }

    public TidalWave(EntityType<? extends TidalWave> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public TidalWave(Player owner, int layers) {
        this(TheKerllos.TIDAL_WAVE.get(), owner.level());
        setOwner(owner);
        // 生成时只取一次水平朝向。发射后的转身、俯仰和升降都不影响浪头。
        setYRot(owner.getYRot());
        direction = Vec3.directionFromRotation(0, getYRot());
        baseY = owner.getY();
        setPos(owner.position());
        this.layers = layers;
        surfing = owner.isInWaterOrBubble();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(EXTENT,(float)HALF_WIDTH);
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
        // 浪头靠位置同步推进，初始速度为零。原版弹射物按速度反推朝向会覆盖生成包中的水平角。
        setDeltaMovement(x, y, z);
    }

    public static float heightAt(float age) {
        float phase = Mth.clamp(Math.min(age / 6F, (LIFE - age) / 7F), 0, 1);
        return MAX_HEIGHT * phase * phase * (3 - 2 * phase);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(extent() * VISUAL_SCALE + 1, 0, extent() * VISUAL_SCALE + 1).expandTowards(0, MAX_HEIGHT * VISUAL_SCALE, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (tickCount < LIFE) {
                Vec3 forward = Vec3.directionFromRotation(0, getYRot());
                for (int i = 0; i < 14; i++) {
                    double offset = random.nextDouble() * 2 - 1;
                    double side = offset * extent() * VISUAL_SCALE;
                    level().addParticle(ParticleTypes.SPLASH, getX() + side * forward.z,
                            getY() + heightAt(tickCount) * VISUAL_SCALE * (0.97 - 0.12 * offset * offset), getZ() - side * forward.x,
                            forward.x * 0.1, 0.07, forward.z * 0.1);
                }
            }
            return;
        }
        if (tickCount > LIFE || Double.isNaN(baseY) || !(getOwner() instanceof Player caster)
                || !caster.isAlive() || caster.level() != level()) {
            discard();
            return;
        }
        Vec3 next = new Vec3(getX() + STEP * direction.x, baseY, getZ() + STEP * direction.z);
        if (!level().hasChunkAt(BlockPos.containing(next)) || !clear(position().add(0, 0.45, 0), next.add(0, 0.45, 0))) {
            discard();
            return;
        }
        setPos(next);
        if (surfing) {
            surfing = caster.isInWaterOrBubble() && caster.distanceToSqr(this) < 4;
            if (surfing) {
                caster.setDeltaMovement(direction.x * 0.56, caster.getDeltaMovement().y * 0.5, direction.z * 0.56);
                caster.hurtMarked = true;
            }
        }
        float height = heightAt(tickCount);
        if (height < 0.1F) return;
        // 只扫描旋转后的浪面包围盒，避免沿坐标轴推进时遍历整片方形区域。
        double spanX = extent() * Math.abs(direction.z) + HALF_DEPTH * Math.abs(direction.x);
        double spanZ = extent() * Math.abs(direction.x) + HALF_DEPTH * Math.abs(direction.z);
        AABB area = new AABB(getX() - spanX, baseY, getZ() - spanZ,
                getX() + spanX, baseY + height, getZ() + spanZ);
        Vec3 front = position().add(0, Math.min(0.6, height * 0.5), 0);
        // 弹射物可能从浪顶上方斜穿。只扩展候选范围，生物仍按本刻实际浪面判断。
        AABB candidates = area.expandTowards(direction.scale(4)).inflate(0, 4, 0);
        for (Entity target : level().getEntities(this, candidates, e -> e != caster
                && e.isAlive() && !e.isSpectator() && (e instanceof Projectile
                || e instanceof LivingEntity && area.intersects(e.getBoundingBox())))) {
            if (hit.contains(target.getId()) || caster.isAlliedTo(target)
                    || target instanceof Player player && !caster.canHarmPlayer(player)
                    || !intersectsFront(target)) continue;
            Vec3 center = target.getBoundingBox().getCenter();
            if (!clear(front, center)) continue;
            if (target instanceof LivingEntity living) {
                hit.add(target.getId());
                if (layers > 0) {
                    living.addEffect(new MobEffectInstance(CrumbEffects.DISSOLUTION.get(), 200, layers - 1), caster);
                }
                if (living.hurt(damageSources().indirectMagic(this, caster), CastStats.from(this).skill(6 + 3 * layers))) {
                    living.knockback(1.35, -direction.x, -direction.z);
                    living.hurtMarked = true;
                }
            } else if (target instanceof Projectile projectile && !(projectile instanceof TidalWave)) {
                Vec3 velocity = projectile.getDeltaMovement();
                double approach = velocity.dot(direction);
                if (approach >= 0) continue;
                hit.add(target.getId());
                Vec3 reflected = velocity.subtract(direction.scale(2 * approach));
                projectile.setDeltaMovement(reflected);
                projectile.hurtMarked = true;
                if (projectile instanceof AbstractHurtingProjectile ball) {
                    Vec3 power = reflected.normalize().scale(0.1);
                    ball.xPower = power.x;
                    ball.yPower = power.y;
                    ball.zPower = power.z;
                }
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(area.minX), Mth.floor(area.minY), Mth.floor(area.minZ),
                Mth.floor(area.maxX), Mth.floor(area.maxY), Mth.floor(area.maxZ))) {
            if (inside(pos.getX() + 0.5, pos.getZ() + 0.5, 0.25) && level().hasChunkAt(pos)
                    && level().getBlockState(pos).is(BlockTags.FIRE) && caster.mayInteract(level(), pos)
                    && clear(front, Vec3.atCenterOf(pos))) {
                level().removeBlock(pos, false);
            }
        }
    }

    // 高速弹射物可能在相邻两刻间越过整个浪头，按相对速度预测穿过浪面的交点。
    private boolean intersectsFront(Entity target) {
        double radius = target.getBbWidth() * 0.5;
        if (inside(target.getX(), target.getZ(), radius)
                && target.getBoundingBox().maxY > baseY
                && target.getBoundingBox().minY < baseY + heightAt(tickCount)) return true;
        if (!(target instanceof Projectile) || target instanceof TidalWave) return false;
        Vec3 velocity = target.getDeltaMovement();
        double approach = velocity.dot(direction);
        if (approach >= 0) return false;
        double distance = target.position().subtract(position()).dot(direction);
        double time = distance / (STEP - approach);
        if (time < 0 || time > 1) return false;
        Vec3 cross = target.position().add(velocity.scale(time));
        return cross.y >= getY() - radius && cross.y <= getY() + heightAt(tickCount + (float) time)
                && inside(cross.x, cross.z, radius) && clear(target.position(), cross);
    }

    private boolean inside(double x, double z, double radius) {
        double dx = x - getX(), dz = z - getZ();
        return Math.abs(dx * direction.z - dz * direction.x) <= extent() + radius
                && Math.abs(dx * direction.x + dz * direction.z) <= HALF_DEPTH + radius;
    }

    private boolean clear(Vec3 start, Vec3 end) {
        return level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }
}
