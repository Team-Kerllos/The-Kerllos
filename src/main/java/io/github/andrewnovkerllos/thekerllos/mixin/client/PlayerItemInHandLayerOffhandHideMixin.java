// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 主手持收割者时，第三人称隐藏玩家副手所持物品（含望远镜等玩家特化分支）。 */
@Mixin(PlayerItemInHandLayer.class)
abstract class PlayerItemInHandLayerOffhandHideMixin {
    @Inject(
            method = {
                    "renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    "m_117184_(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            },
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void thekerllos$hidePlayerOffhandWhenHoldingReaper(final LivingEntity entity,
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
