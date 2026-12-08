// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.worldgen;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.grower.AbstractTreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.jetbrains.annotations.Nullable;

/** 本源树苗的树形生长器，指向数据包中的 {@code thekerllos:source_tree} 特征配置。 */
public final class SourceTreeGrower extends AbstractTreeGrower {
    public static final ResourceKey<ConfiguredFeature<?, ?>> SOURCE_TREE_KEY = ResourceKey.create(
            Registries.CONFIGURED_FEATURE,
            new ResourceLocation(TheKerllos.MODID, "source_tree"));

    @Nullable
    @Override
    protected ResourceKey<ConfiguredFeature<?, ?>> getConfiguredFeature(
            final RandomSource random, final boolean hasFlowers) {
        return SOURCE_TREE_KEY;
    }
}
