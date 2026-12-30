// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlock;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/**
 * 猪咪方块实体渲染器：负责原地旋转中的猪咪以及常驻动态渲染的飞天猪咪。
 */
public final class PigmeeFumoRenderer implements BlockEntityRenderer<PigmeeFumoBlockEntity> {
    private static final RandomSource RAND = RandomSource.create();

    public PigmeeFumoRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final PigmeeFumoBlockEntity blockEntity, final float partialTick, final PoseStack poseStack,
                       final MultiBufferSource bufferSource, final int packedLight, final int packedOverlay) {
        final BlockState state = blockEntity.getBlockState();
        final Level level = blockEntity.getLevel();
        if (level != null
                && !blockEntity.isAnimated()
                && !PigmeeFumoBlock.alwaysUsesBlockEntityRenderer(state)) {
            return;
        }

        final boolean spinning = blockEntity.isSpinning();
        final BlockState renderState = spinning && state.hasProperty(PigmeeFumoBlock.FACING)
                ? state.setValue(PigmeeFumoBlock.FACING, Direction.NORTH)
                : state;

        poseStack.pushPose();
        if (spinning) {
            poseStack.translate(0.5d, 0.0d, 0.5d);
            poseStack.mulPose(Axis.YP.rotationDegrees(blockEntity.getRenderYRot(partialTick)));
            poseStack.translate(-0.5d, 0.0d, -0.5d);
        }

        if (state.is(PigmeeRegistry.FLYING_PIGMEE_FUMO.get())) {
            FlyingPigmeeRendererHelper.renderBlock(
                    blockEntity, renderState, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        } else {
            final BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
            final BakedModel model = dispatcher.getBlockModel(renderState);
            final ModelData modelData = ModelData.EMPTY;
            final BlockPos pos = blockEntity.getBlockPos();

            if (level != null) {
                final ModelBlockRenderer blockRenderer = dispatcher.getModelRenderer();
                for (final RenderType renderType : model.getRenderTypes(renderState, RAND, modelData)) {
                    blockRenderer.tesselateBlock(
                            level, model, renderState, pos, poseStack,
                            bufferSource.getBuffer(renderType),
                            false, RAND, 42L, packedOverlay, modelData, renderType);
                }
            } else {
                final int color = Minecraft.getInstance().getBlockColors().getColor(renderState, null, null, 0);
                final float r = ((color >> 16) & 0xFF) / 255.0f;
                final float g = ((color >> 8) & 0xFF) / 255.0f;
                final float b = (color & 0xFF) / 255.0f;
                final PoseStack.Pose pose = poseStack.last();
                for (final RenderType renderType : model.getRenderTypes(renderState, RAND, modelData)) {
                    final VertexConsumer consumer = bufferSource.getBuffer(renderType);
                    for (final Direction dir : Direction.values()) {
                        RAND.setSeed(42L);
                        renderQuads(pose, consumer, model.getQuads(renderState, dir, RAND, modelData, renderType),
                                r, g, b, packedLight, packedOverlay);
                    }
                    RAND.setSeed(42L);
                    renderQuads(pose, consumer, model.getQuads(renderState, null, RAND, modelData, renderType),
                            r, g, b, packedLight, packedOverlay);
                }
            }
        }
        poseStack.popPose();
    }

    private static void renderQuads(final PoseStack.Pose pose, final VertexConsumer consumer,
                                    final List<BakedQuad> quads, final float r, final float g, final float b,
                                    final int packedLight, final int packedOverlay) {
        for (final BakedQuad quad : quads) {
            final float shade = getShade(quad);
            final float qr = quad.isTinted() ? Mth.clamp(r, 0.0f, 1.0f) * shade : shade;
            final float qg = quad.isTinted() ? Mth.clamp(g, 0.0f, 1.0f) * shade : shade;
            final float qb = quad.isTinted() ? Mth.clamp(b, 0.0f, 1.0f) * shade : shade;
            consumer.putBulkData(pose, quad, qr, qg, qb, 1.0f, packedLight, packedOverlay, true);
        }
    }

    private static float getShade(final BakedQuad quad) {
        if (!quad.isShade() || quad.getDirection() == null) {
            return 1.0f;
        }
        return switch (quad.getDirection()) {
            case DOWN -> 0.5f;
            case UP -> 1.0f;
            case NORTH, SOUTH -> 0.8f;
            case WEST, EAST -> 0.6f;
        };
    }
}
