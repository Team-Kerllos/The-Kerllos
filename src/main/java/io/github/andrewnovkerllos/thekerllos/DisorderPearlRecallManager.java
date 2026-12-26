// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 无序珍珠 5 秒回溯传送管理器：传送成功后记录初始维度与坐标，100 刻后强制将使用者传送回初始位置。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DisorderPearlRecallManager {
    public static final int RECALL_DELAY_TICKS = 100;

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
        PENDING.put(player.getUUID(), new PendingRecall(
                new WeakReference<>(player), dimension, origin, yRot, xRot,
                server.getTickCount() + RECALL_DELAY_TICKS));
    }

    public static boolean hasPending(final UUID playerId) {
        return PENDING.containsKey(playerId);
    }

    public static void cancel(final UUID playerId) {
        PENDING.remove(playerId);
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
                if (fallback != null && !fallback.isRemoved()) {
                    player = fallback;
                }
            }
            if (player == null || !player.isAlive() || player.isRemoved() || player.isSpectator()) {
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

    @SubscribeEvent
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide && event.getEntity() instanceof ServerPlayer player) {
            cancel(player.getUUID());
        }
    }
}
