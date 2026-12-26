// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.BladeAbilityManager;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Ephemeral ice projectile: one impact, bounded lifetime, three-second freeze hold. */
public class IceBolt extends ThrowableItemProjectile {
    public static final float HIT_DAMAGE = 1.0f;
    /** Custom damage type: bypasses the hit cooldown but respects armor, shields and effects. */
    private static final ResourceKey<DamageType> ICE_BOLT_DAMAGE_KEY =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TheKerllos.MODID, "ice_bolt"));
    private static final int MAX_LIFETIME_TICKS = 200;
    private static final EntityDataAccessor<Boolean> DATA_ORBITING =
            SynchedEntityData.defineId(IceBolt.class, EntityDataSerializers.BOOLEAN);
    private static final double ORBIT_RADIUS = 2.5d;
    private static final double ORBIT_HEIGHT_OFFSET = -0.2d;
    /** Half a revolution per second at 20 TPS. */
    private static final float ORBIT_SPIN_RADIANS_PER_TICK = (float) (Math.PI / 20.0d);

    private float orbitAngle;
    private int remainingLifetime = MAX_LIFETIME_TICKS;

    public IceBolt(final EntityType<? extends IceBolt> type, final Level level) {
        super(type, level);
    }

    public IceBolt(final Level level, final LivingEntity shooter) {
        super(TheKerllos.ICE_BOLT_ENTITY.get(), shooter, level);
        setItem(new ItemStack(TheKerllos.ICE_BOLT.get()));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_ORBITING, Boolean.FALSE);
    }

    @Override
    protected Item getDefaultItem() {
        return TheKerllos.ICE_BOLT.get();
    }

    public void startOrbiting() {
        setOrbiting(true);
        this.noPhysics = true;
    }

    public void launch(final Vec3 direction) {
        setOrbiting(false);
        this.noPhysics = false;
        shoot(direction.x, direction.y, direction.z, 1.8f, 1.0f);
    }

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
        if (!level().isClientSide && --remainingLifetime <= 0) {
            discard();
            return;
        }
        if (isOrbiting()) {
            // The server owns cancellation. A client may receive the bolt before its owner.
            this.xo = getX();
            this.yo = getY();
            this.zo = getZ();
            if (!level().isClientSide) {
                if (!(getOwner() instanceof ServerPlayer owner)
                        || !BladeAbilityManager.ownsOrbitingBolt(owner, this)) {
                    discard();
                    return;
                }
                this.orbitAngle += ORBIT_SPIN_RADIANS_PER_TICK;
                setPos(owner.getX() + Math.cos(this.orbitAngle) * ORBIT_RADIUS,
                        owner.getEyeY() + ORBIT_HEIGHT_OFFSET,
                        owner.getZ() + Math.sin(this.orbitAngle) * ORBIT_RADIUS);
                setDeltaMovement(Vec3.ZERO);
            } else if (this.tickCount % 2 == 0) {
                level().addParticle(ParticleTypes.SNOWFLAKE,
                        getX() + (random.nextDouble() - 0.5d) * 0.3d,
                        getY() + (random.nextDouble() - 0.5d) * 0.3d,
                        getZ() + (random.nextDouble() - 0.5d) * 0.3d,
                        0.0d, -0.04d, 0.0d);
            }
            return;
        }
        super.tick();
        if (level().isClientSide && !isRemoved()) {
            addTrailParticles();
        }
    }

    private void addTrailParticles() {
        for (int i = 1; i <= 2; i++) {
            final double t = i / 2.0d;
            level().addParticle(ParticleTypes.SNOWFLAKE,
                    net.minecraft.util.Mth.lerp(t, this.xo, getX()),
                    net.minecraft.util.Mth.lerp(t, this.yo, getY()),
                    net.minecraft.util.Mth.lerp(t, this.zo, getZ()),
                    0.0d, 0.0d, 0.0d);
        }
    }

    @Override
    protected void onHit(final HitResult result) {
        if (!(level() instanceof ServerLevel serverLevel) || isRemoved()) {
            return;
        }
        super.onHit(result);
        final Vec3 hit = result.getLocation();
        serverLevel.sendParticles(ParticleTypes.SNOWFLAKE, hit.x, hit.y, hit.z,
                12, 0.2d, 0.2d, 0.2d, 0.1d);
        serverLevel.sendParticles(ParticleTypes.CLOUD, hit.x, hit.y, hit.z,
                4, 0.15d, 0.15d, 0.15d, 0.02d);
        discard();
    }

    @Override
    protected void onHitEntity(final EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide && result.getEntity() instanceof LivingEntity living) {
            // Ice bolts pierce the vanilla hit cooldown via the bypasses_cooldown damage-type
            // tag: the target keeps its i-frame window against every other source, so friendly
            // or third-party damage is not multiplied while the volley lands.
            if (living.hurt(new DamageSource(level().registryAccess()
                    .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ICE_BOLT_DAMAGE_KEY),
                    this, getOwner()), CastStats.from(this).projectile(living,HIT_DAMAGE,true)) && living.canFreeze()) {
                BladeAbilityManager.refreshFreeze(living,CastStats.from(this));
            }
        }
    }

    /** Transient ability projectiles must never be revived by a chunk/world reload. */
    @Override
    public boolean saveAsPassenger(final CompoundTag tag) {
        return false;
    }

    /** Old saves may still contain a previous version's persistent ice bolts. */
    @Override
    public void readAdditionalSaveData(final CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        remainingLifetime = 0;
    }
}
