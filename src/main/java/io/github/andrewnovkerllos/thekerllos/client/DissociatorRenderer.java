// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DissociatorRenderer implements BlockEntityRenderer<DissociatorBlockEntity> {
    private static final ResourceLocation LEFT = new ResourceLocation(TheKerllos.MODID, "block/dissociator_left");
    private static final ResourceLocation RIGHT = new ResourceLocation(TheKerllos.MODID, "block/dissociator_right");

    public DissociatorRenderer(BlockEntityRendererProvider.Context context) {}

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(LEFT);
        event.register(RIGHT);
    }

    @Override
    public void render(DissociatorBlockEntity machine, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        var state = machine.getBlockState();
        if (!state.hasProperty(DissociatorBlock.FACING) || machine.getLevel() == null) return;
        var mc = Minecraft.getInstance();
        var modelRenderer = mc.getBlockRenderer().getModelRenderer();
        boolean running = state.getValue(BlockStateProperties.LIT);
        float angle = running ? (machine.getLevel().getGameTime() % 20 + partial) * 18f : 0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(DissociatorBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        for (int side = -1; side <= 1; side += 2) {
            var model = mc.getModelManager().getModel(side < 0 ? LEFT : RIGHT);
            pose.pushPose();
            double x = (8 + side * 3) / 16.0;
            pose.translate(x, 13.5 / 16, 0);
            // 齿尖沿圆周经过对侧辊面时留出机械间隙。
            if (running) pose.scale(0.92f, 0.92f, 1);
            pose.mulPose(Axis.ZP.rotationDegrees(side * angle));
            pose.translate(-x, -13.5 / 16, 0);
            modelRenderer.renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()), state,
                    model, 1, 1, 1, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }
}
