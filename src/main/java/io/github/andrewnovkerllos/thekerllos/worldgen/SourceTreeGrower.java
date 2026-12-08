// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.worldgen;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.grower.AbstractMegaTreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.jetbrains.annotations.Nullable;

/** 本源树苗的树形生长器：同时支持 1×1 单株（{@code source_tree}）与 2×2 合长（{@code mega_source_tree}）。 */
public final class SourceTreeGrower extends AbstractMegaTreeGrower {
    public static final ResourceKey<ConfiguredFeature<?, ?>> SOURCE_TREE_KEY = ResourceKey.create(
            Registries.CONFIGURED_FEATURE,
            new ResourceLocation(TheKerllos.MODID, "source_tree"));

    public static final ResourceKey<ConfiguredFeature<?, ?>> MEGA_SOURCE_TREE_KEY = ResourceKey.create(
            Registries.CONFIGURED_FEATURE,
            new ResourceLocation(TheKerllos.MODID, "mega_source_tree"));

    @Nullable
    @Override
    protected ResourceKey<ConfiguredFeature<?, ?>> getConfiguredFeature(
            final RandomSource random, final boolean hasFlowers) {
        return SOURCE_TREE_KEY;
    }

    @Nullable
    @Override
    protected ResourceKey<ConfiguredFeature<?, ?>> getConfiguredMegaFeature(final RandomSource random) {
        return MEGA_SOURCE_TREE_KEY;
    }
}
