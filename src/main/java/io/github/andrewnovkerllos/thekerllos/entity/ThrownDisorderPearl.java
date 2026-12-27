// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.DisorderPearlRecallManager;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 投掷中的无序珍珠实体：落地执行与原版末影珍珠一致的传送，并登记 5 秒（100 刻）回溯传送至初始位置。
 */
public final class ThrownDisorderPearl extends ThrowableItemProjectile {
    public ThrownDisorderPearl(final EntityType<? extends ThrownDisorderPearl> type, final Level level) {
        super(type, level);
    }

    public ThrownDisorderPearl(final Level level, final LivingEntity owner) {
        super(TheKerllos.THROWN_DISORDER_PEARL.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return TheKerllos.DISORDER_PEARL.get();
    }

    @Override
    protected void onHitEntity(final EntityHitResult result) {
        super.onHitEntity(result);
        result.getEntity().hurt(damageSources().thrown(this, getOwner()), 0.0F);
    }

    @Override
    public void onHit(final HitResult result) {
        super.onHit(result);
        for (int i = 0; i < 32; ++i) {
            level().addParticle(ParticleTypes.PORTAL, getX(), getY() + random.nextDouble() * 2.0D, getZ(),
                    random.nextGaussian(), 0.0D, random.nextGaussian());
        }
        if (!level().isClientSide && !isRemoved()) {
            final Entity owner = getOwner();
            if (owner instanceof ServerPlayer player) {
                final boolean fake = player instanceof FakePlayer;
                final boolean accepting = fake
                        || (player.connection != null && player.connection.isAcceptingMessages());
                if (accepting && player.level() == level() && !player.isSleeping()
                        && player.isAlive() && !player.isSpectator()) {
                    final EntityTeleportEvent teleportEvent = new EntityTeleportEvent(player, getX(), getY(), getZ());
                    if (!MinecraftForge.EVENT_BUS.post(teleportEvent)) {
                        final ResourceKey<Level> originDim = player.level().dimension();
                        final Vec3 originPos = player.position();
                        final float originYRot = player.getYRot();
                        final float originXRot = player.getXRot();

                        final double destX = teleportEvent.getTargetX();
                        final double destY = teleportEvent.getTargetY();
                        final double destZ = teleportEvent.getTargetZ();
                        if (player.isPassenger()) {
                            player.dismountTo(destX, destY, destZ);
                        } else if (fake || player.connection == null) {
                            player.moveTo(destX, destY, destZ, player.getYRot(), player.getXRot());
                        } else {
                            player.teleportTo(destX, destY, destZ);
                        }
                        player.resetFallDistance();
                        player.hurt(damageSources().fall(), 5.0F);
                        level().playSound(null, destX, destY, destZ,
                                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                        if (player.isAlive()) {
                            DisorderPearlRecallManager.schedule(player, originDim, originPos, originYRot, originXRot);
                            // 落地触发二次传送倒计时时，将无序珍珠冷却与剩余 5 秒等待时间对齐。
                            player.getCooldowns().addCooldown(TheKerllos.DISORDER_PEARL.get(),
                                    DisorderPearlRecallManager.RECALL_DELAY_TICKS);
                        }
                    }
                }
            } else if (owner != null) {
                owner.teleportTo(getX(), getY(), getZ());
                owner.resetFallDistance();
            }
            discard();
        }
    }

    @Override
    public void tick() {
        final Entity owner = getOwner();
        if (owner instanceof ServerPlayer && !owner.isAlive()) {
            discard();
        } else {
            super.tick();
        }
    }

    @Nullable
    @Override
    public Entity changeDimension(final ServerLevel destination, final ITeleporter teleporter) {
        final Entity owner = getOwner();
        if (owner != null && owner.level().dimension() != destination.dimension()) {
            setOwner(null);
        }
        return super.changeDimension(destination, teleporter);
    }
}
