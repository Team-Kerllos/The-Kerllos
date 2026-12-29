// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

@Mixin(StonecutterMenu.class)
abstract class StonecutterMenuMixin {
    @Shadow(aliases = "f_40289_", remap = false) private ItemStack input;

    // 原版只比较物品类型，同种砖直接换堆时需要让原版重算配方与产物。
    @Inject(method = {"slotsChanged", "m_6199_"}, at = @At("HEAD"), remap = false)
    private void thekerllos$refreshMana(Container container, CallbackInfo ci) {
        ItemStack next = ((StonecutterMenu)(Object)this).getSlot(0).getItem();
        if (!input.isEmpty() && next.is(input.getItem())
                && !Objects.equals(input.getTagElement(ManaStorage.TAG_KEY), next.getTagElement(ManaStorage.TAG_KEY))) {
            input = ItemStack.EMPTY;
        }
    }
}
