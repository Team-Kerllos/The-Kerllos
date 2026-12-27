// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 无序珍珠 5 秒回溯传送管理器：传送成功后记录初始维度与坐标，100 刻后强制将使用者传送回初始位置。
 * 支持跨下线/重登持久化剩余倒计时，且待回溯期间不会因后续高抛珍珠落地被覆写原始原点。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DisorderPearlRecallManager {
    public static final int RECALL_DELAY_TICKS = 100;
    private static final String TAG_RECALL = "thekerllos:disorder_pearl_recall";

    private record PendingRecall(
            WeakReference<ServerPlayer> playerRef,
            ResourceKey<Level> dimension,
            Vec3 origin,
            float yRot,
            float xRot,
            int triggerTick) {
    }

    private static final Map<UUID, PendingRecall> PENDING = new LinkedHashMap<>();

    private DisorderPearlRecallManager() {
    }

    public static void schedule(final ServerPlayer player, final ResourceKey<Level> dimension,
                                final Vec3 origin, final float yRot, final float xRot) {
        final MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        final UUID id = player.getUUID();
        final PendingRecall existing = PENDING.get(id);
        final ResourceKey<Level> keptDim = existing != null ? existing.dimension() : dimension;
        final Vec3 keptOrigin = existing != null ? existing.origin() : origin;
        final float keptYRot = existing != null ? existing.yRot() : yRot;
        final float keptXRot = existing != null ? existing.xRot() : xRot;
        final int triggerTick = server.getTickCount() + RECALL_DELAY_TICKS;
        PENDING.put(id, new PendingRecall(
                new WeakReference<>(player), keptDim, keptOrigin, keptYRot, keptXRot, triggerTick));
        savePersistent(player, keptDim, keptOrigin, keptYRot, keptXRot, RECALL_DELAY_TICKS);
    }

    public static boolean hasPending(final UUID playerId) {
        return PENDING.containsKey(playerId);
    }

    public static void cancel(final UUID playerId) {
        PENDING.remove(playerId);
    }

    public static void cancel(final ServerPlayer player) {
        PENDING.remove(player.getUUID());
        player.getPersistentData().remove(TAG_RECALL);
    }

    public static void onLogout(final ServerPlayer player) {
        final PendingRecall recall = PENDING.remove(player.getUUID());
        if (recall == null) {
            return;
        }
        final MinecraftServer server = player.getServer();
        final int remaining = server == null ? RECALL_DELAY_TICKS
                : Math.max(1, recall.triggerTick() - server.getTickCount());
        savePersistent(player, recall.dimension(), recall.origin(), recall.yRot(), recall.xRot(), remaining);
    }

    public static void onLogin(final ServerPlayer player) {
        final CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains(TAG_RECALL)) {
            return;
        }
        final MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        final CompoundTag tag = persistent.getCompound(TAG_RECALL);
        final ResourceLocation dimId = ResourceLocation.tryParse(tag.getString("Dim"));
        if (dimId == null) {
            persistent.remove(TAG_RECALL);
            return;
        }
        final ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, dimId);
        final Vec3 origin = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
        final float yRot = tag.getFloat("YRot");
        final float xRot = tag.getFloat("XRot");
        final int remaining = Math.max(1, Math.min(RECALL_DELAY_TICKS, tag.getInt("Remaining")));
        PENDING.put(player.getUUID(), new PendingRecall(
                new WeakReference<>(player), dim, origin, yRot, xRot, server.getTickCount() + remaining));
    }

    private static void savePersistent(final ServerPlayer player, final ResourceKey<Level> dimension,
                                       final Vec3 origin, final float yRot, final float xRot,
                                       final int remainingTicks) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("Dim", dimension.location().toString());
        tag.putDouble("X", origin.x);
        tag.putDouble("Y", origin.y);
        tag.putDouble("Z", origin.z);
        tag.putFloat("YRot", yRot);
        tag.putFloat("XRot", xRot);
        tag.putInt("Remaining", Math.max(1, remainingTicks));
        player.getPersistentData().put(TAG_RECALL, tag);
    }

    public static void clear() {
        PENDING.clear();
    }

    public static void tick(final MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        final int now = server.getTickCount();
        final Iterator<Map.Entry<UUID, PendingRecall>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            final Map.Entry<UUID, PendingRecall> entry = it.next();
            final PendingRecall recall = entry.getValue();
            if (now < recall.triggerTick()) {
                continue;
            }
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                final ServerPlayer fallback = recall.playerRef().get();
                if (fallback instanceof FakePlayer && !fallback.isRemoved()) {
                    player = fallback;
                }
            }
            if (player == null) {
                continue;
            }
            player.getPersistentData().remove(TAG_RECALL);
            if (!player.isAlive() || player.isRemoved() || player.isSpectator()) {
                continue;
            }
            final ServerLevel targetLevel = server.getLevel(recall.dimension());
            if (targetLevel == null) {
                continue;
            }
            if (player.level() instanceof ServerLevel fromLevel) {
                spawnPortalBurst(fromLevel, player.getX(), player.getY() + 0.9D, player.getZ());
                fromLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 0.85F);
            }
            if (player.isSleeping()) {
                player.stopSleeping();
            }
            if (player.isPassenger()) {
                player.stopRiding();
            }
            player.resetFallDistance();
            final Vec3 dst = recall.origin();
            if (player instanceof FakePlayer || player.connection == null) {
                player.moveTo(dst.x, dst.y, dst.z, recall.yRot(), recall.xRot());
            } else {
                player.teleportTo(targetLevel, dst.x, dst.y, dst.z, recall.yRot(), recall.xRot());
            }
            spawnPortalBurst(targetLevel, dst.x, dst.y + 0.9D, dst.z);
            targetLevel.playSound(null, dst.x, dst.y, dst.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.15F);
        }
    }

    private static void spawnPortalBurst(final ServerLevel level, final double x, final double y, final double z) {
        level.sendParticles(ParticleTypes.PORTAL, x, y, z, 28, 0.35D, 0.65D, 0.35D, 0.15D);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
        }
    }
}
