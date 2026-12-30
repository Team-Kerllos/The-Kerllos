// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 猪咪客户端模型与渲染器注册。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PigmeeClientEvents {
    private PigmeeClientEvents() {
    }

    @SubscribeEvent
    public static void registerRenderers(final EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PigmeeRegistry.PIGMEE_FUMO_BE.get(), PigmeeFumoRenderer::new);
    }

    @SubscribeEvent
    public static void registerAdditionalModels(final ModelEvent.RegisterAdditional event) {
        FlyingPigmeeRendererHelper.registerModels(event);
    }

    @SubscribeEvent
    public static void modifyBakingResult(final ModelEvent.ModifyBakingResult event) {
        wrapBlockModels(event, PigmeeRegistry.PIGMEE_FUMO.get());
        wrapBlockModels(event, PigmeeRegistry.WINGED_PIGMEE_FUMO.get());

        wrapItemModel(event, "pigmee_fumo", false);
        wrapItemModel(event, "winged_pigmee_fumo", false);
        wrapItemModel(event, "flying_pigmee_fumo", true);
    }

    private static void wrapBlockModels(final ModelEvent.ModifyBakingResult event, final Block block) {
        for (final BlockState state : block.getStateDefinition().getPossibleStates()) {
            event.getModels().computeIfPresent(
                    BlockModelShaper.stateToModelLocation(state),
                    (id, model) -> new PigmeeBlockBakedModel(model));
        }
    }

    private static void wrapItemModel(final ModelEvent.ModifyBakingResult event,
                                      final String path, final boolean flying) {
        final ModelResourceLocation location =
                new ModelResourceLocation(new ResourceLocation(TheKerllos.MODID, path), "inventory");
        event.getModels().computeIfPresent(
                location,
                (id, model) -> flying ? new FlyingPigmeeBakedModel(model) : new SpinningPigmeeBakedModel(model));
    }
}
