// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.KerllosBladeItem;

/**
 * Client camera feedback while charging the Kerllos Blade: a slight field-of-view
 * pull-in, a gentle downward tilt, and a faint roll sway that all scale with
 * charge progress. Purely visual; restored automatically when not charging.
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class BladeChargeCamera {
    private BladeChargeCamera() {
    }

    /** Maximum FOV reduction at full charge (multiplicative fraction). */
    private static final float MAX_FOV_PULL = 0.10f;
    /** Maximum downward camera tilt in degrees at full charge. */
    private static final float MAX_TILT_DEGREES = 1.2f;
    /** Maximum roll sway in degrees at full charge. */
    private static final float MAX_ROLL_DEGREES = 0.8f;
    /** Sway oscillation speed in radians per millisecond. */
    private static final double SWAY_RADIANS_PER_MILLI = 0.004d;

    @SubscribeEvent
    public static void onComputeFov(final ComputeFovModifierEvent event) {
        final float progress = KerllosBladeItem.getChargeProgress(event.getPlayer());
        if (progress > 0.0f) {
            final float effectScale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
            event.setNewFovModifier(event.getNewFovModifier()
                    * (1.0f - MAX_FOV_PULL * progress * effectScale));
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(final ViewportEvent.ComputeCameraAngles event) {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        final float progress = KerllosBladeItem.getChargeProgress(player);
        if (progress <= 0.0f) {
            return;
        }
        event.setPitch(event.getPitch() - MAX_TILT_DEGREES * progress);
        event.setRoll((float) (Math.sin(System.currentTimeMillis() * SWAY_RADIANS_PER_MILLI)
                * MAX_ROLL_DEGREES * progress));
    }
}
