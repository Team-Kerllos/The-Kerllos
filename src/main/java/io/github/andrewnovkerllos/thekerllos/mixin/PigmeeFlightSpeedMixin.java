// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFlightSpeed;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 飞天猪咪水平飞行速度缩放至正常创造飞行的 1/4。
 */
@Mixin(Player.class)
public abstract class PigmeeFlightSpeedMixin {
    // Forge 1.20.1 开发环境使用官方映射，发布环境使用 SRG 名称。
    @Inject(
            method = {"getFlyingSpeed()F", "m_274460_()F"},
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void thekerllos$quarterHorizontalFlightSpeed(final CallbackInfoReturnable<Float> cir) {
        final float base = cir.getReturnValueF();
        final float scaled = PigmeeFlightSpeed.scale((Player) (Object) this, base);
        if (scaled != base) {
            cir.setReturnValue(scaled);
        }
    }
}
