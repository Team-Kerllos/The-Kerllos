// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * 装着木棍翅膀的猪咪高空坠落激活试炼：
 * 玩家在建筑高度上限附近（maxBuildHeight - 1 及以上）丢出单个物品，
 * 令其不间断落至世界最底层（minBuildHeight + 1.25 及以下），即激活为飞天猪咪并自动返还。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class PigmeeWingActivation {
    private static final String TRIAL_TAG = "thekerllos_wing_trial";

    private PigmeeWingActivation() {
    }

    public static void onRelocated(final Entity entity) {
        if (!(entity instanceof ItemEntity) || entity.level().isClientSide) {
            return;
        }
        final CompoundTag data = entity.getPersistentData();
        if (data.contains(TRIAL_TAG, CompoundTag.TAG_COMPOUND)
                && !data.getCompound(TRIAL_TAG).getBoolean("Complete")) {
            data.remove(TRIAL_TAG);
        }
    }

    public static void beforeItemTick(final ItemEntity itemEntity) {
        if (itemEntity.level().isClientSide
                || !itemEntity.getPersistentData().contains(TRIAL_TAG, CompoundTag.TAG_COMPOUND)) {
            return;
        }
        final CompoundTag trial = itemEntity.getPersistentData().getCompound(TRIAL_TAG);
        if (!trial.getBoolean("Complete")) {
            final Vec3 expected = new Vec3(trial.getDouble("X"), trial.getDouble("Y"), trial.getDouble("Z"));
            if (itemEntity.position().distanceToSqr(expected) > 1.0e-6d) {
                itemEntity.getPersistentData().remove(TRIAL_TAG);
            }
        }
    }

    @SubscribeEvent
    public static void onToss(final ItemTossEvent event) {
        final ItemEntity itemEntity = event.getEntity();
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        startTrialIfEligible(itemEntity, player);
    }

    /** 供 ItemTossEvent 与 GameTest 调用的试炼启动入口。 */
    public static boolean startTrialIfEligible(final ItemEntity itemEntity, final ServerPlayer player) {
        final ItemStack stack = itemEntity.getItem();
        if (!stack.is(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get())
                || stack.getCount() != 1
                || itemEntity.getY() < itemEntity.level().getMaxBuildHeight() - 1) {
            return false;
        }
        final CompoundTag trial = new CompoundTag();
        trial.putUUID("Player", player.getUUID());
        trial.putString("Dimension", itemEntity.level().dimension().location().toString());
        rememberPosition(trial, itemEntity);
        itemEntity.getPersistentData().put(TRIAL_TAG, trial);
        itemEntity.setThrower(player.getUUID());
        return true;
    }

    public static boolean hasActiveTrial(final ItemEntity itemEntity) {
        return itemEntity.getPersistentData().contains(TRIAL_TAG, CompoundTag.TAG_COMPOUND)
                && !itemEntity.getPersistentData().getCompound(TRIAL_TAG).getBoolean("Complete");
    }

    public static void onItemTick(final ItemEntity itemEntity) {
        if (itemEntity.isRemoved()
                || !(itemEntity.level() instanceof ServerLevel serverLevel)
                || !itemEntity.getPersistentData().contains(TRIAL_TAG, CompoundTag.TAG_COMPOUND)) {
            return;
        }
        final CompoundTag trial = itemEntity.getPersistentData().getCompound(TRIAL_TAG);
        if (!trial.hasUUID("Player")) {
            itemEntity.getPersistentData().remove(TRIAL_TAG);
            return;
        }
        if (trial.getBoolean("Complete")) {
            returnToThrower(itemEntity, serverLevel, trial.getUUID("Player"));
            return;
        }

        final Vec3 prev = new Vec3(trial.getDouble("X"), trial.getDouble("Y"), trial.getDouble("Z"));
        if (!itemEntity.getItem().is(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get())
                || !serverLevel.dimension().location().toString().equals(trial.getString("Dimension"))
                || itemEntity.position().distanceToSqr(prev) > 64.0d) {
            itemEntity.getPersistentData().remove(TRIAL_TAG);
            return;
        }

        if (itemEntity.getY() <= serverLevel.getMinBuildHeight() + 1.25d) {
            final ItemStack oldStack = itemEntity.getItem();
            final ItemStack activated = new ItemStack(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get(), oldStack.getCount());
            if (oldStack.hasTag()) {
                activated.setTag(oldStack.getTag().copy());
            }
            itemEntity.setItem(activated);
            trial.putBoolean("Complete", true);
            itemEntity.setNoGravity(true);
            itemEntity.setDeltaMovement(Vec3.ZERO);
            itemEntity.setInvulnerable(true);
            itemEntity.setNeverPickUp();
            itemEntity.setUnlimitedLifetime();
            returnToThrower(itemEntity, serverLevel, trial.getUUID("Player"));
        } else if (itemEntity.onGround()) {
            itemEntity.getPersistentData().remove(TRIAL_TAG);
        } else {
            rememberPosition(trial, itemEntity);
        }
    }

    private static void rememberPosition(final CompoundTag trial, final ItemEntity itemEntity) {
        trial.putDouble("X", itemEntity.getX());
        trial.putDouble("Y", itemEntity.getY());
        trial.putDouble("Z", itemEntity.getZ());
    }

    private static void returnToThrower(final ItemEntity itemEntity, final ServerLevel serverLevel, final UUID playerId) {
        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(playerId);
        if (player == null
                && itemEntity.getOwner() instanceof ServerPlayer owner
                && playerId.equals(owner.getUUID())
                && !owner.hasDisconnected()) {
            player = owner;
        }
        if (player == null || !player.isAlive()) {
            return;
        }
        deliverCompletedTrial(itemEntity, player);
    }

    /** 将已完成高空试炼的飞天猪咪交付给目标玩家（背包满时在玩家身旁掉落）。 */
    public static boolean deliverCompletedTrial(final ItemEntity itemEntity, final ServerPlayer player) {
        if (itemEntity.isRemoved() || !player.isAlive()) {
            return false;
        }
        final UUID playerId = player.getUUID();
        final ItemStack reward = itemEntity.getItem().copy();
        player.getInventory().add(reward);
        if (!reward.isEmpty()) {
            final ItemEntity drop = new ItemEntity(
                    player.level(),
                    player.getX(),
                    player.getY() + 0.5d,
                    player.getZ(),
                    reward);
            drop.setNoPickUpDelay();
            drop.setTarget(playerId);
            if (!player.level().addFreshEntity(drop)) {
                return false;
            }
        }

        itemEntity.discard();
        player.getInventory().setChanged();
        player.serverLevel().sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                player.getX(),
                player.getY() + 1.0d,
                player.getZ(),
                16,
                0.4d,
                0.5d,
                0.4d,
                0.02d);
        player.level().playSound(
                null,
                player.blockPosition(),
                SoundEvents.PLAYER_LEVELUP,
                SoundSource.PLAYERS,
                0.7f,
                1.4f);
        return true;
    }
}
