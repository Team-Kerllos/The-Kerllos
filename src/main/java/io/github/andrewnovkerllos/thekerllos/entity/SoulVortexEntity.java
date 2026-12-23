// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 掌魂漩涡：收割者主动技能展开的 5 秒虚无法阵实体。
 *
 * <p>在脚下展开半径 10 格的法阵，5 秒内将范围内除施法者外的所有生物以漩涡牵引至
 * 法阵正中心上方 5 格处；5 秒结束时产生虚无魔力爆炸造成 30 点魔法伤害，随后四舍五入
 * 扣除施法者背包内 75% 的虚无魂晶，扣除不足 10 枚则赋予 10 秒湮灭 Ⅲ 与 3 秒失明。</p>
 */
public final class SoulVortexEntity extends Projectile {
    public static final int DURATION_TICKS = 100;
    public static final double RADIUS = 10.0D;
    public static final double LIFT_HEIGHT = 5.0D;
    public static final float EXPLOSION_DAMAGE = 30.0F;
    public static final int MIN_SOUL_TOLL = 10;
    public static final int PENALTY_ANNIHILATION_TICKS = 200;
    public static final int PENALTY_BLINDNESS_TICKS = 60;
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation(TheKerllos.MODID, "soul_vortex"));

    private static final DustParticleOptions VOID_DEEP = new DustParticleOptions(new Vector3f(0.16F, 0.18F, 0.78F), 1.35F);
    private static final DustParticleOptions VOID_LAVENDER = new DustParticleOptions(new Vector3f(0.55F, 0.50F, 0.96F), 1.05F);
    private static final DustParticleOptions SOUL_CYAN = new DustParticleOptions(new Vector3f(0.42F, 0.85F, 1.0F), 0.90F);

    private int elapsed;
    private final Set<UUID> captured = new LinkedHashSet<>();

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
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(RADIUS + 1.0D, LIFT_HEIGHT + 4.0D, RADIUS + 1.0D);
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
                || candidate instanceof ArmorStand) {
            return false;
        }
        return !(candidate instanceof Player other) || owner.canHarmPlayer(other);
    }

    private void pullTargets(final Player owner) {
        final Vec3 origin = position();
        final Vec3 focus = focusPoint();
        final AABB box = new AABB(
                origin.x - RADIUS, origin.y - RADIUS, origin.z - RADIUS,
                origin.x + RADIUS, origin.y + RADIUS + LIFT_HEIGHT, origin.z + RADIUS);
        final double radiusSqr = RADIUS * RADIUS;
        final double capturedKeepSqr = (RADIUS + 4.0D) * (RADIUS + 4.0D);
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

    private void detonate(final Player owner) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        final Vec3 origin = position();
        final Vec3 focus = focusPoint();
        final DamageSource source = new DamageSource(
                server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE),
                this, owner);

        final Set<LivingEntity> victims = new LinkedHashSet<>();
        for (final UUID uuid : captured) {
            final Entity entity = server.getEntity(uuid);
            if (entity instanceof LivingEntity living && isEligibleTarget(owner, living)) {
                victims.add(living);
            }
        }
        final AABB finalBox = new AABB(
                origin.x - RADIUS, origin.y - RADIUS, origin.z - RADIUS,
                origin.x + RADIUS, origin.y + RADIUS + LIFT_HEIGHT, origin.z + RADIUS);
        for (final LivingEntity living : server.getEntitiesOfClass(LivingEntity.class, finalBox)) {
            if (isEligibleTarget(owner, living)
                    && (living.distanceToSqr(origin) <= RADIUS * RADIUS
                    || living.distanceToSqr(focus) <= 3.5D * 3.5D)) {
                victims.add(living);
            }
        }

        for (final LivingEntity victim : victims) {
            if (victim.isAlive()) {
                victim.hurt(source, EXPLOSION_DAMAGE);
            }
        }

        // 虚无魔力爆炸视觉与音效（不破坏方块）。
        server.sendParticles(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(),
                focus.x, focus.y, focus.z, 48, 0.35, 0.35, 0.35, 0.65);
        server.sendParticles(TheKerllos.VOID_SMOKE.get(),
                focus.x, focus.y, focus.z, 56, 0.85, 0.85, 0.85, 0.14);
        server.sendParticles(VOID_DEEP, focus.x, focus.y, focus.z, 40, 1.4, 1.4, 1.4, 0.25);
        server.sendParticles(SOUL_CYAN, focus.x, focus.y, focus.z, 28, 1.0, 1.0, 1.0, 0.28);
        server.playSound(null, focus.x, focus.y, focus.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.15F, 0.85F);
        server.playSound(null, focus.x, focus.y, focus.z, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.75F, 1.25F);

        // 爆炸结算之后扣除背包内 75% 的虚无魂晶（四舍五入），不足 10 枚则反噬施法者。
        if (owner.isAlive() && !owner.isRemoved()) {
            deductSoulToll(owner);
        }
    }

    /** 精确计算 75% 的四舍五入值（(total * 3 + 2) / 4）。 */
    public static int roundSeventyFivePercent(final int total) {
        if (total <= 0) {
            return 0;
        }
        return (total * 3 + 2) / 4;
    }

    /** 扣除施法者背包中 75%（四舍五入）的虚无魂晶；实际扣除不足 10 枚时施加 10 秒湮灭 Ⅲ 与 3 秒失明。 */
    public static int deductSoulToll(final Player caster) {
        final Inventory inv = caster.getInventory();
        int total = 0;
        for (final ItemStack stack : inv.items) {
            if (stack.is(TheKerllos.VOID_SOUL_CRYSTAL.get())) {
                total += stack.getCount();
            }
        }
        for (final ItemStack stack : inv.offhand) {
            if (stack.is(TheKerllos.VOID_SOUL_CRYSTAL.get())) {
                total += stack.getCount();
            }
        }
        final int targetRemove = roundSeventyFivePercent(total);
        int remaining = targetRemove;
        int removed = 0;
        if (remaining > 0) {
            for (final ItemStack stack : inv.items) {
                if (remaining <= 0) break;
                if (stack.is(TheKerllos.VOID_SOUL_CRYSTAL.get())) {
                    final int take = Math.min(remaining, stack.getCount());
                    stack.shrink(take);
                    remaining -= take;
                    removed += take;
                }
            }
            for (final ItemStack stack : inv.offhand) {
                if (remaining <= 0) break;
                if (stack.is(TheKerllos.VOID_SOUL_CRYSTAL.get())) {
                    final int take = Math.min(remaining, stack.getCount());
                    stack.shrink(take);
                    remaining -= take;
                    removed += take;
                }
            }
            inv.setChanged();
        }
        if (removed < MIN_SOUL_TOLL) {
            caster.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(),
                    PENALTY_ANNIHILATION_TICKS, 2, false, false, true));
            caster.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, PENALTY_BLINDNESS_TICKS, 0));
        }
        return removed;
    }

    /** 参考风栖弦 6 臂多段漩涡粒子风格，改以虚无蓝紫与魂青色由半径 10 格旋卷上升至上方 5 格中心。 */
    private void spawnVortexParticles() {
        final double progress = Mth.clamp(tickCount / (double) DURATION_TICKS, 0.0D, 1.0D);
        // 外环 6 臂旋风（同风栖弦的 6 臂 × 4 拖尾结构，半径 10 格并带有向内切向速度）
        for (int i = 0; i < 6; i++) {
            final double baseAngle = tickCount * 0.28D + i * (Math.PI / 3.0D);
            for (int j = 0; j < 4; j++) {
                final double a = baseAngle - j * 0.095D;
                final double r = RADIUS - j * 0.35D;
                final double cos = Math.cos(a);
                final double sin = Math.sin(a);
                final double y = getY() + 0.35D + 0.75D * Math.sin(a * 2.0D + tickCount * 0.14D);
                final DustParticleOptions dust = j == 0 ? SOUL_CYAN : (j == 1 ? VOID_LAVENDER : VOID_DEEP);
                level().addParticle(dust,
                        getX() + r * cos, y, getZ() + r * sin,
                        -sin * 0.28D - cos * 0.12D, 0.06D, cos * 0.28D - sin * 0.12D);
            }
            // 内层螺旋漏斗臂：随相位自外向内盘旋升向中心上方 5 格聚能点
            final double spiralT = ((tickCount * 0.045D) + i / 6.0D) % 1.0D;
            final double funnelR = Mth.lerp(spiralT, RADIUS * 0.85D, 0.45D);
            final double funnelA = baseAngle + spiralT * Math.PI * 2.4D;
            final double fx = Math.cos(funnelA);
            final double fz = Math.sin(funnelA);
            final double fy = getY() + 0.25D + spiralT * LIFT_HEIGHT;
            level().addParticle(spiralT > 0.65D ? SOUL_CYAN : VOID_LAVENDER,
                    getX() + funnelR * fx, fy, getZ() + funnelR * fz,
                    -fz * 0.22D - fx * 0.14D, 0.10D, fx * 0.22D - fz * 0.14D);
            if (i % 2 == 0) {
                level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        getX() + funnelR * 0.75D * fx, fy, getZ() + funnelR * 0.75D * fz,
                        -fz * 0.14D - fx * 0.08D, 0.08D, fx * 0.14D - fz * 0.08D);
            }
        }
        // 上方 5 格聚能核心：随蓄力进度不断加强的虚无烟雾与魂火旋核
        final double coreAngle = tickCount * 0.45D;
        final double coreRadius = 0.65D + (1.0D - progress) * 0.75D;
        level().addParticle(TheKerllos.VOID_SMOKE.get(),
                getX() + Math.cos(coreAngle) * coreRadius,
                getY() + LIFT_HEIGHT + (level().random.nextDouble() - 0.5D) * 0.5D,
                getZ() + Math.sin(coreAngle) * coreRadius,
                -Math.sin(coreAngle) * 0.12D, 0.02D, Math.cos(coreAngle) * 0.12D);
    }

    @Override
    protected void addAdditionalSaveData(final CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Elapsed", elapsed);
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
        captured.clear();
        final ListTag list = tag.getList("Captured", Tag.TAG_INT_ARRAY);
        for (final Tag entry : list) {
            captured.add(NbtUtils.loadUUID(entry));
        }
    }
}
