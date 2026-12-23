// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * 收割者客户端双手持镰动作与第一人称副手隐藏。
 *
 * <p>主手持收割者时：第三人称启用自定义双手持镰 ArmPose（主手握中上柄、副手斜跨胸前握下柄），
 * 第一人称取消副手渲染，第三人称配合 {@code ItemInHandLayer} / {@code PlayerItemInHandLayer}
 * Mixin 同步隐藏副手物品。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class ReaperClientPose {
    public static final HumanoidModel.ArmPose TWO_HANDED_SCYTHE = HumanoidModel.ArmPose.create(
            "THEKERLLOS_REAPER", true, ReaperClientPose::applyTwoHandedScythePose);

    private ReaperClientPose() {
    }

    public static IClientItemExtensions createExtension() {
        return new IClientItemExtensions() {
            @Override
            @Nullable
            public HumanoidModel.ArmPose getArmPose(final LivingEntity entity,
                                                    final InteractionHand hand,
                                                    final ItemStack stack) {
                if (hand == InteractionHand.MAIN_HAND && stack.is(TheKerllos.REAPER.get())) {
                    return TWO_HANDED_SCYTHE;
                }
                return null;
            }
        };
    }

    private static void applyTwoHandedScythePose(final HumanoidModel<?> model,
                                                 final LivingEntity entity,
                                                 final HumanoidArm mainArm) {
        final boolean rightMain = mainArm == HumanoidArm.RIGHT;
        final float sign = rightMain ? 1.0F : -1.0F;
        final ModelPart primary = rightMain ? model.rightArm : model.leftArm;
        final ModelPart secondary = rightMain ? model.leftArm : model.rightArm;

        final float pitchFollow = Mth.clamp(model.head.xRot * 0.32F, -0.35F, 0.35F);
        final float yawFollow = Mth.clamp(model.head.yRot * 0.28F, -0.40F, 0.40F);

        // 主手抬举前伸握持镰刀中上柄，略向内收。
        primary.xRot = -0.98F + pitchFollow;
        primary.yRot = -0.32F * sign + yawFollow;
        primary.zRot = 0.08F * sign;

        // 副手横跨胸前握持下段缠柄，与长镰斜角自然贴合。
        secondary.xRot = -0.66F + pitchFollow * 0.85F;
        secondary.yRot = 0.78F * sign + yawFollow;
        secondary.zRot = -0.20F * sign;
    }

    @SubscribeEvent
    public static void onRenderHand(final RenderHandEvent event) {
        if (event.getHand() != InteractionHand.OFF_HAND) {
            return;
        }
        final var player = Minecraft.getInstance().player;
        if (player != null && player.getMainHandItem().is(TheKerllos.REAPER.get())) {
            event.setCanceled(true);
        }
    }
}
