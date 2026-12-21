// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.entity.WindField;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class WindFieldRenderer extends EntityRenderer<WindField> {
    private final ItemRenderer renderer;
    private final ItemStack[] icons = {ItemStack.EMPTY, new ItemStack(Items.SNOWBALL), new ItemStack(Items.ARROW),
            new ItemStack(Items.SPECTRAL_ARROW), new ItemStack(Items.TRIDENT), new ItemStack(Items.EGG),
            new ItemStack(Items.FIRE_CHARGE), new ItemStack(Items.FIRE_CHARGE)};

    public WindFieldRenderer(EntityRendererProvider.Context context) {
        super(context);
        renderer = context.getItemRenderer();
    }

    @Override public void render(WindField field, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        for (int slot = 0; slot < WindField.LIMIT; slot++) {
            int icon = field.icon(slot);
            if (icon == 0 || icon >= icons.length) break;
            var offset = field.orbit(slot, partial);
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(Axis.ZP.rotationDegrees((field.tickCount + partial) * 10 + slot * 30));
            float scale = icon == 6 ? 1.35F : 0.8F;
            pose.scale(scale, scale, scale);
            renderer.renderStatic(icons[icon], ItemDisplayContext.FIXED, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    pose, buffers, field.level(), slot);
            pose.popPose();
        }
    }

    @Override public ResourceLocation getTextureLocation(WindField field) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
