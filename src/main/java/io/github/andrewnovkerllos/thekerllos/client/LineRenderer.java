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

public final class LineRenderer implements BlockEntityRenderer<Node> {
    private static final RenderType TYPE = RenderType.entityCutoutNoCull(
            new ResourceLocation(TheKerllos.MODID,"textures/block/redglow_line.png"));
    public LineRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override public void render(Node node, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        var l = node.getLevel();
        if (l == null || !(node.getBlockState().getBlock() instanceof ConstructLine.Dust)) return;
        var p = node.getBlockPos();
        var out = buffers.getBuffer(TYPE);
        long now = l.getGameTime();
        float time = ((now & 31) + partial) * 2;
        boolean live = node.until > now;
        pose.pushPose();
        pose.translate(.5,.012,.5);
        pose.scale(1/16f,1/16f,1/16f);
        if (live) {
            float center = node.phase * 16 - time;
            band(pose.last(),out,7,9,center,center);
        } else quad(pose.last(),out,6,6,10,10,false,light);
        for (var d : Direction.Plane.HORIZONTAL) {
            var q = ConstructLine.link(l,p,d);
            var side = p.relative(d);
            if (q == null && (!l.hasChunkAt(side) || !ConstructLine.endpoint(l.getBlockState(side).getBlock()))) continue;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-d.toYRot()));
            boolean active = node.active(d,now);
            float origin = active ? node.offset(d)*16-time : 0;
            int sign = active && node.incoming(d) ? -1 : 1;
            // 面中心到边缘为 8 像素。上沿多铺出立面避让方块所用的 0.18 像素。
            boolean down = q != null && q.getY()<p.getY();
            strip(pose.last(),out,active,origin,sign,false,down,light);
            if (q != null && q.getY()>p.getY()) {
                pose.translate(0,8,-7.82);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                strip(pose.last(),out,active,origin,sign,true,false,light);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    private static void strip(PoseStack.Pose m, VertexConsumer v, boolean live, float origin, int sign,
                              boolean wall, boolean down, int light) {
        int end = wall ? 16 : 6;
        if (!live) {
            quad(m,v,5,0,11,end,false,light);
            return;
        }
        // 保持外缘颗粒，中央用连续的两像素红线。每两像素插值一次，转角共用中心亮度。
        quad(m,v,5,0,7,end,true,light);
        quad(m,v,9,0,11,end,true,light);
        int length = wall ? 16 : 7;
        int edge = wall ? 24 : 8;
        for (int i=0; i<length; i+=2) {
            int next = Math.min(length,i+2);
            band(m,v,down && i==0 ? -.18f : i,next,origin+sign*(edge-i),
                    next==7 ? origin : origin+sign*(edge-next));
        }
    }

    private static void band(PoseStack.Pose m, VertexConsumer v, float start, float end, float from, float to) {
        int a = color(from), b = color(to);
        glow(m,v,7,start,a);
        glow(m,v,7,end,b);
        glow(m,v,9,end,b);
        glow(m,v,9,start,a);
    }

    private static int color(float distance) {
        float x = .5f + .5f * net.minecraft.util.Mth.cos(distance * (float)(Math.PI/32));
        float peak = x*x*x*x;
        return ((180+(int)(75*x)) << 16) | ((20+(int)(235*peak)) << 8) | (18+(int)(237*peak));
    }

    private static void glow(PoseStack.Pose m, VertexConsumer v, int x, float y, int rgb) {
        // 固定采样亮层金色颗粒中心，避免透明纹理把脉冲截断。
        v.vertex(m.pose(),x-8,0,y-8).color(rgb>>16,(rgb>>8)&255,rgb&255,255).uv(7.5f/16,16.5f/32)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(m.normal(),0,1,0).endVertex();
    }
    private static void quad(PoseStack.Pose m, VertexConsumer v, int x, int y, int u, int w, boolean lit, int light) {
        point(m,v,x,y,lit,light);
        point(m,v,x,w,lit,light);
        point(m,v,u,w,lit,light);
        point(m,v,u,y,lit,light);
    }
    private static void point(PoseStack.Pose m, VertexConsumer v, int x, int y, boolean lit, int light) {
        v.vertex(m.pose(),x-8,0,y-8).color(255,255,255,255).uv(x/16f,(y+(lit?16:0))/32f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(lit ? LightTexture.FULL_BRIGHT : light)
                .normal(m.normal(),0,1,0).endVertex();
    }
}
