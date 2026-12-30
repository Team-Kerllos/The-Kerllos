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
        boolean live = node.until > l.getGameTime();
        int step = (int)(l.getGameTime()%8)*2;
        pose.pushPose();
        pose.translate(.5,.012,.5);
        pose.scale(1/16f,1/16f,1/16f);
        quad(pose.last(),out,6,6,10,10,live,light);
        for (var d : Direction.Plane.HORIZONTAL) {
            var q = ConstructLine.link(l,p,d);
            var side = p.relative(d);
            if (q == null && (!l.hasChunkAt(side) || !ConstructLine.endpoint(l.getBlockState(side).getBlock()))) continue;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-d.toYRot()));
            boolean enter = (node.flow & 7) == d.ordinal();
            boolean active = live && (enter || node.flow >> 3 == d.ordinal());
            strip(pose.last(),out,0,6,active,enter ? step-2 : 12-step,light);
            if (q != null && q.getY()>p.getY()) {
                pose.translate(0,8,-7.82);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                strip(pose.last(),out,0,16,active,enter ? step : 14-step,light);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    private static void strip(PoseStack.Pose m, VertexConsumer v, int lo, int hi, boolean live, int step, int light) {
        if (live && step>=lo && step<hi) {
            if (step>lo) quad(m,v,5,lo,11,step,false,light);
            quad(m,v,5,step,11,step+2,true,light);
            if (step+2<hi) quad(m,v,5,step+2,11,hi,false,light);
        } else quad(m,v,5,lo,11,hi,false,light);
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
