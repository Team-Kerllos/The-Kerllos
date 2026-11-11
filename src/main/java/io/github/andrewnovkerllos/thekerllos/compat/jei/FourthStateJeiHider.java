// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.client.ClientFourthState;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 在 JEI 运行时里按玩家标记增删第四态物品。
 *
 * <p>隐藏只针对物品列表；配方页仍会引用这些物品（JEI 的配方内容不随物品列表移除），
 * 所以悬浮窗乱码由 {@code FourthStateTooltip} 负责兜底。</p>
 */
public final class FourthStateJeiHider {
    private static IJeiRuntime runtime;
    private static Runnable listener;
    private static boolean hidden;

    private FourthStateJeiHider() {
    }

    public static void attach(final IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        if (listener == null) {
            listener = FourthStateJeiHider::apply;
            ClientFourthState.addListener(listener);
        }
        // JEI 刚建好时物品一定都在列表里，强制按当前标记同步一次。
        hidden = false;
        apply();
    }

    public static void detach() {
        if (listener != null) {
            ClientFourthState.removeListener(listener);
            listener = null;
        }
        runtime = null;
        hidden = false;
    }

    private static void apply() {
        if (runtime == null) {
            return;
        }
        final boolean shouldHide = !ClientFourthState.isKnown();
        if (shouldHide == hidden) {
            return;
        }
        final List<ItemStack> stacks = taggedStacks();
        if (stacks.isEmpty()) {
            hidden = shouldHide;
            return;
        }
        final IIngredientManager manager = runtime.getIngredientManager();
        if (shouldHide) {
            manager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, stacks);
        } else {
            manager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, stacks);
        }
        hidden = shouldHide;
    }

    private static List<ItemStack> taggedStacks() {
        final List<ItemStack> stacks = new ArrayList<>();
        for (final Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(FourthState.ITEM_TAG)) {
            stacks.add(new ItemStack(holder.value()));
        }
        return stacks;
    }
}
