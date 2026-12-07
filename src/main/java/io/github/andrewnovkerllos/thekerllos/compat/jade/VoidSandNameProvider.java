// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jade;

import io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock;
import io.github.andrewnovkerllos.thekerllos.item.VoidSandBlockItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * Jade 标题与图标覆盖：准星看向已埋入虚无反应核心的虚无沙时，
 * 同时更新标题为「埋有虚无反应核心的虚无沙」与左侧核心顶面方块图标。
 */
public class VoidSandNameProvider implements IBlockComponentProvider {
    private final ResourceLocation uid;

    public VoidSandNameProvider(final ResourceLocation uid) {
        this.uid = uid;
    }

    @Override
    public @Nullable IElement getIcon(final BlockAccessor accessor, final IPluginConfig config,
                                      final IElement currentIcon) {
        if (!hasCore(accessor)) {
            return currentIcon;
        }
        return IElementHelper.get().item(VoidSandBlockItem.createEmbeddedCoreStack(1));
    }

    @Override
    public void appendTooltip(final ITooltip tooltip, final BlockAccessor accessor,
                              final IPluginConfig config) {
        if (!hasCore(accessor)) {
            return;
        }
        tooltip.remove(Identifiers.CORE_OBJECT_NAME);
        tooltip.add(0, IThemeHelper.get().title(Component.translatable("block.thekerllos.void_sand.with_core")),
                Identifiers.CORE_OBJECT_NAME);
    }

    private static boolean hasCore(final BlockAccessor accessor) {
        return accessor.getBlockState().hasProperty(VoidSandBlock.HAS_CORE)
                && accessor.getBlockState().getValue(VoidSandBlock.HAS_CORE);
    }

    @Override
    public ResourceLocation getUid() {
        return this.uid;
    }
}
