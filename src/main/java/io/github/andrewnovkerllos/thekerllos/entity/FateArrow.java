// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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

import java.util.UUID;

public final class FateArrow extends AbstractArrow {
    private final IntOpenHashSet struck = new IntOpenHashSet();
    private UUID locked;
    private float stake;

    public FateArrow(EntityType<? extends FateArrow> type, Level level) {
        super(type, level);
    }

    public FateArrow(Player player, LivingEntity target, float stake) {
        super(TheKerllos.FATE_ARROW.get(), player, player.level());
        pickup = Pickup.DISALLOWED;
        setPierceLevel((byte) 1);
        setShotFromCrossbow(true);
        setNoGravity(true);
        Vec3 aim = player.getLookAngle();
        if (target != null) {
            locked = target.getUUID();
            this.stake = stake;
            aim = target.getBoundingBox().getCenter().subtract(position());
        }
        shoot(aim.x, aim.y, aim.z, 3.9F, 0);
    }

    public static boolean validTarget(Player shooter, LivingEntity target) {
        return target != shooter && target.isAlive() && target.isPickable() && !target.isSpectator()
                && !shooter.isAlliedTo(target) && (!(target instanceof Player p) || shooter.canHarmPlayer(p));
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity target && !struck.contains(entity.getId())
                && getOwner() instanceof Player player && validTarget(player, target) && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        LivingEntity target = (LivingEntity) hit.getEntity();
        // 原版穿透循环会在同一刻重复查询，两端都须排除已命中的实体。
        if (!struck.add(target.getId()) || level().isClientSide || !(getOwner() instanceof Player player)) return;
        boolean wager = target.getUUID().equals(locked);
        float damage = wager ? 15 + target.getMaxHealth() * 0.30F : 12;
        if (!target.hurt(damageSources().arrow(this, player), damage)) return;
        if (target.isAlive()) target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1), player);
        if (!wager) return;
        locked = null;
        if (!player.isAlive()) return;
        if (target.isAlive()) {
            player.heal(stake / 2);
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
        } else {
            player.heal(stake);
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100));
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        discard();
    }

    @Override
    public void tick() {
        Vec3 start = position();
        int before = struck.size();
        super.tick();
        // 原版穿透循环命中实体后会清空本刻的方块命中结果，防止高速箭跨过后方薄墙。
        if (!level().isClientSide && !isRemoved() && struck.size() != before
                && level().clip(new ClipContext(start, position(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.BLOCK) {
            discard();
            return;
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
        if (locked != null && !level().isClientSide && getOwner() instanceof Player player && player.isAlive()) {
            locked = null;
            player.addEffect(new MobEffectInstance(VoidEffects.ANNIHILATION.get(), 300, 1));
        }
        super.remove(reason);
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }
}
