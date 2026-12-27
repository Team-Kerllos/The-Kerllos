// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 掌魂漩涡：收割者主动技能展开的 5 秒虚无法阵实体。
 *
 * <p>在脚下展开半径 15 格的法阵，5 秒内将范围内除施法者外的所有生物以漩涡牵引至
 * 法阵正中心上方 5 格处；中心升起超高密度湮灭虚无发光螺旋粒子，聚集点周围生成三层
 * 随机倾角、半径各不相同的环绕发光粒子轨道；5 秒结束时产生虚无魔力爆炸造成 50 点魔法伤害，
 * 并直接无条件赋予施法者 10 秒湮灭 Ⅰ。</p>
 */
public final class SoulVortexEntity extends Projectile {
    public static final int DURATION_TICKS = 100;
    public static final double RADIUS = 15.0D;
    public static final double CAPTURED_KEEP_RADIUS = RADIUS + 4.0D;
    public static final double LIFT_HEIGHT = 5.0D;
    public static final float EXPLOSION_DAMAGE = 50.0F;
    public static final int PENALTY_ANNIHILATION_TICKS = 200;
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation(TheKerllos.MODID, "soul_vortex"));

    private static final DustParticleOptions VOID_DEEP = new DustParticleOptions(new Vector3f(0.16F, 0.18F, 0.78F), 1.35F);
    private static final DustParticleOptions VOID_LAVENDER = new DustParticleOptions(new Vector3f(0.55F, 0.50F, 0.96F), 1.05F);
    private static final DustParticleOptions SOUL_CYAN = new DustParticleOptions(new Vector3f(0.42F, 0.85F, 1.0F), 0.90F);

    private record OrbitRing(double radius, Vec3 axisU, Vec3 axisV, double speedRad, double phaseOffset, int samplesPerTick) {
    }

    private int elapsed;
    private final Set<UUID> captured = new LinkedHashSet<>();
    private OrbitRing[] clientOrbits;

    private static final EntityDataAccessor<Float> EXTENT = SynchedEntityData.defineId(SoulVortexEntity.class, EntityDataSerializers.FLOAT);

    public float extent() { return entityData.get(EXTENT); }

    public void configure(CastStats stats) {
        stats.attach(this);
        entityData.set(EXTENT,stats.radius(RADIUS));
    }

    public SoulVortexEntity(final EntityType<? extends SoulVortexEntity> type, final Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SoulVortexEntity(final Player caster) {
        this(TheKerllos.SOUL_VORTEX.get(), caster.level());
        setOwner(caster);
        setPos(caster.getX(), caster.getY(), caster.getZ());
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(EXTENT,(float)RADIUS);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(extent() + 1.0D, LIFT_HEIGHT + 5.0D, extent() + 1.0D);
    }

    @Override
    public void lerpMotion(final double x, final double y, final double z) {
        // 锚定在施法落点，不受速度同步影响。
    }

    public Vec3 focusPoint() {
        return new Vec3(getX(), getY() + LIFT_HEIGHT, getZ());
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            spawnVortexParticles();
            return;
        }
        if (!(getOwner() instanceof Player owner) || owner.isRemoved() || !owner.isAlive()
                || owner.level() != level()) {
            discard();
            return;
        }
        pullTargets(owner);
        if (elapsed % 20 == 0 && elapsed < DURATION_TICKS) {
            level().playSound(null, getX(), getY() + LIFT_HEIGHT * 0.5D, getZ(),
                    SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.65F, 0.75F + elapsed * 0.004F);
        }
        elapsed++;
        if (elapsed >= DURATION_TICKS) {
            detonate(owner);
            discard();
        }
    }

    public static boolean isEligibleTarget(final Player owner, final LivingEntity candidate) {
        if (candidate == owner || !candidate.isAlive() || candidate.isSpectator()
                || candidate instanceof ArmorStand || owner.isAlliedTo(candidate)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable) {
            final UUID petOwnerId = ownable.getOwnerUUID();
            if (petOwnerId != null && (owner.getUUID().equals(petOwnerId)
                    || (ownable.getOwner() != null && owner.isAlliedTo(ownable.getOwner())))) {
                return false;
            }
        }
        return !(candidate instanceof Player other) || owner.canHarmPlayer(other);
    }

    private void pullTargets(final Player owner) {
        final Vec3 origin = position();
        final Vec3 focus = focusPoint();
        final AABB box = new AABB(
                origin.x - extent(), origin.y - extent(), origin.z - extent(),
                origin.x + extent(), origin.y + extent() + LIFT_HEIGHT, origin.z + extent());
        final double radiusSqr = extent() * extent();
        final double capturedKeepSqr = (extent()+4.0D) * (extent()+4.0D);
        if (level() instanceof ServerLevel server && !captured.isEmpty()) {
            captured.removeIf(uuid -> {
                final Entity entity = server.getEntity(uuid);
                return !(entity instanceof LivingEntity living)
                        || !isEligibleTarget(owner, living)
                        || living.distanceToSqr(origin.x, origin.y, origin.z) > capturedKeepSqr;
            });
        }
        for (final LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isEligibleTarget(owner, target)) {
                continue;
            }
            final double distToOriginSqr = target.distanceToSqr(origin.x, origin.y, origin.z);
            final boolean alreadyCaptured = captured.contains(target.getUUID());
            if (distToOriginSqr > radiusSqr && !(alreadyCaptured && distToOriginSqr <= capturedKeepSqr)) {
                continue;
            }
            captured.add(target.getUUID());
            applyVortexForce(target, origin, focus);
        }
    }

    private static void applyVortexForce(final LivingEntity target, final Vec3 origin, final Vec3 focus) {
        final Vec3 center = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        final Vec3 toFocus = focus.subtract(center);
        final double dist = toFocus.length();

        final double hx = center.x - origin.x;
        final double hz = center.z - origin.z;
        final double hDist = Math.hypot(hx, hz);
        final double tx = hDist > 1.0E-4D ? -hz / hDist : 0.0D;
        final double tz = hDist > 1.0E-4D ? hx / hDist : 0.0D;

        final Vec3 velocity;
        if (dist > 1.2D) {
            final double pullSpeed = Mth.clamp(0.30D + dist * 0.05D, 0.30D, 0.78D);
            final Vec3 pull = toFocus.normalize().scale(pullSpeed);
            final double swirlSpeed = Mth.clamp(hDist * 0.09D, 0.16D, 0.44D);
            final Vec3 desired = new Vec3(pull.x + tx * swirlSpeed, pull.y + 0.09D, pull.z + tz * swirlSpeed);
            velocity = target.getDeltaMovement().scale(0.30D).add(desired.scale(0.70D));
        } else {
            velocity = new Vec3(
                    toFocus.x * 0.35D + tx * 0.14D,
                    toFocus.y * 0.35D + 0.04D,
                    toFocus.z * 0.35D + tz * 0.14D);
        }
        target.setDeltaMovement(velocity);
        target.fallDistance = 0.0F;
        target.hurtMarked = true;
    }

    /** 掌魂漩涡结束时的无条件反噬：赋予施法者 10 秒湮灭 Ⅰ。 */
    public static void applyBacklash(final Player caster) {
        caster.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(),
                PENALTY_ANNIHILATION_TICKS, 0, false, false, true));
    }

    private void detonate(final Player owner) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        final Vec3 origin = position();
        final Vec3 focus = focusPoint();
        final DamageSource source = new DamageSource(
                server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE),
                this, owner);

        final double capturedKeepSqr = (extent()+4.0D) * (extent()+4.0D);
        final Set<LivingEntity> victims = new LinkedHashSet<>();
        for (final UUID uuid : captured) {
            final Entity entity = server.getEntity(uuid);
            if (entity instanceof LivingEntity living && isEligibleTarget(owner, living)
                    && (living.distanceToSqr(origin) <= capturedKeepSqr
                    || living.distanceToSqr(focus) <= 6.0D * 6.0D)) {
                victims.add(living);
            }
        }
        final AABB finalBox = new AABB(
                origin.x - extent(), origin.y - extent(), origin.z - extent(),
                origin.x + extent(), origin.y + extent() + LIFT_HEIGHT, origin.z + extent());
        for (final LivingEntity living : server.getEntitiesOfClass(LivingEntity.class, finalBox)) {
            if (isEligibleTarget(owner, living)
                    && (living.distanceToSqr(origin) <= extent() * extent()
                    || living.distanceToSqr(focus) <= 3.5D * 3.5D)) {
                victims.add(living);
            }
        }

        for (final LivingEntity victim : victims) {
            if (victim.isAlive()) {
                victim.hurt(source, CastStats.from(this).skill(EXPLOSION_DAMAGE));
            }
        }

        // 虚无魔力爆炸视觉与音效（不破坏方块）。
        server.sendParticles(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(),
                focus.x, focus.y, focus.z, 64, 0.45, 0.45, 0.45, 0.72);
        server.sendParticles(TheKerllos.VOID_SMOKE.get(),
                focus.x, focus.y, focus.z, 56, 0.85, 0.85, 0.85, 0.14);
        server.sendParticles(VOID_DEEP, focus.x, focus.y, focus.z, 40, 1.4, 1.4, 1.4, 0.25);
        server.sendParticles(SOUL_CYAN, focus.x, focus.y, focus.z, 28, 1.0, 1.0, 1.0, 0.28);
        server.playSound(null, focus.x, focus.y, focus.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.15F, 0.85F);
        server.playSound(null, focus.x, focus.y, focus.z, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.75F, 1.25F);

        // 结束结算后直接无条件赋予施法者 10 秒湮灭 Ⅰ。
        if (owner.isAlive() && !owner.isRemoved()) {
            applyBacklash(owner);
        }
    }

    /** 基于当前法阵实体 UUID 确定性生成三层随机倾角且半径各不相同的环绕轨道。 */
    private OrbitRing[] ensureOrbits() {
        if (clientOrbits != null) {
            return clientOrbits;
        }
        final UUID id = getUUID();
        final Random rng = new Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        final double[] baseRadii = {1.35D, 2.35D, 3.55D};
        final double[] radiusJitter = {0.32D, 0.45D, 0.65D};
        final double[] speeds = {0.34D, -0.25D, 0.19D};
        final int[] samples = {10, 12, 14};
        final OrbitRing[] rings = new OrbitRing[3];
        final Vec3 worldUp = new Vec3(0.0D, 1.0D, 0.0D);
        final Vec3 altRef = new Vec3(1.0D, 0.0D, 0.0D);
        for (int k = 0; k < 3; k++) {
            final double radius = baseRadii[k] + rng.nextDouble() * radiusJitter[k];
            // 每层轨道选取彼此错开的随机倾角（24°~78°）与方位角，形成立体交叉的三层轨道。
            final double tilt = Math.toRadians(24.0D + rng.nextDouble() * 54.0D);
            final double azimuth = Math.toRadians(k * 120.0D + rng.nextDouble() * 95.0D);
            final Vec3 normal = new Vec3(
                    Math.sin(tilt) * Math.cos(azimuth),
                    Math.cos(tilt),
                    Math.sin(tilt) * Math.sin(azimuth)).normalize();
            final Vec3 ref = Math.abs(normal.y) > 0.95D ? altRef : worldUp;
            final Vec3 axisU = ref.cross(normal).normalize();
            final Vec3 axisV = normal.cross(axisU).normalize();
            rings[k] = new OrbitRing(radius, axisU, axisV, speeds[k], rng.nextDouble() * Math.PI * 2.0D, samples[k]);
        }
        clientOrbits = rings;
        return rings;
    }

    /**
     * 掌魂漩涡客户端粒子：
     * 1) 法阵中心环状超高密度螺旋上升的湮灭虚无发光粒子；
     * 2) 以正中心上方 5 格聚集点为中心的三层随机倾角、半径各异的环绕发光粒子轨道；
     * 3) 参考风栖弦的 6 臂外环旋风与漏斗牵引粒子。
     */
    private void spawnVortexParticles() {
        final double cx = getX();
        final double cy = getY();
        final double cz = getZ();
        // 远处按距离降频与降密，避免多法阵叠加或远距观察时打满客户端粒子预算。
        if (!level().hasNearbyAlivePlayer(cx, cy, cz, 56.0D)) {
            return;
        }
        final boolean close = level().hasNearbyAlivePlayer(cx, cy, cz, 26.0D);
        if (!close && (tickCount & 1) != 0) {
            return;
        }
        final int stride = close ? 1 : 2;
        final double fyCore = cy + LIFT_HEIGHT;

        // 1. 法阵中心环状超高密度螺旋上升虚无发光粒子（与湮灭效果同款发光粒子）
        final int helixArms = 6;
        final int heightLayers = 6;
        final double baseSpin = tickCount * 0.34D;
        for (int arm = 0; arm < helixArms; arm += stride) {
            final double armOffset = arm * (Math.PI * 2.0D / helixArms);
            for (int layer = 0; layer < heightLayers; layer += stride) {
                final double t = ((layer + (tickCount * 0.18D)) % heightLayers) / (double) heightLayers;
                final double angle = baseSpin + armOffset + t * Math.PI * 3.2D;
                final double ringR = Mth.lerp(t, 2.25D, 0.95D) + 0.14D * Math.sin(angle * 2.0D);
                final double cos = Math.cos(angle);
                final double sin = Math.sin(angle);
                final double px = cx + ringR * cos;
                final double py = cy + 0.15D + t * (LIFT_HEIGHT - 0.15D);
                final double pz = cz + ringR * sin;
                level().addParticle(TheKerllos.ANNIHILATION_PARTICLE.get(), px, py, pz, 0.0D, 0.0D, 0.0D);
            }
            // 同款发光粒子附带切向+上升初速，强化中心高速螺旋升腾流线
            final double fastT = ((tickCount * 0.09D) + arm / (double) helixArms) % 1.0D;
            final double fastAngle = baseSpin * 1.35D + armOffset + fastT * Math.PI * 3.6D;
            final double fastR = Mth.lerp(fastT, 2.40D, 0.80D);
            final int dupLimit = close ? 2 : 1;
            for (int dup = 0; dup < dupLimit; dup++) {
                final double a = fastAngle - dup * 0.16D;
                final double c = Math.cos(a);
                final double s = Math.sin(a);
                level().addParticle(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(),
                        cx + fastR * c, cy + 0.20D + fastT * LIFT_HEIGHT, cz + fastR * s,
                        -s * 0.24D - c * 0.05D, 0.24D, c * 0.24D - s * 0.05D);
            }
        }

        // 2. 以目标聚集点 (cx, cy + 5, cz) 为中心的三层随机倾角、半径各不相同的环绕发光粒子轨道
        final OrbitRing[] orbits = ensureOrbits();
        for (final OrbitRing orbit : orbits) {
            final double headAngle = orbit.phaseOffset() + tickCount * orbit.speedRad();
            final double step = (Math.PI * 2.0D) / orbit.samplesPerTick();
            final double dir = orbit.speedRad() >= 0.0D ? 1.0D : -1.0D;
            final double tangentSpeed = 0.16D * dir;
            for (int s = 0; s < orbit.samplesPerTick(); s += stride) {
                final double a = headAngle + s * step;
                final double cos = Math.cos(a);
                final double sin = Math.sin(a);
                final double ox = orbit.axisU().x * cos + orbit.axisV().x * sin;
                final double oy = orbit.axisU().y * cos + orbit.axisV().y * sin;
                final double oz = orbit.axisU().z * cos + orbit.axisV().z * sin;
                // 轨道切线方向，附加微量抬升抵消粒子轻微重力，使三层立体光环清晰稳定。
                final double tx = (-orbit.axisU().x * sin + orbit.axisV().x * cos) * tangentSpeed;
                final double ty = (-orbit.axisU().y * sin + orbit.axisV().y * cos) * tangentSpeed + 0.032D;
                final double tz = (-orbit.axisU().z * sin + orbit.axisV().z * cos) * tangentSpeed;
                level().addParticle(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(),
                        cx + ox * orbit.radius(),
                        fyCore + oy * orbit.radius(),
                        cz + oz * orbit.radius(),
                        tx, ty, tz);
            }
        }

        // 3. 外环 6 臂旋风（参考风栖弦的 6 臂多段拖尾结构）
        for (int i = 0; i < 6; i += stride) {
            final double baseAngle = tickCount * 0.28D + i * (Math.PI / 3.0D);
            for (int j = 0; j < 4; j += stride) {
                final double a = baseAngle - j * 0.095D;
                final double r = extent() - j * 0.35D;
                final double cos = Math.cos(a);
                final double sin = Math.sin(a);
                final double y = cy + 0.35D + 0.75D * Math.sin(a * 2.0D + tickCount * 0.14D);
                final DustParticleOptions dust = j == 0 ? SOUL_CYAN : (j == 1 ? VOID_LAVENDER : VOID_DEEP);
                level().addParticle(dust,
                        cx + r * cos, y, cz + r * sin,
                        -sin * 0.28D - cos * 0.12D, 0.06D, cos * 0.28D - sin * 0.12D);
            }
            if (i % 2 == 0) {
                final double spiralT = ((tickCount * 0.045D) + i / 6.0D) % 1.0D;
                final double funnelR = Mth.lerp(spiralT, extent() * 0.82D, 1.2D);
                final double funnelA = baseAngle + spiralT * Math.PI * 2.4D;
                final double fx = Math.cos(funnelA);
                final double fz = Math.sin(funnelA);
                level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        cx + funnelR * fx, cy + 0.25D + spiralT * LIFT_HEIGHT, cz + funnelR * fz,
                        -fz * 0.14D - fx * 0.08D, 0.08D, fx * 0.14D - fz * 0.08D);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(final CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Elapsed", elapsed);
        tag.putFloat("Extent", extent());
        final ListTag list = new ListTag();
        for (final UUID uuid : captured) {
            list.add(NbtUtils.createUUID(uuid));
        }
        tag.put("Captured", list);
    }

    @Override
    protected void readAdditionalSaveData(final CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        elapsed = Mth.clamp(tag.getInt("Elapsed"), 0, DURATION_TICKS);
        if (tag.contains("Extent")) {
            final float savedExtent = tag.getFloat("Extent");
            if (Float.isFinite(savedExtent) && savedExtent >= 0.0F) {
                entityData.set(EXTENT, savedExtent);
            }
        } else {
            entityData.set(EXTENT, CastStats.from(this).radius(RADIUS));
        }
        captured.clear();
        final ListTag list = tag.getList("Captured", Tag.TAG_INT_ARRAY);
        for (final Tag entry : list) {
            captured.add(NbtUtils.loadUUID(entry));
        }
    }
}
