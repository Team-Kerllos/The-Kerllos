// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public final class FateArrowRenderer extends ArrowRenderer<FateArrow> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID, "textures/entity/fate_arrow.png");

    public FateArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(FateArrow arrow) {
        return TEXTURE;
    }
}
