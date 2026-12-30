// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlock;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/**
 * 飞天猪咪部件渲染工具：绘制本体、左右扇动翼片与全亮发光翼纹。
 */
public final class FlyingPigmeeRendererHelper {
    private static final ResourceLocation BODY_MODEL = part("body");
    private static final ResourceLocation WING_LEFT_MODEL = part("wing_left");
    private static final ResourceLocation WING_RIGHT_MODEL = part("wing_right");
    private static final ResourceLocation WING_LEFT_EMISSIVE = part("wing_left_emissive");
    private static final ResourceLocation WING_RIGHT_EMISSIVE = part("wing_right_emissive");

    private static final float LEFT_PIVOT_X = 0.2125f;
    private static final float RIGHT_PIVOT_X = 0.7875f;
    private static final float WING_PIVOT_Y = 0.671875f;
    private static final float WING_PIVOT_Z = 0.525f;

    private static final RandomSource RAND = RandomSource.create();

    private FlyingPigmeeRendererHelper() {
    }

    private static ResourceLocation part(final String name) {
        return new ResourceLocation(TheKerllos.MODID, "block/flying_pigmee/" + name);
    }

    public static void registerModels(final ModelEvent.RegisterAdditional event) {
        event.register(BODY_MODEL);
        event.register(WING_LEFT_MODEL);
        event.register(WING_RIGHT_MODEL);
        event.register(WING_LEFT_EMISSIVE);
        event.register(WING_RIGHT_EMISSIVE);
    }

    static void renderBlock(final PigmeeFumoBlockEntity blockEntity, final BlockState renderState,
                            final float partialTick, final PoseStack poseStack,
                            final MultiBufferSource bufferSource, final int packedLight, final int packedOverlay) {
        final Level level = blockEntity.getLevel();
        final float time = (level != null ? (float) level.getGameTime() + partialTick : 0.0f)
                + (blockEntity.getBlockPos().hashCode() & 255) * 0.29f;
        final float bob = (0.65f + Mth.sin(time * 0.1f) * 0.45f) / 16.0f;
        final float flapAngle = 16.0f + Mth.sin(time * 0.22f) * 18.0f;

        poseStack.pushPose();
        poseStack.translate(0.0d, bob, 0.0d);
        final float yRot = rotationFor(renderState);
        if (yRot != 0.0f) {
            poseStack.translate(0.5d, 0.5d, 0.5d);
            poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
            poseStack.translate(-0.5d, -0.5d, -0.5d);
        }
        renderAnimatedParts(flapAngle, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }

    static void renderItem(final ItemDisplayContext displayContext, final PoseStack poseStack,
                           final MultiBufferSource bufferSource, final int packedLight, final int packedOverlay) {
        final float flapAngle;
        if (displayContext == ItemDisplayContext.GUI || displayContext == ItemDisplayContext.FIXED) {
            flapAngle = 22.5f;
        } else {
            final Minecraft mc = Minecraft.getInstance();
            final float time = mc.level != null ? (float) mc.level.getGameTime() + mc.getFrameTime() : 0.0f;
            final LivingEntity viewer = mc.player;
            final boolean airborne = (viewer instanceof Player player && player.getAbilities().flying)
                    || (viewer != null && viewer.isFallFlying());
            if (displayContext == ItemDisplayContext.HEAD) {
                flapAngle = airborne
                        ? 14.0f + Mth.sin(time * 0.52f) * 26.0f
                        : 18.0f + Mth.sin(time * 0.16f) * 10.0f;
            } else {
                flapAngle = 16.0f + Mth.sin(time * 0.22f) * 14.0f;
            }
        }
        renderAnimatedParts(flapAngle, poseStack, bufferSource, packedLight, packedOverlay);
    }

    private static void renderAnimatedParts(final float flapAngle, final PoseStack poseStack,
                                            final MultiBufferSource bufferSource,
                                            final int packedLight, final int packedOverlay) {
        final ModelManager modelManager = Minecraft.getInstance().getModelManager();
        final BakedModel body = modelManager.getModel(BODY_MODEL);
        final BakedModel wingLeft = modelManager.getModel(WING_LEFT_MODEL);
        final BakedModel wingRight = modelManager.getModel(WING_RIGHT_MODEL);
        final BakedModel wingLeftEmissive = modelManager.getModel(WING_LEFT_EMISSIVE);
        final BakedModel wingRightEmissive = modelManager.getModel(WING_RIGHT_EMISSIVE);

        final VertexConsumer cutout = bufferSource.getBuffer(Sheets.cutoutBlockSheet());
        renderModelQuads(body, poseStack.last(), cutout, packedLight, packedOverlay, false);
        renderWing(wingLeft, poseStack, cutout, LEFT_PIVOT_X, -flapAngle, packedLight, packedOverlay, false);
        renderWing(wingRight, poseStack, cutout, RIGHT_PIVOT_X, flapAngle, packedLight, packedOverlay, false);

        final VertexConsumer emissive =
                bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TextureAtlas.LOCATION_BLOCKS));
        renderWing(wingLeftEmissive, poseStack, emissive, LEFT_PIVOT_X, -flapAngle,
                LightTexture.FULL_BRIGHT, packedOverlay, true);
        renderWing(wingRightEmissive, poseStack, emissive, RIGHT_PIVOT_X, flapAngle,
                LightTexture.FULL_BRIGHT, packedOverlay, true);
    }

    private static void renderWing(final BakedModel model, final PoseStack poseStack,
                                   final VertexConsumer consumer, final float pivotX, final float angle,
                                   final int packedLight, final int packedOverlay, final boolean emissive) {
        poseStack.pushPose();
        poseStack.translate(pivotX, WING_PIVOT_Y, WING_PIVOT_Z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(angle));
        poseStack.translate(-pivotX, -WING_PIVOT_Y, -WING_PIVOT_Z);
        renderModelQuads(model, poseStack.last(), consumer, packedLight, packedOverlay, emissive);
        poseStack.popPose();
    }

    private static void renderModelQuads(final BakedModel model, final PoseStack.Pose pose,
                                         final VertexConsumer consumer, final int packedLight,
                                         final int packedOverlay, final boolean emissive) {
        if (model == Minecraft.getInstance().getModelManager().getMissingModel()) {
            return;
        }
        final RenderType queryType = emissive ? RenderType.translucent() : RenderType.cutout();
        for (final Direction dir : Direction.values()) {
            RAND.setSeed(42L);
            putQuads(pose, consumer, model.getQuads(null, dir, RAND, ModelData.EMPTY, queryType),
                    packedLight, packedOverlay, emissive);
        }
        RAND.setSeed(42L);
        putQuads(pose, consumer, model.getQuads(null, null, RAND, ModelData.EMPTY, queryType),
                packedLight, packedOverlay, emissive);
    }

    private static void putQuads(final PoseStack.Pose pose, final VertexConsumer consumer,
                                 final List<BakedQuad> quads, final int packedLight,
                                 final int packedOverlay, final boolean emissive) {
        for (final BakedQuad quad : quads) {
            final float shade = emissive ? 1.0f : shadeFor(quad);
            consumer.putBulkData(pose, quad, shade, shade, shade, packedLight, packedOverlay);
        }
    }

    private static float shadeFor(final BakedQuad quad) {
        if (!quad.isShade() || quad.getDirection() == null) {
            return 1.0f;
        }
        return switch (quad.getDirection()) {
            case DOWN -> 0.55f;
            case UP -> 1.0f;
            case NORTH, SOUTH -> 0.85f;
            case WEST, EAST -> 0.72f;
        };
    }

    private static float rotationFor(final BlockState state) {
        if (!state.hasProperty(PigmeeFumoBlock.FACING)) {
            return 0.0f;
        }
        return switch (state.getValue(PigmeeFumoBlock.FACING)) {
            case SOUTH -> -180.0f;
            case WEST -> -270.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
    }
}
