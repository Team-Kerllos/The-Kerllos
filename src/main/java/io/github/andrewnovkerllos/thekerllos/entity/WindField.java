// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class WindField extends Projectile {
    private static final String VOLLEY = "thekerllos:wind_volley";
    public static final int LIMIT = 12;
    public static final int RADIUS = 5;
    private static final List<EntityType<?>> TYPES = List.of(EntityType.SNOWBALL, EntityType.ARROW,
            EntityType.SPECTRAL_ARROW, EntityType.EGG, EntityType.FIREBALL, EntityType.SMALL_FIREBALL);
    private static final EntityDataAccessor<Long> ICONS = SynchedEntityData.defineId(WindField.class, EntityDataSerializers.LONG);
    private static final DustParticleOptions JADE = new DustParticleOptions(new Vector3f(0.13F, 0.89F, 0.64F), 1.15F);
    private static final DustParticleOptions MINT = new DustParticleOptions(new Vector3f(0.7F, 1F, 0.93F), 0.85F);
    private ListTag stored = new ListTag();
    private int remaining = 200;
    private ListTag legacyTridents;

    private static final EntityDataAccessor<Float> EXTENT = SynchedEntityData.defineId(WindField.class, EntityDataSerializers.FLOAT);

    public float extent() { return entityData.get(EXTENT); }

    public void configure(CastStats stats) {
        stats.attach(this);
        entityData.set(EXTENT,stats.radius(RADIUS));
        remaining=stats.ticks("duration",200);
    }

    public WindField(EntityType<? extends WindField> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public WindField(Player player) {
        this(TheKerllos.WIND_FIELD.get(), player.level());
        setOwner(player);
        setPos(player.getBoundingBox().getCenter());
    }

    @Override protected void defineSynchedData() {
        entityData.define(EXTENT,(float)RADIUS);
        entityData.define(ICONS, 0L);
    }

    public int icon(int slot) {
        return (int) ((entityData.get(ICONS) >>> (4 * slot)) & 15);
    }

    @Override public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(extent());
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            particles();
            return;
        }
        // 旧存档中已经被捕获的三叉戟按原投掷数据放回，不交给持弓者。
        if (legacyTridents != null) {
            for (int i = 0; i < legacyTridents.size(); i++) {
                EntityType.create(legacyTridents.getCompound(i), level()).ifPresent(level()::addFreshEntity);
            }
            legacyTridents = null;
        }
        if (!(getOwner() instanceof Player player) || !player.isAlive() || player.isSpectator()
                || player.isRemoved() || player.level() != level()) {
            dissipate();
            return;
        }
        setPos(player.getBoundingBox().getCenter());
        if (stored.size() < LIMIT) {
            for (Projectile shot : level().getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(extent()))) {
                if (stored.size() == LIMIT) break;
                capture(player, shot);
            }
        }
        if (--remaining <= 0) dissipate();
    }

    public Vec3 orbit(int slot, float partial) {
        double a = (level().getGameTime() + partial) * 0.21 + slot * 2.39996;
        return new Vec3(2.3 * Math.cos(a), 0.35 + 0.65 * Math.sin(a * 2), 2.3 * Math.sin(a));
    }

    public void dissipate() {
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            for (int i = 0; i < stored.size(); i++) {
                Vec3 p = position().add(orbit(i, 0));
                server.sendParticles(JADE, p.x, p.y, p.z, 18, 0.22, 0.22, 0.22, 0.12);
                server.sendParticles(MINT, p.x, p.y, p.z, 8, 0.12, 0.12, 0.12, 0.16);
            }
            if (!stored.isEmpty()) server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.PLAYERS, 1, 0.8F);
        }
        discard();
    }

    private void capture(Player player, Projectile shot) {
        int kind = TYPES.indexOf(shot.getType()) + 1;
        if (kind == 0 || shot.isRemoved() || shot.getOwner() == player || shot.distanceToSqr(this) > extent() * extent()
                || shot.isPassenger() || shot.isVehicle() || shot instanceof AbstractArrow arrow && arrow.isNoPhysics()) return;
        if (level().clip(new ClipContext(position(), shot.position(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) return;
        // 暂存完整实体，避免环绕时触发碰撞、拾取、爆炸或忠诚返航。
        CompoundTag data = new CompoundTag();
        if (!shot.save(data) || data.getBoolean("inGround") || data.getBoolean("DealtDamage")) return;
        entityData.set(ICONS, entityData.get(ICONS) | ((long) kind << (4 * stored.size())));
        stored.add(data);
        shot.discard();
    }

    private Vec3 target(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = player.pick(96, 1, false).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e -> e.isPickable() && !e.isSpectator() && !(e instanceof Projectile), eye.distanceToSqr(end));
        return hit == null ? end : hit.getLocation();
    }

    public void release(Player player) {
        if (isRemoved() || level().isClientSide || getOwner() != player) return;
        Vec3 eye = player.getEyePosition();
        Vec3 direction = target(player).subtract(eye).normalize();
        if (direction.lengthSqr() < 0.01) direction = player.getLookAngle();
        for (int i = 0; i < stored.size(); i++) {
            CompoundTag data = stored.getCompound(i);
            data.remove("LeftOwner");
            data.remove("UUID");
            if (!(EntityType.create(data, level()).orElse(null) instanceof Projectile shot)
                    || !TYPES.contains(shot.getType())) continue;

            shot.setPos(eye);
            // setOwner 会重写箭矢的拾取权限，必须保留原箭的限制。
            AbstractArrow.Pickup pickup = shot instanceof AbstractArrow arrow ? arrow.pickup : null;
            shot.setOwner(player);
            if (shot instanceof AbstractArrow arrow) arrow.pickup = pickup;
            shot.getPersistentData().putUUID(VOLLEY, getUUID());
            shot.getPersistentData().remove("thekerllos:cast_stats");
            shot.shoot(direction.x, direction.y, direction.z, shot instanceof AbstractArrow ? 3F : 1.5F, 0);
            if (shot instanceof AbstractHurtingProjectile fire) {
                fire.xPower = direction.x * 0.1;
                fire.yPower = direction.y * 0.1;
                fire.zPower = direction.z * 0.1;
            }
            level().addFreshEntity(shot);
        }
        stored.clear();
        level().playSound(null, blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.8F, 1.4F);
        discard();
    }

    // 大火球有碰撞箱，避免同一轮齐射在施法者眼前互相引爆。
    @SubscribeEvent
    public static void volleyImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof Projectile other) {
            var source = event.getProjectile().getPersistentData();
            var target = other.getPersistentData();
            if (source.hasUUID(VOLLEY) && target.hasUUID(VOLLEY)
                    && source.getUUID(VOLLEY).equals(target.getUUID(VOLLEY))) event.setCanceled(true);
        }
    }

    private void particles() {
        for (int i = 0; i < 6; i++) {
            double angle = tickCount * 0.32 + i * Math.PI / 3;
            for (int j = 0; j < 4; j++) {
                double a = angle - j * 0.075;
                double r = extent() - j * 0.09;
                double x = Math.cos(a), z = Math.sin(a);
                level().addParticle(j == 0 ? MINT : JADE, getX() + r * x,
                        getY() + 0.4 + 0.85 * Math.sin(a * 2 + tickCount * 0.12), getZ() + r * z,
                        -z * 0.22, 0.025, x * 0.22);
                if (j == 0) level().addParticle(ParticleTypes.END_ROD, getX() + x * 2.2,
                        getY() + Math.sin(a), getZ() + z * 2.2, -z * 0.18, 0.01, x * 0.18);
            }
        }
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag captured = stored.copy();
        if (legacyTridents != null) captured.addAll(legacyTridents);
        tag.put("Captured", captured);
        tag.putInt("Remaining", remaining);
        tag.putFloat("Extent",extent());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ListTag captured = tag.getList("Captured", Tag.TAG_COMPOUND);
        stored = new ListTag();
        legacyTridents = null;
        long icons = 0;
        // 图标序号随白名单变化，从实体类型恢复，避免旧存档的鸡蛋误显示成火球。
        for (int i = 0; i < Math.min(captured.size(), LIMIT); i++) {
            CompoundTag data = captured.getCompound(i);
            var type = EntityType.byString(data.getString("id")).orElse(null);
            if (type == EntityType.TRIDENT) {
                if (legacyTridents == null) legacyTridents = new ListTag();
                legacyTridents.add(data);
            } else if (type != null && TYPES.contains(type)) {
                icons |= (long) (TYPES.indexOf(type) + 1) << (4 * stored.size());
                stored.add(data);
            }
        }
        remaining = tag.getInt("Remaining");
        if(tag.contains("Extent"))entityData.set(EXTENT,tag.getFloat("Extent"));
        entityData.set(ICONS, icons);
    }
}
