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
    private static final int[] TEXT_COLORS = {0xFF6EF5C8, 0xFF5E6FC9, 0xFFFF7878, 0xFFFFFFFF};

    private static final int WIDTH = 142;
    private static final int HEIGHT = 28;
    private static final int BAR_X = 7;
    private static final int BAR_Y = 15;
    private static final int BAR_WIDTH = 128;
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

        // Default anchor: directly right of the hotbar, vertically centred on it.
        // When the GUI is too narrow for the strip to fit beside the hotbar, fall back to sitting above it.
        // The configured offsets are added afterwards so the player can always nudge the strip,
        // including further down when the default already rests at the bottom edge.
        final int offsetX = TheKerllosConfig.HUD_X_OFFSET.get();
        final int offsetY = TheKerllosConfig.HUD_Y_OFFSET.get();
        final int besideX = screenWidth / 2 + 91 + 4;
        final boolean fitsBeside = besideX + WIDTH + 2 <= screenWidth;
        int x;
        int y;
        if (fitsBeside) {
            x = besideX;
            y = screenHeight - 22 + (22 - HEIGHT) / 2;
        } else {
            x = screenWidth / 2 + 91 - WIDTH;
            y = screenHeight - 22 - HEIGHT - 4;
        }
        // Keep the default on screen; offsets then move it freely (reset in the config screen).
        x = Math.max(2, Math.min(x, screenWidth - WIDTH - 2));
        y = Math.max(2, Math.min(y, screenHeight - HEIGHT - 2));
        x += offsetX;
        y += offsetY;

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
        int cursor = BAR_X + 2;
        for (int i = 0; i < values.length; i++) {
            final int value = Math.max(0, values[i]);
            cumulative += value;
            final int end = total <= 0 ? 0 : Math.round(fill * cumulative / (float) total);
            final int segment = end - previous;
            if (segment > 0) {
                graphics.blit(FILLS[i], x + BAR_X + previous, y + BAR_Y, segment, BAR_HEIGHT,
                        0.0F, (float) (frame * BAR_HEIGHT), segment, BAR_HEIGHT, BAR_WIDTH, FRAMES * BAR_HEIGHT);
            }
            cursor = drawValue(graphics, minecraft, x, y, i, value, previous, segment, cursor);
            previous = end;
        }
    }

    /** Draws one value label and returns the next free x so neighbouring labels never overlap. */
    private static int drawValue(final GuiGraphics graphics, final Minecraft minecraft, final int x, final int y,
                                 final int index, final int value, final int start, final int segment,
                                 final int cursor) {
        if (value <= 0) {
            return cursor;
        }
        final String text = Integer.toString(value);
        final int textWidth = minecraft.font.width(text);
        int textX = BAR_X + start + (segment - textWidth) / 2;
        textX = Math.max(textX, cursor);
        textX = Math.min(textX, WIDTH - 2 - textWidth);
        graphics.drawString(minecraft.font, text, x + textX, y + 4, TEXT_COLORS[index], true);
        return textX + textWidth + 3;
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
