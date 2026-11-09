// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.compat.CuriosCompat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Draws the four-attribute mana bar while a mana lens is held or worn.
 *
 * <p>The bar is one 190x28 strip: a static panel with four contiguous colour segments and a
 * 12-frame flowing-sand fill. Segment widths follow {@code value / playerMax} so the unfinished
 * tail stays visible.</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ManaHudOverlay {
    private static final ResourceLocation PANEL =
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_panel.png");
    private static final ResourceLocation[] FILLS = {
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_source.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_void.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_construct.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_equilibrium.png"),
    };
    /** Slightly lifted theme colours so the numbers stay readable on the dark plate. */
    private static final int[] TEXT_COLORS = {0xFF6EF5C8, 0xFF9484F0, 0xFFFF7878, 0xFFFFFFFF};

    private static final int WIDTH = 190;
    private static final int HEIGHT = 28;
    private static final int BAR_X = 7;
    private static final int BAR_Y = 15;
    private static final int BAR_WIDTH = 176;
    private static final int BAR_HEIGHT = 8;
    private static final int FRAMES = 12;
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();

    private static int cachedTick = Integer.MIN_VALUE;
    private static boolean cachedEquipped;
    private static boolean loggedActive;

    private ManaHudOverlay() {
    }

    @SubscribeEvent
    public static void onRegisterOverlays(final RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "mana_hud", ManaHudOverlay::render);
        LOGGER.info("Kerllos mana HUD overlay registered");
    }

    private static void render(final ForgeGui gui, final GuiGraphics graphics, final float partialTick,
                               final int screenWidth, final int screenHeight) {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null || player.isSpectator() || minecraft.options.hideGui || !equipped(player)) {
            return;
        }

        // Anchored to the right end of the hotbar, sitting just above it; adjusted by the client config.
        final int x = screenWidth / 2 + 91 - WIDTH + TheKerllosConfig.HUD_X_OFFSET.get();
        final int y = screenHeight - 22 - HEIGHT - 4 + TheKerllosConfig.HUD_Y_OFFSET.get();

        graphics.blit(PANEL, x, y, WIDTH, HEIGHT, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);

        final int[] values = ClientManaState.values();
        int total = 0;
        for (final int value : values) {
            total += Math.max(0, value);
        }
        final int fill = Math.round(BAR_WIDTH * Math.min(1.0F, total / (float) ClientManaState.max()));
        final int frame = (player.tickCount / 2) % FRAMES;

        int cumulative = 0;
        int previous = 0;
        for (int i = 0; i < values.length; i++) {
            final int value = Math.max(0, values[i]);
            cumulative += value;
            final int end = total <= 0 ? 0 : Math.round(fill * cumulative / (float) total);
            final int segment = end - previous;
            if (segment > 0) {
                graphics.blit(FILLS[i], x + BAR_X + previous, y + BAR_Y, segment, BAR_HEIGHT,
                        0.0F, (float) (frame * BAR_HEIGHT), segment, BAR_HEIGHT, BAR_WIDTH, FRAMES * BAR_HEIGHT);
            }
            drawValue(graphics, minecraft, x, y, i, value, previous, segment);
            previous = end;
        }
    }

    private static void drawValue(final GuiGraphics graphics, final Minecraft minecraft, final int x, final int y,
                                  final int index, final int value, final int start, final int segment) {
        final String text = Integer.toString(value);
        final int textWidth = minecraft.font.width(text);
        final int center = segment > 0
                ? BAR_X + start + segment / 2
                : BAR_X + (index + 1) * BAR_WIDTH / 4 - BAR_WIDTH / 8;
        int textX = center - textWidth / 2;
        textX = Math.max(2, Math.min(textX, WIDTH - 2 - textWidth));
        graphics.drawString(minecraft.font, text, x + textX, y + 4, TEXT_COLORS[index], true);
    }

    private static boolean equipped(final LocalPlayer player) {
        if (player.tickCount != cachedTick) {
            cachedTick = player.tickCount;
            cachedEquipped = player.getMainHandItem().is(TheKerllos.MANA_LENS_TAG)
                    || player.getOffhandItem().is(TheKerllos.MANA_LENS_TAG)
                    || CuriosCompat.hasInKerllosSlot(player, TheKerllos.MANA_LENS_TAG);
            if (cachedEquipped != loggedActive) {
                loggedActive = cachedEquipped;
                LOGGER.info("Kerllos mana HUD active: {}", cachedEquipped);
            }
        }
        return cachedEquipped;
    }
}
