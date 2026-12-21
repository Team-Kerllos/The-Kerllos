// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class WeaponFlash {
    private static final long DURATION_MS = 320;
    private static int edgeColor;
    private static long startedAt = -1;

    private WeaponFlash() {
    }

    public static void installReceiver() {
        DomainNetwork.setWeaponFlashReceiver(color -> {
            edgeColor = color;
            startedAt = Util.getMillis();
        });
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (startedAt < 0) {
            return;
        }
        long elapsed = Util.getMillis() - startedAt;
        if (elapsed >= DURATION_MS) {
            startedAt = -1;
            return;
        }
        float rise = Mth.clamp(elapsed / 30.0F, 0.0F, 1.0F);
        float fall = 1.0F - elapsed / (float) DURATION_MS;
        int alpha = Math.round(196.0F * rise * fall * fall);
        if (alpha == 0) {
            return;
        }

        var graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int thickness = Math.max(1, Math.min(width, height) / 6);
        int edge = alpha << 24 | edgeColor;
        graphics.fillGradient(0, 0, width, thickness, edge, edgeColor);
        graphics.fillGradient(0, height - thickness, width, height, edgeColor, edge);
        drawSide(graphics, 0, height, -90.0F, height, thickness, edge);
        drawSide(graphics, width, 0, 90.0F, height, thickness, edge);
    }

    private static void drawSide(GuiGraphics graphics, int x, int y, float rotation,
                                 int height, int thickness, int edge) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(rotation));
        graphics.fillGradient(0, 0, height, thickness, edge, edgeColor);
        pose.popPose();
    }

    @SubscribeEvent
    public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        startedAt = -1;
    }
}
