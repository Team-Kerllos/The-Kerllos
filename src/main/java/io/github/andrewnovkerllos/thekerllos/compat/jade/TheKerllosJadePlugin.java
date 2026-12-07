// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jade;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.VoidRitualPedestalBlock;
import io.github.andrewnovkerllos.thekerllos.block.VoidSacrificeAltarBlock;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade (WAILA) integration: shows the item held by the basin, sacrifice altar, and ritual pedestal. */
@WailaPlugin
public final class TheKerllosJadePlugin implements IWailaPlugin {
    public static final ResourceLocation BASIN_HELD =
            new ResourceLocation(TheKerllos.MODID, "basin_held_item");
    public static final ResourceLocation ALTAR_HELD =
            new ResourceLocation(TheKerllos.MODID, "altar_held_item");
    public static final ResourceLocation PEDESTAL_HELD =
            new ResourceLocation(TheKerllos.MODID, "pedestal_held_item");

    @Override
    public void registerClient(final IWailaClientRegistration registration) {
        registration.registerBlockComponent(new HeldItemProvider(BASIN_HELD),
                SourceEnrichmentBasinBlock.class);
        registration.registerBlockComponent(new HeldItemProvider(ALTAR_HELD),
                VoidSacrificeAltarBlock.class);
        registration.registerBlockComponent(new HeldItemProvider(PEDESTAL_HELD),
                VoidRitualPedestalBlock.class);
    }
}
