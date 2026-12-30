// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.KerllosGrimoire;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GrimoireClientSetup {
    private GrimoireClientSetup() {
    }

    @SubscribeEvent
    public static void setup(final FMLClientSetupEvent event) {
        // 由观看者的认知决定封面，不把解锁状态写入可交易的书本。
        event.enqueueWork(() -> ItemProperties.register(ForgeRegistries.ITEMS.getValue(KerllosGrimoire.ID),
                new ResourceLocation(TheKerllos.MODID, "fourth_known"),
                (stack, level, entity, seed) -> ClientFourthState.isKnown() ? 1.0F : 0.0F));
    }
}
