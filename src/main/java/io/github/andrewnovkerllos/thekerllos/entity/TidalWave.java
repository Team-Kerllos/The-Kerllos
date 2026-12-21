// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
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
    public static final float HALF_WIDTH = 3F;
    private static final int LIFE = 24;
    private final Set<Integer> hit = new HashSet<>();
    private Vec3 direction;
    private Vec3 origin;
    private int damage;
    private boolean surfing;

    public TidalWave(EntityType<? extends TidalWave> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public TidalWave(Player owner, int layers) {
        this(TheKerllos.TIDAL_WAVE.get(), owner.level());
        setOwner(owner);
        setYRot(owner.getYRot());
        origin = owner.position();
        direction = Vec3.directionFromRotation(0, getYRot());
        setPos(origin);
        damage = 6 + 3 * layers;
        surfing = owner.isInWaterOrBubble();
    }

    @Override
    protected void defineSynchedData() {
    }

    public static float heightAt(float age) {
        float phase = Mth.clamp(Math.min(age / 6F, (LIFE - age) / 7F), 0, 1);
        return 2.5F * phase * phase * (3 - 2 * phase);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(HALF_WIDTH + 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (tickCount < LIFE) {
                Vec3 forward = Vec3.directionFromRotation(0, getYRot());
                for (int i = 0; i < 4; i++) {
                    double side = (random.nextDouble() * 2 - 1) * HALF_WIDTH;
                    level().addParticle(ParticleTypes.SPLASH, getX() + side * forward.z,
                            getY() + heightAt(tickCount) * 0.9, getZ() - side * forward.x,
                            forward.x * 0.1, 0.07, forward.z * 0.1);
                }
            }
            return;
        }
        if (tickCount > LIFE || origin == null || !(getOwner() instanceof Player caster)
                || !caster.isAlive() || caster.level() != level()) {
            discard();
            return;
        }
        Vec3 next = origin.add(direction.scale(tickCount * 0.5));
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
        AABB area = new AABB(getX() - 3.6, getY() - 0.1, getZ() - 3.6,
                getX() + 3.6, getY() + height, getZ() + 3.6);
        for (Entity target : level().getEntities(this, area.expandTowards(direction.scale(4)), e -> e != caster
                && e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof Projectile))) {
            if (hit.contains(target.getId()) || caster.isAlliedTo(target)
                    || target instanceof Player player && !caster.canHarmPlayer(player)
                    || !intersectsFront(target)) continue;
            Vec3 center = target.getBoundingBox().getCenter();
            if (!clear(origin.add(0, 0.6, 0), center)) continue;
            if (target instanceof LivingEntity living) {
                hit.add(target.getId());
                if (living.hurt(damageSources().indirectMagic(this, caster), damage)) {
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
                    && clear(origin.add(0, 0.6, 0), Vec3.atCenterOf(pos))) {
                level().removeBlock(pos, false);
            }
        }
    }

    // 高速弹射物可能在相邻两刻间越过整个浪头，按相对速度预测穿过浪面的交点。
    private boolean intersectsFront(Entity target) {
        double radius = target.getBbWidth() * 0.5;
        if (inside(target.getX(), target.getZ(), radius)) return true;
        if (!(target instanceof Projectile) || target instanceof TidalWave) return false;
        Vec3 velocity = target.getDeltaMovement();
        double approach = velocity.dot(direction);
        if (approach >= 0) return false;
        double distance = target.position().subtract(position()).dot(direction);
        double time = distance / (0.5 - approach);
        if (time < 0 || time > 1) return false;
        Vec3 cross = target.position().add(velocity.scale(time));
        return cross.y >= getY() - radius && cross.y <= getY() + heightAt(tickCount + (float) time)
                && inside(cross.x, cross.z, radius);
    }

    private boolean inside(double x, double z, double radius) {
        double dx = x - getX(), dz = z - getZ();
        return Math.abs(dx * direction.z - dz * direction.x) <= HALF_WIDTH + radius
                && Math.abs(dx * direction.x + dz * direction.z) <= 0.55 + radius
                && (x - origin.x) * direction.x + (z - origin.z) * direction.z >= 0;
    }

    private boolean clear(Vec3 start, Vec3 end) {
        return level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }
}
