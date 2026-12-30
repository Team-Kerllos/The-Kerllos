// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeWingActivation;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在掉落物每刻前后校验位移连续性与底界激活判定。
 */
@Mixin(ItemEntity.class)
public abstract class PigmeeWingActivationMixin {
    @Inject(
            method = {"tick()V", "m_8119_()V"},
            at = @At("HEAD"),
            remap = false
    )
    private void thekerllos$beforeTick(final CallbackInfo ci) {
        PigmeeWingActivation.beforeItemTick((ItemEntity) (Object) this);
    }

    @Inject(
            method = {"tick()V", "m_8119_()V"},
            at = @At("TAIL"),
            remap = false
    )
    private void thekerllos$afterTick(final CallbackInfo ci) {
        PigmeeWingActivation.onItemTick((ItemEntity) (Object) this);
    }
}
