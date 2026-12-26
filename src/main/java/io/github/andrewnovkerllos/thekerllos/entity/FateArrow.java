// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class FateArrow extends AbstractArrow {
    private final IntOpenHashSet struck = new IntOpenHashSet();
    private boolean killed;
    private float stake;

    public FateArrow(EntityType<? extends FateArrow> type, Level level) {
        super(type, level);
    }

    public FateArrow(Player player, float stake) {
        super(TheKerllos.FATE_ARROW.get(), player, player.level());
        pickup = Pickup.DISALLOWED;
        setPierceLevel((byte) 1);
        setShotFromCrossbow(true);
        setNoGravity(true);
        Vec3 aim = player.getLookAngle();
        this.stake = stake;
        shoot(aim.x, aim.y, aim.z, 3.9F, 0);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return !struck.contains(entity.getId()) && getOwner() instanceof Player player
                && entity != player && (!(entity instanceof Player p) || player.canHarmPlayer(p))
                && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        Entity target = hit.getEntity();
        // 箭矢与实体接触即计入命中，无敌帧、非生物实体均不算射失。
        if (!struck.add(target.getId()) || level().isClientSide || !(getOwner() instanceof Player player)) return;
        var stats=CastStats.from(this);
        float damage = stats.projectile(target,stake>0?15:12,stake>0);
        if (stake > 0 && target instanceof LivingEntity living) damage += living.getMaxHealth() * 0.30F;
        if (!target.hurt(damageSources().arrow(this, player), damage)) return;
        if (target instanceof LivingEntity living) {
            if (!living.isAlive()) killed = true;
            else living.addEffect(new MobEffectInstance(MobEffects.WITHER, stats.ticks("status",100), 1), player);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        if (!level().isClientSide && !isRemoved()) {
            Vec3 pos = hit.getLocation();
            var cloud = new AreaEffectCloud(level(), pos.x, pos.y, pos.z);
            var stats=CastStats.from(this);
            cloud.setRadius(stats.radius(1));
            cloud.setWaitTime(0);
            cloud.setDuration(stats.ticks("duration",60));
            cloud.setParticle(TheKerllos.VOID_SMOKE.get());
            if (getOwner() instanceof LivingEntity owner) cloud.setOwner(owner);
            cloud.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(), stats.ticks("status",200), 1));
            level().addFreshEntity(cloud);
        }
        discard();
    }

    @Override
    public void tick() {
        Vec3 start = position();
        int before = struck.size();
        super.tick();
        // 原版穿透循环命中实体后会清空本刻的方块命中结果，补查后方薄墙。
        if (!level().isClientSide && !isRemoved() && struck.size() != before) {
            var wall = level().clip(new ClipContext(start, position(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            if (wall.getType() == HitResult.Type.BLOCK) {
                onHitBlock(wall);
                return;
            }
        }
        if (level().isClientSide) {
            Vec3 step = position().subtract(start).scale(0.2);
            for (int i = 0; i < 5; i++) {
                level().addParticle(TheKerllos.VOID_SMOKE.get(), start.x + step.x * i,
                        start.y + step.y * i, start.z + step.z * i, 0, 0.015, 0);
            }
        } else if (tickCount >= 24 || inGround || !level().hasChunkAt(blockPosition())) {
            discard();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        // 穿透可能先伤后杀，飞行结束时只结算一次，任一直接击杀优先。
        if (stake > 0 && !level().isClientSide && getOwner() instanceof Player player && player.isAlive()) {
            float paid = stake;
            stake = 0;
            if (killed) {
                player.heal(paid);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 2));
            } else if (!struck.isEmpty()) {
                player.heal(paid / 2);
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
            } else {
                player.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(), 300, 2));
            }
        }
        super.remove(reason);
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }
}
