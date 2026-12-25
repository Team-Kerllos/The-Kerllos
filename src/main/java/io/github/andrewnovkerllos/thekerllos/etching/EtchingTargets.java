// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 蚀刻对象判定与机会上限规则。
 *
 * <p>M1 阶段覆盖本模组全部武器（含古植之心），并同步支持数据标签扩展；
 * 普通可蚀刻物品拥有 3 次蚀刻机会，第四态物品拥有 4 次蚀刻机会。</p>
 */
public final class EtchingTargets {
    public static final TagKey<Item> ETCHABLE_TARGETS =
            ItemTags.create(new ResourceLocation(TheKerllos.MODID, "etchable_targets"));

    public static final int STANDARD_OPPORTUNITIES = 3;
    public static final int FOURTH_STATE_OPPORTUNITIES = 4;

    private EtchingTargets() {
    }

    /** 判断物品是否可放入蚀刻台中槽作为蚀刻对象。 */
    public static boolean isEtchable(final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(ETCHABLE_TARGETS) || isBuiltInWeapon(stack.getItem());
    }

    private static boolean isBuiltInWeapon(final Item item) {
        return item == TheKerllos.KERLLOS_BLADE.get()
                || item == TheKerllos.VOID_BLADE.get()
                || item == TheKerllos.DAY_NIGHT_CYCLE.get()
                || item == TheKerllos.TIDAL_OATH.get()
                || item == TheKerllos.WIND_PERCH_BOW.get()
                || item == TheKerllos.FATE_CROSSBOW.get()
                || item == TheKerllos.USURPER.get()
                || item == TheKerllos.REAPER.get()
                || item == TheKerllos.HEART_OF_ANCIENT_PLANTS.get();
    }

    /** 返回该蚀刻对象的最大蚀刻机会次数（普通 3 次，第四态物品 4 次）。 */
    public static int maxOpportunities(final ItemStack stack) {
        return FourthState.isFourthStateItem(stack) ? FOURTH_STATE_OPPORTUNITIES : STANDARD_OPPORTUNITIES;
    }
}
