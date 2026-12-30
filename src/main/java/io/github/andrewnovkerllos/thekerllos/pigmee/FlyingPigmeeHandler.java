// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 佩戴飞天猪咪时的生存飞行权限生命周期管理。
 * 记录进入前是否已由非游戏模式途径拥有飞行权限，确保摘下、死亡、下线或崩溃重启后都不会泄露永久飞行。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class FlyingPigmeeHandler {
    private static final String TAG_GRANTED_FLIGHT = "thekerllos_pigmee_flight";
    private static final Map<UUID, Boolean> PREVIOUS_MAY_FLY = new HashMap<>();

    private FlyingPigmeeHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(final TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        syncPlayerFlight(player);
    }

    /** 供事件与 GameTest 直接调用的同步逻辑。 */
    public static void syncPlayerFlight(final ServerPlayer player) {
        final UUID id = player.getUUID();
        final Abilities abilities = player.getAbilities();
        final boolean wearing = player.isAlive() && PigmeeEquipment.isWearingFlyingPigmee(player);
        final boolean gamemodeFlight = player.isCreative() || player.isSpectator();

        if (wearing) {
            if (!PREVIOUS_MAY_FLY.containsKey(id)) {
                final boolean hadOtherFlight = !gamemodeFlight
                        && abilities.mayfly
                        && !player.getPersistentData().getBoolean(TAG_GRANTED_FLIGHT);
                PREVIOUS_MAY_FLY.put(id, hadOtherFlight);
                if (!hadOtherFlight) {
                    player.getPersistentData().putBoolean(TAG_GRANTED_FLIGHT, true);
                }
            }
            if (!abilities.mayfly) {
                abilities.mayfly = true;
                player.onUpdateAbilities();
            }
        } else if (PREVIOUS_MAY_FLY.containsKey(id)) {
            revokeFlight(player, PREVIOUS_MAY_FLY.remove(id));
        } else if (player.getPersistentData().getBoolean(TAG_GRANTED_FLIGHT)) {
            revokeFlight(player, false);
        }
    }

    private static void revokeFlight(final ServerPlayer player, final boolean restorePrevious) {
        player.getPersistentData().remove(TAG_GRANTED_FLIGHT);
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        final Abilities abilities = player.getAbilities();
        final boolean changed = abilities.mayfly != restorePrevious || (!restorePrevious && abilities.flying);
        abilities.mayfly = restorePrevious;
        if (!abilities.mayfly && abilities.flying) {
            abilities.flying = false;
        }
        if (changed) {
            player.onUpdateAbilities();
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayerFlight(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            final Boolean restore = PREVIOUS_MAY_FLY.remove(player.getUUID());
            if (restore != null) {
                revokeFlight(player, restore);
            }
        } else {
            PREVIOUS_MAY_FLY.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        PREVIOUS_MAY_FLY.clear();
    }
}
