// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Consumer;

/** Common-side channel; no net.minecraft.client class is referenced by its handler. */
public final class DomainNetwork {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TheKerllos.MODID, "domain"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static Consumer<DomainSyncPacket> clientReceiver = packet -> { };
    private static boolean registered;

    private DomainNetwork() {
    }

    /** Call once from the mod constructor, on both physical sides. */
    public static void register() {
        if (registered) {
            return;
        }
        CHANNEL.messageBuilder(DomainSyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DomainSyncPacket::encode)
                .decoder(DomainSyncPacket::decode)
                .consumerMainThread((packet, context) -> clientReceiver.accept(packet))
                .add();
        registered = true;
    }

    /** Installed only by the Dist.CLIENT setup subscriber. Handler runs on the client main thread. */
    public static void setClientReceiver(final Consumer<DomainSyncPacket> receiver) {
        clientReceiver = receiver;
    }

    public static void send(final ServerPlayer player, final DomainSyncPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
