// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jade;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyBlock;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.VoidRitualPedestalBlock;
import io.github.andrewnovkerllos.thekerllos.block.VoidSacrificeAltarBlock;
import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import net.minecraft.world.entity.item.ItemEntity;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade (WAILA) integration: shows held items and custom state titles for Kerllos blocks. */
@WailaPlugin
public final class TheKerllosJadePlugin implements IWailaPlugin {
    public static final ResourceLocation BASIN_HELD =
            new ResourceLocation(TheKerllos.MODID, "basin_held_item");
    public static final ResourceLocation ALTAR_HELD =
            new ResourceLocation(TheKerllos.MODID, "altar_held_item");
    public static final ResourceLocation PEDESTAL_HELD =
            new ResourceLocation(TheKerllos.MODID, "pedestal_held_item");
    public static final ResourceLocation CONSTRUCT_PEDESTAL_HELD =
            new ResourceLocation(TheKerllos.MODID, "construct_pedestal_held_item");
    public static final ResourceLocation VOID_SAND_NAME =
            new ResourceLocation(TheKerllos.MODID, "void_sand_name");

    @Override
    public void registerClient(final IWailaClientRegistration registration) {
        registration.registerBlockComponent(new HeldItemProvider(BASIN_HELD),
                SourceEnrichmentBasinBlock.class);
        registration.registerBlockComponent(new HeldItemProvider(ALTAR_HELD),
                VoidSacrificeAltarBlock.class);
        registration.registerBlockComponent(new HeldItemProvider(PEDESTAL_HELD),
                VoidRitualPedestalBlock.class);
        registration.registerBlockComponent(new HeldItemProvider(CONSTRUCT_PEDESTAL_HELD),
                AssemblyBlock.class);
        registration.registerEntityComponent(new IEntityComponentProvider() {
            private final ResourceLocation uid = new ResourceLocation(TheKerllos.MODID, "tempering");

            @Override
            public ResourceLocation getUid() {
                return uid;
            }

            @Override
            public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
                if (accessor.getEntity() instanceof ItemEntity drop
                        && drop.getItem().getItem() instanceof SourceGildedIngotItem) {
                    tooltip.add(SourceGildedIngotItem.progressLine(drop.getItem()));
                }
            }
        }, ItemEntity.class);
        final VoidSandNameProvider voidSandProvider = new VoidSandNameProvider(VOID_SAND_NAME);
        registration.registerBlockComponent(voidSandProvider, VoidSandBlock.class);
        registration.registerBlockIcon(voidSandProvider, VoidSandBlock.class);
    }
}
