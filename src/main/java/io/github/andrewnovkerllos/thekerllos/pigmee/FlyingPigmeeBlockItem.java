// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import io.github.andrewnovkerllos.thekerllos.client.pigmee.FlyingPigmeeItemRenderer;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/**
 * 飞天猪咪物品：在客户端挂载自定义物品渲染器以呈现扇动的发光翅膀。
 */
public final class FlyingPigmeeBlockItem extends PigmeeFumoBlockItem {
    public FlyingPigmeeBlockItem(final Block block, final Properties properties, final String tooltipKey) {
        super(block, properties, tooltipKey);
    }

    @Override
    public void initializeClient(final Consumer<IClientItemExtensions> consumer) {
        FlyingPigmeeItemRenderer.initializeClient(consumer);
    }
}
