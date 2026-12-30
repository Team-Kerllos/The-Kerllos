// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine.Node;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class LineRenderer implements BlockEntityRenderer<Node> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID,
            "textures/block/redglow_line.png");
    private static final RenderType BASE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(TEXTURE);
    // 每两格一个亮峰，沿用每刻 2 像素的速度。四格的路径相位包含两个完整脉冲。
    private static final int PULSE_SPACING = 32;
    private static final int SPEED = 2;
    private static final Direction[] SIDES = Direction.values();
    public LineRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override public void render(Node node, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        var l = node.getLevel();
        if (l == null || !(node.getBlockState().getBlock() instanceof ConstructLine.Dust)) return;
        int links = ConstructLine.visualLinks(l,node.getBlockPos());
        long now = l.getGameTime();
        pose.pushPose();
        pose.translate(.5,.012,.5);
        pose.scale(1/16f,1/16f,1/16f);
        draw(node,links,pose,buffers.getBuffer(BASE),light,now,partial,false);
        if (node.until > now)
            draw(node,links,pose,buffers.getBuffer(GLOW),LightTexture.FULL_BRIGHT,now,partial,true);
        pose.popPose();
    }

    private static void draw(Node node, int links, PoseStack pose, VertexConsumer out, int light,
                             long now, float partial, boolean glow) {
        float time = ((now % (PULSE_SPACING / SPEED)) + partial) * SPEED;
        int center = 255;
        if (glow) {
            float fade = 0;
            for (var d : SIDES) fade = Math.max(fade,node.brightness(d,now,partial));
            center = alpha(node.phase*16-time,fade);
        }
        quad(pose.last(),out,6,6,10,10,glow,light,center,center);
        for (var d : Direction.Plane.HORIZONTAL) {
            int arm = 1 << d.get2DDataValue();
            if ((links & arm)==0) continue;
            float fade = glow ? node.brightness(d,now,partial) : 1;
            if (fade <= 0) continue;
            float origin = glow ? node.offset(d)*16-time : 0;
            int sign = glow && node.incoming(d) ? -1 : 1;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-d.toYRot()));
            strip(pose.last(),out,glow,light,origin,sign,fade,false);
            if ((links & (arm << 4)) != 0) {
                pose.translate(0,8,-7.82);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                strip(pose.last(),out,glow,light,origin,sign,fade,true);
            }
            pose.popPose();
        }
    }

    private static void strip(PoseStack.Pose m, VertexConsumer v, boolean glow, int light,
                              float origin, int sign, float fade, boolean wall) {
        int end = wall ? 16 : 6;
        if (!glow) {
            quad(m,v,5,0,11,end,false,light,255,255);
            return;
        }
        // 两层使用相同的颗粒轮廓和 UV。只改变亮层透明度，不填充粉末之间的空隙。
        int edge = wall ? 24 : 8;
        int a = alpha(origin+sign*edge,fade);
        for (int i=0; i<end; i+=2) {
            int b = alpha(origin+sign*(edge-i-2),fade);
            quad(m,v,5,i,11,i+2,true,light,a,b);
            a = b;
        }
    }

    private static int alpha(float distance, float fade) {
        float x = .5f + .5f*Mth.cos(distance * (float)(2*Math.PI/PULSE_SPACING));
        return Math.round(fade*(52+193*x*x*x*x));
    }

    private static void quad(PoseStack.Pose m, VertexConsumer v, int x, int y, int u, int w,
                             boolean glow, int light, int a, int b) {
        point(m,v,x,y,glow,light,a);
        point(m,v,x,w,glow,light,b);
        point(m,v,u,w,glow,light,b);
        point(m,v,u,y,glow,light,a);
    }
    private static void point(PoseStack.Pose m, VertexConsumer v, int x, int y, boolean glow, int light, int alpha) {
        v.vertex(m.pose(),x-8,glow ? .008f : 0,y-8).color(255,255,255,alpha).uv(x/16f,(y+(glow?16:0))/32f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m.normal(),0,1,0).endVertex();
    }
}
