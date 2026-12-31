// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import com.mojang.logging.LogUtils;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.List;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KerllosGrimoire extends Item {
    public static final ResourceLocation ID = new ResourceLocation(TheKerllos.MODID, "kerllos_grimoire");
    private static final String FIRST_LOGIN_HANDLED = TheKerllos.MODID + ":kerllos_grimoire_login";

    private KerllosGrimoire() {
        super(new Properties().stacksTo(1));
    }

    public static void grantOnFirstLogin(final ServerPlayer player) {
        final var data = player.getPersistentData();
        final var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(FIRST_LOGIN_HANDLED)) {
            return;
        }
        // Forge 在重生时保留此子标签。旧档玩家也只检查一次，不因版本更新补发。
        persisted.putBoolean(FIRST_LOGIN_HANDLED, true);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        if (player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 0
                || player.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) > 0) {
            return;
        }
        final Item item = ForgeRegistries.ITEMS.getValue(ID);
        if (item == null || item == Items.AIR) {
            return;
        }
        final ItemStack grimoire = new ItemStack(item);
        if (player.getInventory().getFreeSlot() < 0 || !player.addItem(grimoire)) {
            player.drop(grimoire, false);
        }
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class LoginEvents {
        private LoginEvents() {
        }

        @SubscribeEvent
        public static void onPlayerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer serverPlayer) {
                grantOnFirstLogin(serverPlayer);
            }
        }
    }

    @SubscribeEvent
    public static void register(final RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, ID, KerllosGrimoire::new);
    }

    @SubscribeEvent
    public static void addToTab(final BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == TheKerllos.KERLLOS_TAB.get()) {
            event.accept(ForgeRegistries.ITEMS.getValue(ID));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            if (!ModList.get().isLoaded("patchouli")) {
                player.displayClientMessage(Component.translatable("message.thekerllos.grimoire_missing"), true);
                return InteractionResultHolder.fail(stack);
            }
            // 仅在翻书时解析可选依赖的公开服务端接口，专服和未装手册的实例均可独立加载。
            try {
                final Class<?> api = Class.forName("vazkii.patchouli.api.PatchouliAPI");
                final var get = api.getMethod("get");
                get.getReturnType().getMethod("openBookGUI", ServerPlayer.class, ResourceLocation.class)
                        .invoke(get.invoke(null), serverPlayer, ID);
            } catch (ReflectiveOperationException e) {
                LogUtils.getLogger().error("无法打开凯尔洛斯魔导典", e);
                player.displayClientMessage(Component.translatable("message.thekerllos.grimoire_error"), true);
                return InteractionResultHolder.fail(stack);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.thekerllos.kerllos_grimoire.author")
                .withStyle(ChatFormatting.GRAY));
    }
}
