// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.tags;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Item tags used by the enrichment system. */
public final class TheKerllosTags {
    /**
     * Items in this tag are never converted by an enrichment basin and are never destroyed by one.
     * Every weapon, tool, accessory and other non-raw-material item belongs here by default.
     */
    public static final TagKey<Item> ENRICHMENT_BLACKLIST = TagKey.create(Registries.ITEM,
            new ResourceLocation(TheKerllos.MODID, "enrichment_blacklist"));

    private TheKerllosTags() {
    }
}
