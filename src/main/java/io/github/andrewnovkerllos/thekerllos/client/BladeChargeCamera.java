// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.KerllosBladeItem;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidBladeItem;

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
    /** Sway oscillation speed in radians per tick (20 ticks/s -> 0.2 rad/tick). */
    private static final double SWAY_RADIANS_PER_TICK = 0.2d;

    @SubscribeEvent
    public static void onComputeFov(final ComputeFovModifierEvent event) {
        final var player = event.getPlayer();
        final var item = player.getUseItem().getItem();
        final float progress;
        if (item instanceof GravityStaffItem) {
            progress = Mth.clamp(player.getTicksUsingItem() / (float) GravityStaffItem.CHARGE_TICKS, 0.0F, 1.0F);
        } else if (item instanceof VoidBladeItem) {
            progress = Mth.clamp(player.getTicksUsingItem() / (float) VoidBladeItem.CHARGE_TICKS, 0.0F, 1.0F);
        } else {
            progress = KerllosBladeItem.getChargeProgress(player);
        }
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
        final double tickTime = player.tickCount + event.getPartialTick();
        event.setPitch(Mth.clamp(event.getPitch() - MAX_TILT_DEGREES * progress, -90.0f, 90.0f));
        final float sway = (float) (Math.sin(tickTime * SWAY_RADIANS_PER_TICK)
                * MAX_ROLL_DEGREES * progress);
        event.setRoll(event.getRoll() + sway);
    }
}
