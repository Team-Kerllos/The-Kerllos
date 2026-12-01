// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 第四态标记的客户端同步：登录/重生/换维度立即推送，之后每 20 tick 检查一次变化。
 * 标记很少变，没必要跟魔力一样每 2 tick 发。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class FourthStateSyncService {
    private static final int CHECK_INTERVAL = 20;
    private static final Map<UUID, Boolean> LAST_SENT = new HashMap<>();

    private FourthStateSyncService() {
    }

    /** 无条件推送，指令改完标记后也直接调用它。 */
    public static void send(final ServerPlayer player) {
        final boolean known = FourthState.isKnown(player);
        DomainNetwork.send(player, new FourthStateSyncPacket(known));
        LAST_SENT.put(player.getUUID(), known);
        ManaSyncService.send(player);
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    @SubscribeEvent
    public static void onClone(final PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newPlayer
                && event.getOriginal() instanceof ServerPlayer original) {
            FourthState.copy(original, newPlayer);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final net.minecraftforge.event.server.ServerStoppedEvent event) {
        LAST_SENT.clear();
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null
                || event.getServer().getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!Objects.equals(LAST_SENT.get(player.getUUID()), FourthState.isKnown(player))) {
                send(player);
            }
        }
    }
}
