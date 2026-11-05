// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;

/**
 * Ice Bolt projectile. While orbiting it circles its owner and ignores physics;
 * once launched it flies normally and chills whatever it hits. A hit deals one
 * heart-half of damage and freezes the target for one second.
 */
public class IceBolt extends ThrowableItemProjectile {
    /** Freeze progress applied on hit; thaws out over about one second. */
    public static final int HIT_FREEZE_TICKS = 20;
    /** Damage dealt on hit (half a heart). */
    public static final float HIT_DAMAGE = 1.0f;

    private static final EntityDataAccessor<Boolean> DATA_ORBITING =
            SynchedEntityData.defineId(IceBolt.class, EntityDataSerializers.BOOLEAN);
    private static final double ORBIT_RADIUS = 2.5d;
    private static final double ORBIT_HEIGHT_OFFSET = -0.2d;
    /** Orbit spin speed in radians per tick (about 0.5 revolutions per second). */
    private static final float ORBIT_SPIN_RADIANS_PER_TICK = 0.2f;

    private float orbitAngle;

    public IceBolt(final EntityType<? extends IceBolt> type, final Level level) {
        super(type, level);
    }

    public IceBolt(final Level level, final LivingEntity shooter) {
        super(TheKerllos.ICE_BOLT_ENTITY.get(), shooter, level);
        setItem(new net.minecraft.world.item.ItemStack(TheKerllos.ICE_BOLT.get()));
    }

    @Override
    protected void defineSynchedData() {
        // Super defines the rendered item stack data; without it the client crashes on render.
        super.defineSynchedData();
        this.entityData.define(DATA_ORBITING, Boolean.FALSE);
    }

    @Override
    protected Item getDefaultItem() {
        return TheKerllos.ICE_BOLT.get();
    }

    /** Puts the bolt into its owner-following orbit; physics are disabled while orbiting. */
    public void startOrbiting() {
        setOrbiting(true);
        this.noPhysics = true;
    }

    /** Releases the bolt along the given direction and re-enables physics. */
    public void launch(final Vec3 direction) {
        setOrbiting(false);
        this.noPhysics = false;
        shoot(direction.x, direction.y, direction.z, 1.8f, 1.0f);
    }

    /** Sets the starting orbit angle so several bolts can be spread evenly. */
    public void setOrbitPhase(final float angle) {
        this.orbitAngle = angle;
    }

    public boolean isOrbiting() {
        return this.entityData.get(DATA_ORBITING);
    }

    private void setOrbiting(final boolean orbiting) {
        this.entityData.set(DATA_ORBITING, orbiting);
    }

    @Override
    public void tick() {
        if (isOrbiting()) {
            if (getOwner() instanceof LivingEntity owner && owner.isAlive()) {
                // Refresh render-lerp anchors on both sides; skipping the normal tick
                // leaves them stale, which makes the client flicker between positions.
                this.xo = this.getX();
                this.yo = this.getY();
                this.zo = this.getZ();
                if (!level().isClientSide) {
                    this.orbitAngle += ORBIT_SPIN_RADIANS_PER_TICK;
                    setPos(owner.getX() + Math.cos(this.orbitAngle) * ORBIT_RADIUS,
                            owner.getEyeY() + ORBIT_HEIGHT_OFFSET,
                            owner.getZ() + Math.sin(this.orbitAngle) * ORBIT_RADIUS);
                    setDeltaMovement(Vec3.ZERO);
                } else if (this.tickCount % 2 == 0) {
                    // Sparse ice-chip particles drifting off each orbiting bolt.
                    level().addParticle(ParticleTypes.SNOWFLAKE,
                            getX() + (Math.random() - 0.5d) * 0.3d,
                            getY() + (Math.random() - 0.5d) * 0.3d,
                            getZ() + (Math.random() - 0.5d) * 0.3d,
                            0.0d, -0.04d, 0.0d);
                }
            } else {
                discard();
            }
            return;
        }
        super.tick();
        if (level().isClientSide) {
            addTrailParticles();
        }
    }

    /** Light snowflake trail sampled along the movement since last tick. */
    private void addTrailParticles() {
        for (int i = 1; i <= 2; i++) {
            final double t = i / 2.0d;
            level().addParticle(ParticleTypes.SNOWFLAKE,
                    net.minecraft.util.Mth.lerp(t, this.xo, this.getX()),
                    net.minecraft.util.Mth.lerp(t, this.yo, this.getY()),
                    net.minecraft.util.Mth.lerp(t, this.zo, this.getZ()),
                    0.0d, 0.0d, 0.0d);
        }
    }

    /** Snow burst wherever the bolt lands, on any hit type. */
    @Override
    protected void onHit(final net.minecraft.world.phys.HitResult result) {
        super.onHit(result);
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(),
                    12, 0.2d, 0.2d, 0.2d, 0.1d);
            serverLevel.sendParticles(ParticleTypes.CLOUD, getX(), getY(), getZ(),
                    4, 0.15d, 0.15d, 0.15d, 0.02d);
        }
    }

    @Override
    protected void onHitEntity(final EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide && result.getEntity() instanceof LivingEntity living) {
            living.hurt(damageSources().thrown(this, getOwner()), HIT_DAMAGE);
            living.setTicksFrozen(HIT_FREEZE_TICKS);
        }
    }

    @Override
    public void addAdditionalSaveData(final CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Orbiting", isOrbiting());
        tag.putFloat("OrbitAngle", this.orbitAngle);
    }

    @Override
    public void readAdditionalSaveData(final CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setOrbiting(tag.getBoolean("Orbiting"));
        this.orbitAngle = tag.getFloat("OrbitAngle");
        this.noPhysics = isOrbiting();
    }
}
