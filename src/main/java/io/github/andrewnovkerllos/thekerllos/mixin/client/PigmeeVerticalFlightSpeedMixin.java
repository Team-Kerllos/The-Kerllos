// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.mixin.client;

import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFlightSpeed;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 飞天猪咪垂直起降速度缩放至正常创造飞行的 1/4。
 */
@Mixin(LocalPlayer.class)
public abstract class PigmeeVerticalFlightSpeedMixin {
    // 开发环境（官方映射）
    @Redirect(
            method = "aiStep()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"
            ),
            require = 0,
            remap = false
    )
    private float thekerllos$quarterVerticalFlightSpeedMcp(final Abilities abilities) {
        return PigmeeFlightSpeed.scale((LocalPlayer) (Object) this, abilities.getFlyingSpeed());
    }

    // 发布环境（SRG 映射）
    @Redirect(
            method = "m_8107_()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Abilities;m_35942_()F"
            ),
            require = 0,
            remap = false
    )
    private float thekerllos$quarterVerticalFlightSpeedSrg(final Abilities abilities) {
        return PigmeeFlightSpeed.scale((LocalPlayer) (Object) this, abilities.getFlyingSpeed());
    }
}
