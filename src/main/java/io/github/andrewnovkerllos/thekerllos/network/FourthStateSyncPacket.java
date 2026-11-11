// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import net.minecraft.network.FriendlyByteBuf;

/** 服务端把玩家的第四态标记同步给客户端，供 JEI 隐藏与悬浮窗乱码使用。 */
public record FourthStateSyncPacket(boolean known) {
    public static void encode(final FourthStateSyncPacket packet, final FriendlyByteBuf buffer) {
        buffer.writeBoolean(packet.known);
    }

    public static FourthStateSyncPacket decode(final FriendlyByteBuf buffer) {
        return new FourthStateSyncPacket(buffer.readBoolean());
    }
}
