// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.UsurperItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class UsurperOrb extends ThrowableItemProjectile {
    public static final float SPEED = 2.4F;

    public UsurperOrb(EntityType<? extends UsurperOrb> type, Level level) {
        super(type, level);
    }

    public UsurperOrb(Player player) {
        super(TheKerllos.USURPER_ORB_ENTITY.get(), player, player.level());
        var look = player.getLookAngle();
        shoot(look.x, look.y, look.z, SPEED, 0);
    }

    @Override protected Item getDefaultItem() {
        return TheKerllos.USURPER_ORB.get();
    }

    @Override protected float getGravity() {
        return 0;
    }

    @Override public void tick() {
        if (!level().isClientSide && (tickCount >= 60 || !level().hasChunkAt(blockPosition()))) {
            discard();
            return;
        }
        double x = getX(), y = getY(), z = getZ();
        super.tick();
        if (level().isClientSide && !isRemoved()) {
            // 沿实际飞行段均匀铺烟，寿命仅 7 刻，远处降低密度。
            int samples = level().hasNearbyAlivePlayer(x, y, z, 24) ? 18 : 6;
            for (int i = 0; i < samples; i++) {
                double t = (i + random.nextDouble()) / samples;
                level().addParticle(TheKerllos.USURPER_SMOKE.get(),
                        x + (getX() - x) * t + random.nextGaussian() * 0.07,
                        y + (getY() - y) * t + random.nextGaussian() * 0.07,
                        z + (getZ() - z) * t + random.nextGaussian() * 0.07, 0, 0.015, 0);
            }
        }
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel server) || isRemoved()) return;
        var point = hit.getLocation();
        if (getOwner() instanceof Player caster && caster.isAlive() && !caster.isSpectator()) {
            UsurperItem.impact(caster, this, point, hit instanceof EntityHitResult entity ? entity.getEntity() : null);
        }
        server.sendParticles(TheKerllos.USURPER_SMOKE.get(), point.x, point.y, point.z, 24, 0.3, 0.3, 0.3, 0.04);
        discard();
    }
}
