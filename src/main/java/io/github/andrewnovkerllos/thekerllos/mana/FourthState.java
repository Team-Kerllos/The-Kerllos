// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 第四态保密机制：带 {@link #ITEM_TAG} 物品标签的物品对没有 {@link #TAG_KEY} 玩家标记的人不可见。
 * 物品标签是数据驱动的（目前留空），后续第四态内容只需把物品写进
 * {@code data/thekerllos/tags/items/fourth_state.json}。
 */
public final class FourthState {
    /** 玩家持久化标记：true 表示该玩家已经知晓第四态。 */
    public static final String TAG_KEY = "thekerllos:fourth_state";
    /** 第四态相关物品标签；客户端 JEI 隐藏与悬浮窗乱码都据此判定。 */
    public static final TagKey<Item> ITEM_TAG =
            ItemTags.create(new ResourceLocation(TheKerllos.MODID, "fourth_state"));

    private FourthState() {
    }

    public static boolean isKnown(final Player player) {
        return player.getPersistentData().getBoolean(TAG_KEY);
    }

    public static void setKnown(final Player player, final boolean known) {
        player.getPersistentData().putBoolean(TAG_KEY, known);
    }

    /** 死亡/维度克隆不会带走 persistent data 根节点，这里手动交接标记。 */
    public static void copy(final Player from, final Player to) {
        to.getPersistentData().putBoolean(TAG_KEY, isKnown(from));
    }

    public static boolean isFourthStateItem(final ItemStack stack) {
        return !stack.isEmpty() && stack.is(ITEM_TAG);
    }
}
