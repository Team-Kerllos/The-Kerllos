// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem;
import net.minecraft.world.item.ItemStack;

/** 四角供魔与法杖充能共用单件余额。普通结晶按原有额定值，显式余额优先。 */
public final class SourceCarrier {
    private SourceCarrier() {}

    public static int available(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var tag = stack.getTagElement(ManaStorage.TAG_KEY);
        if (tag != null && !tag.isEmpty()) return Math.max(0, ManaStorage.get(tag, ManaAttribute.MANA1));
        return stack.is(TheKerllos.SOURCE_CRYSTAL.get()) ? SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB : 0;
    }

    /** 仅修改调用者分出的单件副本。未参与供魔的物品原样保留。 */
    public static int drainOne(ItemStack stack, int requested) {
        if (stack.getCount() != 1 || requested <= 0) return 0;
        int amount = available(stack);
        if (amount == 0) return 0;
        int used = Math.min(amount, requested);
        var tag = ManaStorage.itemTag(stack);
        ManaStorage.set(tag, ManaAttribute.MANA1, amount - used);
        if (ManaStorage.total(tag) == 0 && !(stack.is(TheKerllos.VOID_MANA_TANK_ITEM.get())
                && VoidManaTankItem.storedMana(stack) > 0)) {
            stack.shrink(1);
        }
        return used;
    }
}
