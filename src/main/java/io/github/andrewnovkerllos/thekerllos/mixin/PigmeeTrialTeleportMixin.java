// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeWingActivation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 掉落物在试炼期间被传送或强制改写坐标时立即中断高空坠落试炼。
 */
@Mixin(Entity.class)
public abstract class PigmeeTrialTeleportMixin {
    @Inject(
            method = {"moveTo(DDDFF)V", "m_7678_(DDDFF)V"},
            at = @At("HEAD"),
            remap = false
    )
    private void thekerllos$interruptWingTrialMoveTo(final CallbackInfo ci) {
        PigmeeWingActivation.onRelocated((Entity) (Object) this);
    }

    @Inject(
            method = {"absMoveTo(DDD)V", "m_20248_(DDD)V"},
            at = @At("HEAD"),
            remap = false
    )
    private void thekerllos$interruptWingTrialAbsMoveTo(final CallbackInfo ci) {
        PigmeeWingActivation.onRelocated((Entity) (Object) this);
    }
}
