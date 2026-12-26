// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import io.github.andrewnovkerllos.thekerllos.entity.UsurperOrb;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

public final class UsurperItem extends Item {
    private static final String READY = "thekerllos:usurper_ready";
    private static final double ORB_RADIUS = 2.5;
    public static final double ACTIVE_RADIUS = 20.0;
    private static final ResourceKey<DamageType> MAGIC = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(TheKerllos.MODID, "usurper"));

    public UsurperItem() {
        super(new Properties().stacksTo(1));
    }

    private static boolean canCast(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.hasEffect(CrumbEffects.STUN.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(this) || !canCast(player) || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            UsurperOrb orb = new UsurperOrb(player);
            CastStats.of(stack).launch(orb,false);
            if (!level.addFreshEntity(orb)) return InteractionResultHolder.fail(stack);
            player.getCooldowns().addCooldown(this, 60);
            level.playSound(null, player, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.65F, 1.4F);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static DamageSource magic(Player caster, Entity direct) {
        return new DamageSource(caster.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(MAGIC), direct, caster);
    }

    private static boolean eligible(Player caster, LivingEntity target) {
        return target != caster && target.isAlive() && !target.isSpectator()
                && (!(target instanceof Player other) || caster.canHarmPlayer(other));
    }

    public static void impact(Player caster, UsurperOrb orb, Vec3 point, Entity directHit) {
        DamageSource source = magic(caster, orb);
        var stats=CastStats.from(orb);
        double radius=stats.radius(ORB_RADIUS);
        // 龙的部件可以远离本体中心。直接命中计一次，再排除本体以免范围伤害重复。
        Entity direct = directHit instanceof EnderDragonPart part ? part.parentMob : directHit;
        if (direct instanceof LivingEntity living && eligible(caster, living)
                && directHit.hurt(source, stats.projectile(living,10,false)) && living.isAlive()) {
            advanceMark(caster, living,stats);
        }
        var area = new AABB(point, point).inflate(radius);
        for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != direct && eligible(caster, e) && e.distanceToSqr(point) <= radius * radius)) {
            if (target.hurt(source, stats.projectile(target,10,false)) && target.isAlive()) advanceMark(caster, target,stats);
        }
    }

    private static void advanceMark(Player caster, LivingEntity target,CastStats stats) {
        var mark = VoidEffects.VOID_MARK.get();
        var old = target.getEffect(mark);
        int previous = old == null ? -1 : old.getAmplifier();
        int next = Math.min(3, previous + 1);
        // 先清旧实例，避免虚无之刃的长时低级标记在新标记结束后重新出现。
        if (old != null && !target.removeEffect(mark)) return;
        var updated = new MobEffectInstance(mark, stats.ticks("status",240), next, false, false, true);
        if (target instanceof WitherBoss || target instanceof EnderDragon) {
            // 两种原版首领直接拒绝 addEffect。仅对标记使用强制入口，并补发其跳过的追踪同步。
            target.forceAddEffect(updated, caster);
            if (!target.hasEffect(mark)) return;
            ((net.minecraft.server.level.ServerLevel) target.level()).getChunkSource().broadcast(target,
                    new ClientboundUpdateMobEffectPacket(target.getId(), updated));
        } else if (!target.addEffect(updated, caster)) {
            return;
        }
        if (next <= previous) return;
        switch (next) {
            case 1 -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stats.ticks("status",200), 1), caster);
                caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200), caster);
            }
            case 2 -> {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stats.ticks("status",200), 1), caster);
                caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200), caster);
            }
            case 3 -> {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, stats.ticks("status",160), 1), caster);
                caster.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1), caster);
            }
        }
    }

    public static void activate(ServerPlayer caster, ItemStack stack) {
        if (!stack.is(TheKerllos.USURPER.get()) || !canCast(caster) || remaining(caster) > 0) return;
        var mark = VoidEffects.VOID_MARK.get();
        var stats=CastStats.of(stack);
        double radius=stats.radius(ACTIVE_RADIUS);
        var targets = caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius),
                e -> eligible(caster, e) && e.distanceToSqr(caster) <= radius * radius && e.hasEffect(mark));
        if (targets.isEmpty()) {
            EquipmentManaService.notifyFailure(caster, "message.thekerllos.void_blade.no_target");
            return;
        }
        if (!EquipmentManaService.tryConsume(caster, stack, EquipmentManaRegistry.USURPER)) return;
        setCooldownEnd(caster, caster.level().getGameTime() + stats.ticks("cd",300));
        DamageSource source = magic(caster, caster);
        for (LivingEntity target : targets) {
            var effect = target.getEffect(mark);
            if (effect == null || !target.isAlive()) continue;
            int rank = effect.getAmplifier();
            // 基础和追加伤害合并结算，避免重复触发受击事件。
            float bonus = rank < 3 ? 0 : target.getType().is(Tags.EntityTypes.BOSSES) ? 25 : target.getMaxHealth() * 0.1F;
            target.hurt(source, stats.skill(10) + bonus);
            target.removeEffect(mark);
            if (!target.isAlive()) continue;
            if (rank == 1) {
                target.addEffect(new MobEffectInstance(CrumbEffects.STUN.get(), stats.ticks("status",80)), caster);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stats.ticks("status",400), 1), caster);
            } else if (rank == 2) {
                target.addEffect(new MobEffectInstance(CrumbEffects.CRUMB_FRAGILE.get(), stats.ticks("status",300), 1), caster);
            }
        }
        caster.level().playSound(null, caster, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.9F, 1.0F);
        DomainNetwork.flashWeapon(caster, 0x5050C8);
    }

    public static long remaining(Player player) {
        return Math.max(0, player.getPersistentData().getLong(READY) - player.level().getGameTime());
    }

    public static void setCooldownEnd(Player player, long end) {
        player.getPersistentData().putLong(READY, end);
        if (player instanceof ServerPlayer server) syncCooldown(server);
    }

    public static void syncCooldown(ServerPlayer player) {
        DomainNetwork.syncUsurper(player, player.getPersistentData().getLong(READY));
    }
}
