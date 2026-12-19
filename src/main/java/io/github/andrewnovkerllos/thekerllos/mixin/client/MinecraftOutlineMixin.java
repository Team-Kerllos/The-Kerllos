// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin.client;

import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftOutlineMixin {
    // 只改变客户端的原版轮廓判定，不修改实体发光标志或记分板队伍。
    @Inject(method = {"shouldEntityAppearGlowing(Lnet/minecraft/world/entity/Entity;)Z",
            "m_91314_(Lnet/minecraft/world/entity/Entity;)Z"},
            at = @At("HEAD"), cancellable = true, remap = false)
    private void thekerllos$showVoidMarkOutline(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (entity instanceof LivingEntity living && living.hasEffect(VoidEffects.VOID_MARK.get())) {
            result.setReturnValue(true);
        }
    }
}
