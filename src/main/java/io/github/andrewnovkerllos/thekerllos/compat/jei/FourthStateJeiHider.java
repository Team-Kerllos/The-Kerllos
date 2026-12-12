// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.client.ClientFourthState;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fluids.FluidStack;

import java.util.function.Consumer;

import java.util.ArrayList;
import java.util.List;

/**
 * 在 JEI 运行时里按玩家标记增删第四态物品与流体。
 *
 * <p>同时监听 {@link TagsUpdatedEvent}，避免 JEI 早于标签同步包启动导致首次登录与切服漏隐藏；
 * 隐藏只针对列表，配方页乱码仍由 {@code FourthStateTooltip} 兜底。</p>
 */
public final class FourthStateJeiHider {
    private static final List<ItemStack> HIDDEN_ITEMS = new ArrayList<>();
    private static final List<FluidStack> HIDDEN_FLUIDS = new ArrayList<>();
    private static final Consumer<TagsUpdatedEvent> TAGS_LISTENER = FourthStateJeiHider::onTagsUpdated;
    private static IJeiRuntime runtime;
    private static Runnable listener;

    private FourthStateJeiHider() {
    }

    public static void attach(final IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        HIDDEN_ITEMS.clear();
        HIDDEN_FLUIDS.clear();
        if (listener == null) {
            listener = FourthStateJeiHider::apply;
            ClientFourthState.addListener(listener);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, TagsUpdatedEvent.class, TAGS_LISTENER);
        }
        apply();
    }

    public static void detach() {
        if (listener != null) {
            ClientFourthState.removeListener(listener);
            MinecraftForge.EVENT_BUS.unregister(TAGS_LISTENER);
            listener = null;
        }
        HIDDEN_ITEMS.clear();
        HIDDEN_FLUIDS.clear();
        runtime = null;
    }

    private static void onTagsUpdated(final TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED
                || runtime == null) {
            return;
        }
        restoreHidden(runtime.getIngredientManager());
        apply();
    }

    private static void apply() {
        if (runtime == null) {
            return;
        }
        final IIngredientManager manager = runtime.getIngredientManager();
        if (ClientFourthState.isKnown()) {
            restoreHidden(manager);
            return;
        }
        final List<ItemStack> toHideItems = new ArrayList<>();
        for (final ItemStack stack : manager.getAllIngredients(VanillaTypes.ITEM_STACK)) {
            if (FourthState.isFourthStateItem(stack)) {
                toHideItems.add(stack);
            }
        }
        if (!toHideItems.isEmpty()) {
            manager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, toHideItems);
            HIDDEN_ITEMS.addAll(toHideItems);
        }
        final List<FluidStack> toHideFluids = new ArrayList<>();
        for (final FluidStack fluid : manager.getAllIngredients(ForgeTypes.FLUID_STACK)) {
            if (fluid.getFluid().isSame(ManaFluids.FOURTH.source.get())) {
                toHideFluids.add(fluid);
            }
        }
        if (!toHideFluids.isEmpty()) {
            manager.removeIngredientsAtRuntime(ForgeTypes.FLUID_STACK, toHideFluids);
            HIDDEN_FLUIDS.addAll(toHideFluids);
        }
    }

    private static void restoreHidden(final IIngredientManager manager) {
        if (!HIDDEN_ITEMS.isEmpty()) {
            manager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.copyOf(HIDDEN_ITEMS));
            HIDDEN_ITEMS.clear();
        }
        if (!HIDDEN_FLUIDS.isEmpty()) {
            manager.addIngredientsAtRuntime(ForgeTypes.FLUID_STACK, List.copyOf(HIDDEN_FLUIDS));
            HIDDEN_FLUIDS.clear();
        }
    }
}
