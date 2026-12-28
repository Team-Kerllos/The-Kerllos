// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;

import java.util.Map;
import java.util.WeakHashMap;

public final class AssemblyRenderer implements BlockEntityRenderer<AssemblyEntity> {
    private final Map<BakedModel, Float> bases = new WeakHashMap<>();

    public AssemblyRenderer(BlockEntityRendererProvider.Context context) {}

    // 按实际模型最低顶点贴住台面，半砖和带脚座的方块也不会悬空。
    private static float bottom(BakedModel model) {
        float low = 1;
        var random = RandomSource.create(42);
        for (int i = -1; i < 6; i++) {
            for (var quad : model.getQuads(null, i < 0 ? null : Direction.from3DDataValue(i), random)) {
                int[] data = quad.getVertices();
                for (int j = 1; j < data.length; j += data.length / 4) low = Math.min(low, Float.intBitsToFloat(data[j]));
            }
        }
        return low == 1 ? 0 : low;
    }

    @Override public void render(AssemblyEntity tile, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        var stack = tile.table ? tile.result() : tile.items.getItem(0);
        if (stack.isEmpty()) return;
        var renderer = Minecraft.getInstance().getItemRenderer();
        var model = renderer.getModel(stack, tile.getLevel(), null, 0);
        boolean block = stack.getItem() instanceof BlockItem && model.isGui3d();
        float scale = block ? .46F : .58F;
        float lift = block ? .5F - bases.computeIfAbsent(model, AssemblyRenderer::bottom) : 1F/32;
        pose.pushPose();
        pose.translate(.5, (tile.table ? 15 : 14)/16.0 + lift * scale + .001, .5);
        if (!block) pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.scale(scale, scale, scale);
        renderer.render(stack, ItemDisplayContext.NONE, false, pose, buffers, light, overlay, model);
        pose.popPose();
    }
}
