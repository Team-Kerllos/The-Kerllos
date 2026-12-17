// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.compat.CuriosCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;

/**
 * Draws the four-attribute mana bar while a mana lens is held or worn.
 *
 * <p>The strip shows each attribute's capacity: segment widths follow {@code capacity} so the bar
 * is always full, the current mana paints the theme colour and the missing part stays as a pale
 * tint. The ornate border overlay strictly follows the theme of the equipped or held mana lens.</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ManaHudOverlay {
    private static final ResourceLocation PANEL =
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_panel.png");
    /** Four ornate theme-coloured border overlays, strictly selected by the equipped mana lens. */
    private static final ResourceLocation[] BORDERS = {
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_border_source.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_border_void.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_border_construct.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_hud_border_equilibrium.png"),
    };
    /** 12-frame flowing-sand fills, one per attribute, used for the filled part only. */
    private static final ResourceLocation[] FILLS = {
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_source.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_void.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_construct.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_equilibrium.png"),
    };

    /** Pale flowing-sand fills for the unfilled capacity, also 12 frames. */
    private static final ResourceLocation[] PALE_FILLS = {
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_source_pale.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_void_pale.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_construct_pale.png"),
            new ResourceLocation(TheKerllos.MODID, "textures/gui/mana_fill_equilibrium_pale.png"),
    };
    /** Slightly lifted theme colours so the numbers stay readable on the dark plate. */
    private static final int[] TEXT_COLORS = {0xFF6EF5C8, 0xFF5E6FC9, 0xFFFF7878, 0xFFFFFFFF};

    private static final int WIDTH = 142;
    private static final int HEIGHT = 32;
    private static final int BAR_X = 7;
    private static final int BAR_Y = 17;
    private static final int BAR_WIDTH = 128;
    private static final int BAR_HEIGHT = 8;
    private static final int TEXT_Y = 6;
    private static final int FRAMES = 12;
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();

    private static int cachedTick = Integer.MIN_VALUE;
    private static int cachedPlayerId = Integer.MIN_VALUE;
    private static boolean cachedEquipped;
    private static ManaAttribute cachedBorderTheme;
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

        final int[] values = ClientManaState.values();
        final int[] capacities = ClientManaState.capacities();
        final boolean showFourth = ClientFourthState.isKnown();
        final int count = showFourth ? values.length : ManaAttribute.MANA4.ordinal();
        long totalCapacity = 0L;
        for (int i = 0; i < count; i++) {
            totalCapacity += Math.max(0L, capacities[i]);
        }

        final int[] starts = new int[count];
        final int[] segments = new int[count];
        final int frame = (player.tickCount / 2) % FRAMES;
        // Locked pale opacity; the unfilled capacity keeps the same sand texture but stays static.
        final float paleAlpha = 0.15F;

        // Phase 1: draw panel and all bar segments with blending enabled (drawString resets GL_BLEND).
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PANEL, x, y, WIDTH, HEIGHT, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);

        if (totalCapacity > 0L) {
            int previous = 0;
            long cumulative = 0L;
            for (int i = 0; i < count; i++) {
                final int capacity = Math.max(0, capacities[i]);
                cumulative += capacity;
                final int end = (int) Math.round(BAR_WIDTH * (cumulative / (double) totalCapacity));
                final int segment = end - previous;
                starts[i] = previous;
                segments[i] = segment;
                if (segment > 0) {
                    // Pale sand with a breathing opacity for the whole capacity, then the solid sand fill.
                    graphics.setColor(1.0F, 1.0F, 1.0F, paleAlpha);
                    graphics.blit(PALE_FILLS[i], x + BAR_X + previous, y + BAR_Y, segment, BAR_HEIGHT,
                            0.0F, (float) (frame * BAR_HEIGHT), segment, BAR_HEIGHT,
                            BAR_WIDTH, FRAMES * BAR_HEIGHT);
                    graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    final int value = Math.max(0, values[i]);
                    final int filled = capacity <= 0 ? 0
                            : Math.round(segment * Math.min(1.0F, value / (float) capacity));
                    if (filled > 0) {
                        graphics.blit(FILLS[i], x + BAR_X + previous, y + BAR_Y, filled, BAR_HEIGHT,
                                0.0F, (float) (frame * BAR_HEIGHT), filled, BAR_HEIGHT,
                                BAR_WIDTH, FRAMES * BAR_HEIGHT);
                    }
                }
                previous = end;
            }
        }
        // Overlay the ornate theme border differential texture strictly matching the equipped lens.
        final ManaAttribute borderTheme = cachedBorderTheme;
        if (borderTheme != null) {
            graphics.blit(BORDERS[borderTheme.ordinal()], x, y, WIDTH, HEIGHT,
                    0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        }
        RenderSystem.disableBlend();

        // Phase 2: draw numeric labels after all blits so text rendering does not break bar blending.
        if (totalCapacity > 0L) {
            int cursor = BAR_X + 2;
            for (int i = 0; i < count; i++) {
                cursor = drawValue(graphics, minecraft, x, y, i, Math.max(0, values[i]),
                        starts[i], segments[i], cursor);
            }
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
        textX = Math.min(textX, BAR_X + BAR_WIDTH - 2 - textWidth);
        graphics.drawString(minecraft.font, text, x + textX, y + TEXT_Y, TEXT_COLORS[index], true);
        return textX + textWidth + 3;
    }

    private static boolean equipped(final LocalPlayer player) {
        if (player.getId() != cachedPlayerId || player.tickCount != cachedTick) {
            cachedPlayerId = player.getId();
            cachedTick = player.tickCount;
            final ItemStack lens = findEquippedLens(player);
            cachedEquipped = !lens.isEmpty();
            cachedBorderTheme = cachedEquipped ? resolveBorderTheme(lens) : null;
            if (cachedEquipped != loggedActive) {
                loggedActive = cachedEquipped;
                LOGGER.info("Kerllos mana HUD active: {}", cachedEquipped);
            }
        }
        return cachedEquipped;
    }

    /** Returns the active mana lens stack in priority order: main hand, offhand, Kerllos curio slot. */
    private static ItemStack findEquippedLens(final LocalPlayer player) {
        final ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(TheKerllos.MANA_LENS_TAG)) {
            return mainHand;
        }
        final ItemStack offHand = player.getOffhandItem();
        if (offHand.is(TheKerllos.MANA_LENS_TAG)) {
            return offHand;
        }
        return CuriosCompat.findInKerllosSlot(player, TheKerllos.MANA_LENS_TAG);
    }

    /** Strictly maps an equipped mana lens item to its corresponding theme border variant. */
    static ManaAttribute resolveBorderTheme(final ItemStack lens) {
        if (lens.isEmpty()) {
            return null;
        }
        if (lens.is(TheKerllos.SOURCE_MANA_LENS.get())) {
            return ManaAttribute.MANA1;
        }
        final ResourceLocation id = ForgeRegistries.ITEMS.getKey(lens.getItem());
        if (id == null) {
            return null;
        }
        final String path = id.getPath().toLowerCase(Locale.ROOT);
        if (path.contains("source")) {
            return ManaAttribute.MANA1;
        }
        if (path.contains("void")) {
            return ManaAttribute.MANA2;
        }
        if (path.contains("construct")) {
            return ManaAttribute.MANA3;
        }
        if (path.contains("equilibrium") || path.contains("fourth")) {
            return ManaAttribute.MANA4;
        }
        return null;
    }
}
