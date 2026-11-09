// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.world.item.Item;

/**
 * 本源魔力透镜：数据驱动地通过 curios:kerllos 物品标签装进凯尔洛斯饰品槽，
 * 因此本类不需要依赖 Curios 的代码。具体效果后续再设计。
 */
public class SourceManaLensItem extends Item {
    public SourceManaLensItem(final Properties properties) {
        super(properties.stacksTo(1));
    }
}
