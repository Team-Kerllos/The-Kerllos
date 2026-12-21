// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.ThrownTidalOath;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class ThrownTidalOathRenderer extends EntityRenderer<ThrownTidalOath> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID, "textures/entity/tidal_oath.png");
    private final ModelPart model;

    public ThrownTidalOathRenderer(EntityRendererProvider.Context context) {
        super(context);
        MeshDefinition mesh = new MeshDefinition();
        var parts = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -5, -0.5F, 1, 22, 1)
                .texOffs(4, 0).addBox(-3.5F, -7, -0.5F, 7, 2, 1)
                .texOffs(4, 4).addBox(-1, -7, -1, 2, 2, 2)
                .texOffs(12, 4).addBox(-1, 16, -1, 2, 2, 2)
                .texOffs(4, 9).addBox(-0.5F, -17, -0.5F, 1, 10, 1)
                .texOffs(8, 9).addBox(-3.5F, -15, -0.5F, 1, 8, 1)
                .texOffs(12, 9).addBox(2.5F, -15, -0.5F, 1, 8, 1);
        mesh.getRoot().addOrReplaceChild("tidal_oath", parts, PartPose.ZERO);
        model = LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    @Override
    public void render(ThrownTidalOath trident, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial, trident.yRotO, trident.getYRot()) - 90));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial, trident.xRotO, trident.getXRot()) + 90));
        model.render(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(trident, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownTidalOath entity) {
        return TEXTURE;
    }
}
