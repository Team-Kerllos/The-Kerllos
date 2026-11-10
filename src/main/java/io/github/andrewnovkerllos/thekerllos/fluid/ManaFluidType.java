// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.fluid;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;

import java.util.function.Consumer;

/**
 * 魔力流体类型：四种魔力共用一套水贴图，靠 {@link IClientFluidTypeExtensions#getTintColor()}
 * 染色区分。等材质窗口画好专属流体贴图后，把 still / flowing 换成自己的即可。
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
