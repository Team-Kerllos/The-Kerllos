// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jade;

import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;

/**
 * Jade 标题覆盖：准星看向已埋入虚无反应核心的虚无沙时，显示「埋有虚无反应核心的虚无沙」。
 */
public class VoidSandNameProvider implements IBlockComponentProvider {
    private final ResourceLocation uid;

    public VoidSandNameProvider(final ResourceLocation uid) {
        this.uid = uid;
    }

    @Override
    public void appendTooltip(final ITooltip tooltip, final BlockAccessor accessor,
                              final IPluginConfig config) {
        if (!accessor.getBlockState().hasProperty(VoidSandBlock.HAS_CORE)
                || !accessor.getBlockState().getValue(VoidSandBlock.HAS_CORE)) {
            return;
        }
        tooltip.remove(Identifiers.CORE_OBJECT_NAME);
        tooltip.add(0, IThemeHelper.get().title(Component.translatable("block.thekerllos.void_sand.with_core")),
                Identifiers.CORE_OBJECT_NAME);
    }

    @Override
    public ResourceLocation getUid() {
        return this.uid;
    }
}
