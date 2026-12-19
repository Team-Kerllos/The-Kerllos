// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin.client;

import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityOutlineColorMixin {
    // Forge 1.20.1 开发环境使用官方映射，发布环境使用 SRG 名称。
    @Inject(method = {"getTeamColor()I", "m_19876_()I"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void thekerllos$colorVoidMarkOutline(CallbackInfoReturnable<Integer> result) {
        if ((Object) this instanceof LivingEntity entity && entity.level().isClientSide
                && entity.hasEffect(VoidEffects.VOID_MARK.get())) {
            result.setReturnValue(0x6565FF);
        }
    }
}
