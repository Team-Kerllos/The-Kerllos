// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.fluid;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;

import java.util.function.Consumer;

/**
 * 魔力流体类型：每种魔力使用专属动态贴图（textures/block/mana_&lt;属性&gt;_still|flow），
 * 贴图已按主题色画好，渲染时不再染色（{@code NO_TINT}）。
 */
public class ManaFluidType extends FluidType {
    private final int tint;
    private final ResourceLocation still;
    private final ResourceLocation flowing;

    public ManaFluidType(final int tint, final ResourceLocation still, final ResourceLocation flowing) {
        super(FluidType.Properties.create()
                .density(1200)
                .viscosity(1400)
                .lightLevel(4)
                .canConvertToSource(false));
        this.tint = tint;
        this.still = still;
        this.flowing = flowing;
    }

    @Override
    public void initializeClient(final Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return flowing;
            }

            @Override
            public int getTintColor() {
                return tint;
            }
        });
    }
}
