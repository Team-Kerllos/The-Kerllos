// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.network;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.item.FateCrossbowItem;
import io.github.andrewnovkerllos.thekerllos.item.WindPerchBowItem;
import io.github.andrewnovkerllos.thekerllos.item.UsurperItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

/** Common-side channel; no net.minecraft.client class is referenced by its handler. */
public final class DomainNetwork {
    // Bumped whenever a message id is added or removed: domain sync, curse smoke, mana sync,
    // fourth-state visibility, weapon flash color, undertow deadline, active skill A, wind deadline,
    // fate deadline, day-night slash request, 权法压制冷却截止时间。
    private static final String PROTOCOL = "13";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TheKerllos.MODID, "domain"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static volatile Consumer<DomainSyncPacket> clientReceiver = packet -> { };
    private static volatile Consumer<CurseSmokePacket> smokeReceiver = packet -> { };
    private static volatile Consumer<ManaSyncPacket> manaReceiver = packet -> { };
    private static volatile Consumer<FourthStateSyncPacket> fourthStateReceiver = packet -> { };
    private static volatile IntConsumer weaponFlashReceiver = color -> { };
    public interface CooldownReceiver {
        void accept(long readyAt, int duration);
    }

    private static volatile CooldownReceiver undertowReceiver = (readyAt, duration) -> { };
    private static volatile CooldownReceiver fateReceiver = (readyAt, duration) -> { };
    private static volatile CooldownReceiver windReceiver = (readyAt, duration) -> { };
    private static volatile LongConsumer usurperReceiver = readyAt -> { };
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
        CHANNEL.messageBuilder(CurseSmokePacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CurseSmokePacket::encode)
                .decoder(CurseSmokePacket::decode)
                .consumerMainThread((packet, context) -> smokeReceiver.accept(packet))
                .add();
        CHANNEL.messageBuilder(ManaSyncPacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ManaSyncPacket::encode)
                .decoder(ManaSyncPacket::decode)
                .consumerMainThread((packet, context) -> manaReceiver.accept(packet))
                .add();
        CHANNEL.messageBuilder(FourthStateSyncPacket.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FourthStateSyncPacket::encode)
                .decoder(FourthStateSyncPacket::decode)
                .consumerMainThread((packet, context) -> fourthStateReceiver.accept(packet))
                .add();
        CHANNEL.messageBuilder(WeaponFlashPacket.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> buffer.writeInt(packet.color()))
                .decoder(buffer -> new WeaponFlashPacket(buffer.readInt()))
                .consumerMainThread((packet, context) -> weaponFlashReceiver.accept(packet.color()))
                .add();
        CHANNEL.messageBuilder(UndertowCooldown.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> {
                    buffer.writeLong(packet.readyAt());
                    buffer.writeVarInt(packet.duration());
                })
                .decoder(buffer -> new UndertowCooldown(buffer.readLong(), buffer.readVarInt()))
                .consumerMainThread((packet, context) -> undertowReceiver.accept(packet.readyAt(), packet.duration()))
                .add();
        CHANNEL.messageBuilder(ActiveSkillA.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder((packet, buffer) -> { })
                .decoder(buffer -> new ActiveSkillA())
                .consumerMainThread((packet, context) -> {
                    ServerPlayer sender = context.get().getSender();
                    if (sender != null) handleSkillA(sender);
                }).add();
        CHANNEL.messageBuilder(WindCooldown.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> {
                    buffer.writeLong(packet.readyAt());
                    buffer.writeVarInt(packet.duration());
                })
                .decoder(buffer -> new WindCooldown(buffer.readLong(), buffer.readVarInt()))
                .consumerMainThread((packet, context) -> windReceiver.accept(packet.readyAt(), packet.duration()))
                .add();
        CHANNEL.messageBuilder(FateCooldown.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> {
                    buffer.writeLong(packet.readyAt());
                    buffer.writeVarInt(packet.duration());
                })
                .decoder(buffer -> new FateCooldown(buffer.readLong(), buffer.readVarInt()))
                .consumerMainThread((packet, context) -> fateReceiver.accept(packet.readyAt(), packet.duration()))
                .add();
        CHANNEL.messageBuilder(DayNightSlashRequest.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder((packet, buffer) -> { })
                .decoder(buffer -> new DayNightSlashRequest())
                .consumerMainThread((packet, context) -> {
                    ServerPlayer sender = context.get().getSender();
                    if (sender != null) DayNightCycleItem.tryLaunchSlash(sender);
                }).add();
        CHANNEL.messageBuilder(UsurperCooldown.class, 10, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> buffer.writeLong(packet.readyAt()))
                .decoder(buffer -> new UsurperCooldown(buffer.readLong()))
                .consumerMainThread((packet, context) -> usurperReceiver.accept(packet.readyAt()))
                .add();
        registered = true;
    }

    /** Installed only by the Dist.CLIENT setup subscriber. Handler runs on the client main thread. */
    public static void setClientReceiver(final Consumer<DomainSyncPacket> receiver) {
        clientReceiver = receiver;
    }

    public static void setSmokeReceiver(final Consumer<CurseSmokePacket> receiver) {
        smokeReceiver = receiver;
    }

    public static void setManaReceiver(final Consumer<ManaSyncPacket> receiver) {
        manaReceiver = receiver;
    }

    public static void setFourthStateReceiver(final Consumer<FourthStateSyncPacket> receiver) {
        fourthStateReceiver = receiver;
    }

    public static void setWeaponFlashReceiver(IntConsumer receiver) {
        weaponFlashReceiver = receiver;
    }

    public static void flashWeapon(ServerPlayer player, int color) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WeaponFlashPacket(color));
        }
    }

    private record WeaponFlashPacket(int color) {
    }

    private record ActiveSkillA() { }
    private record DayNightSlashRequest() { }
    private record WindCooldown(long readyAt, int duration) { }
    private record UsurperCooldown(long readyAt) { }

    public static void setUsurperReceiver(LongConsumer receiver) {
        usurperReceiver = receiver;
    }

    public static void syncUsurper(ServerPlayer player, long readyAt) {
        if (canSend(player)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new UsurperCooldown(readyAt));
    }

    private record FateCooldown(long readyAt, int duration) { }

    public static void requestDayNightSlash() {
        CHANNEL.sendToServer(new DayNightSlashRequest());
    }

    public static void setFateReceiver(CooldownReceiver receiver) {
        fateReceiver = receiver;
    }

    public static void syncFate(ServerPlayer player, long readyAt, int duration) {
        if (canSend(player)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new FateCooldown(readyAt, duration));
    }

    /** 两端按相同顺序选武器，服务端只信任实际手持物。 */
    public static ItemStack skillAWeapon(Player player) {
        ItemStack main = player.getMainHandItem();
        if (supportsSkillA(main)) return main;
        ItemStack off = player.getOffhandItem();
        return supportsSkillA(off) ? off : ItemStack.EMPTY;
    }

    private static boolean supportsSkillA(ItemStack stack) {
        return stack.is(TheKerllos.FATE_CROSSBOW.get()) || stack.is(TheKerllos.WIND_PERCH_BOW.get())
                || stack.is(TheKerllos.USURPER.get());
    }

    public static void handleSkillA(ServerPlayer player) {
        ItemStack weapon = skillAWeapon(player);
        if (weapon.is(TheKerllos.FATE_CROSSBOW.get())) FateCrossbowItem.activate(player, weapon);
        else if (weapon.is(TheKerllos.WIND_PERCH_BOW.get())) WindPerchBowItem.activate(player);
        else if (weapon.is(TheKerllos.USURPER.get())) UsurperItem.activate(player, weapon);
    }

    public static void activateSkillA() {
        CHANNEL.sendToServer(new ActiveSkillA());
    }

    public static void setWindReceiver(CooldownReceiver receiver) {
        windReceiver = receiver;
    }

    public static void syncWind(ServerPlayer player, long readyAt, int duration) {
        if (canSend(player)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WindCooldown(readyAt, duration));
    }

    private record UndertowCooldown(long readyAt, int duration) {
    }

    public static void setUndertowReceiver(CooldownReceiver receiver) {
        undertowReceiver = receiver;
    }

    public static void syncUndertow(ServerPlayer player, long readyAt, int duration) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new UndertowCooldown(readyAt, duration));
        }
    }

    private static boolean canSend(final ServerPlayer player) {
        return player != null
                && !(player instanceof net.minecraftforge.common.util.FakePlayer)
                && player.connection != null;
    }

    public static void send(final ServerPlayer player, final CurseSmokePacket packet) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void sendTracking(final net.minecraft.world.entity.Entity target, final CurseSmokePacket packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    public static void send(final ServerPlayer player, final DomainSyncPacket packet) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void send(final ServerPlayer player, final ManaSyncPacket packet) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void send(final ServerPlayer player, final FourthStateSyncPacket packet) {
        if (canSend(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }
}
