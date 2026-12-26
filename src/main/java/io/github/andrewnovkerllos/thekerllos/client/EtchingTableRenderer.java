// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.joml.Matrix4f;

public final class EtchingTableRenderer implements BlockEntityRenderer<TableEntity> {
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(
            new ResourceLocation(TheKerllos.MODID, "textures/misc/etching_orb.png"), false);
    private static final int TICKS_PER_COLOR = 40;
    private static final int SEGMENTS = 24;
    private static final float[] X = new float[SEGMENTS + 1];
    private static final float[] Y = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = 2 * Math.PI * i / SEGMENTS;
            X[i] = (float) Math.cos(angle);
            Y[i] = (float) Math.sin(angle);
        }
    }

    private final EntityRenderDispatcher dispatcher;

    public EtchingTableRenderer(BlockEntityRendererProvider.Context context) {
        dispatcher = context.getEntityRenderer();
    }

    @Override
    public void render(TableEntity table, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        var level = table.getLevel();
        if (level == null || table.isRemoved()) return;
        int phases = table.getBlockState().is(TheKerllos.FOUR_PHASE_ETCHING_TABLE.get()) ? 4 : 3;
        float time = level.getGameTime() % (phases * TICKS_PER_COLOR) + partialTick;
        float phase = time / TICKS_PER_COLOR;
        int index = (int) phase;
        float t = phase - index;
        int color = FastColor.ARGB32.lerp(t * t * (3 - 2 * t),
                ManaTooltipText.colorOf(index % phases), ManaTooltipText.colorOf((index + 1) % phases));
        if (table.getTotalMana() > 0) {
            var stored = table.getStoredAttribute();
            color = stored != null ? ManaTooltipText.colorOf(stored.ordinal())
                    : ClientFourthState.isKnown() ? 0xFFFFFF : 0xA5A5A5;
        }
        float pulse = (float) Math.cos(phase * 2 * Math.PI);
        poses.pushPose();
        poses.translate(0.5, 6.5 / 16.0, 0.5);
        poses.mulPose(dispatcher.cameraOrientation());
        float radius = (2.7f + 0.12f * pulse) / 16;
        poses.scale(radius, radius, radius);
        var matrix = poses.last().pose();
        var vertices = buffers.getBuffer(GLOW);

        // 朝向视点的可见半球。白热核心、饱和外壳和衰减光晕共用一层，避免透明面重叠。
        int hot = FastColor.ARGB32.lerp(0.78f, color, 0xFFFFFF);
        int edge = FastColor.ARGB32.lerp(0.32f, color, 0xFFFFFF);
        band(vertices, matrix, 0, 1, 0xFFFFFFFF, 0.32f, 0.948f, hot | 0xFF000000);
        band(vertices, matrix, 0.32f, 0.948f, hot | 0xFF000000, 0.83f, 0.558f, color | 0xFF000000);
        band(vertices, matrix, 0.83f, 0.558f, color | 0xFF000000, 1, 0, edge | 0xEF000000);
        band(vertices, matrix, 1, 0, edge | 0xEF000000, 1.07f, 0, color | 0x80000000);
        band(vertices, matrix, 1.07f, 0, color | 0x80000000, 1.55f, 0, color);
        poses.popPose();
    }

    private static void band(VertexConsumer out, Matrix4f matrix, float r0, float z0, int inner,
                             float r1, float z1, int outer) {
        for (int i = 0; i < SEGMENTS; i++) {
            vertex(out, matrix, i, r0, z0, inner);
            vertex(out, matrix, i, r1, z1, outer);
            vertex(out, matrix, i + 1, r1, z1, outer);
            vertex(out, matrix, i + 1, r0, z0, inner);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, int i, float r, float z, int color) {
        out.vertex(matrix, X[i] * r, Y[i] * r, z).color(color).uv(0.5f, 0.5f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(0, 0, 1).endVertex();
    }
}
