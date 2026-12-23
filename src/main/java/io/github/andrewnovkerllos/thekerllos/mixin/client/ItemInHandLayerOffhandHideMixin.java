// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 主手持收割者时，第三人称隐藏副手所持物品（覆盖通用人形实体手持层）。 */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerOffhandHideMixin {
    @Inject(
            method = {
                    "renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    "m_117184_(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            },
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void thekerllos$hideOffhandWhenHoldingReaper(final LivingEntity entity,
                                                         final ItemStack stack,
                                                         final ItemDisplayContext displayContext,
                                                         final HumanoidArm arm,
                                                         final PoseStack poseStack,
                                                         final MultiBufferSource buffer,
                                                         final int packedLight,
                                                         final CallbackInfo ci) {
        if (arm != entity.getMainArm() && entity.getMainHandItem().is(TheKerllos.REAPER.get())) {
            ci.cancel();
        }
    }
}
