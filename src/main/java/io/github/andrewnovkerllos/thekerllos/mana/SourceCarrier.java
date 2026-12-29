// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem;
import io.github.andrewnovkerllos.thekerllos.item.CreativeGravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 仪式阵四角供魔、蚀刻台供能、法杖充能与合成守恒共用的单件本源读数。固有本源仅在无显式余额标签时生效。 */
public final class SourceCarrier {
    /** 通用本源供能物标签：仪式阵四角供魔与蚀刻台能源槽共用。 */
    public static final TagKey<Item> SOURCE_ENERGY_PROVIDERS =
            ItemTags.create(new ResourceLocation(TheKerllos.MODID, "source_energy_providers"));

    public static final int SOURCE_BLOCK_INHERENT = SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB;
    public static final int SOURCE_STAIRS_INHERENT = SOURCE_BLOCK_INHERENT;
    public static final int SOURCE_SLAB_INHERENT = SOURCE_BLOCK_INHERENT / 2;

    private SourceCarrier() {}

    /** 普通物品（无显式 {@code thekerllos:mana} 标签）自带的固有本源值。 */
    public static int inherentSource(final Item item) {
        if (item == TheKerllos.BRAVE_FRUIT.get()) {
            return 2 * SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB;
        }
        if (item == TheKerllos.SOURCE_CRYSTAL.get()) {
            return SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB;
        }
        if (item == TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get()
                || item == TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()
                || item == TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get()
                || item == TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM.get()) {
            return SOURCE_BLOCK_INHERENT;
        }
        if (item == TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get()) {
            return SOURCE_STAIRS_INHERENT;
        }
        if (item == TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get()) {
            return SOURCE_SLAB_INHERENT;
        }
        return 0;
    }

    /** 判断物品是否可作为通用本源供能物（属于通用本源供能物标签或携带正值本源 NBT，且非引力法杖）。 */
    public static boolean isSourceEnergyProvider(final ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof GravityStaffItem
                || stack.getItem() instanceof CreativeGravityStaffItem) {
            return false;
        }
        if (available(stack) <= 0) {
            return false;
        }
        final var tag = stack.getTagElement(ManaStorage.TAG_KEY);
        return stack.is(SOURCE_ENERGY_PROVIDERS)
                || (tag != null && ManaStorage.get(tag, ManaAttribute.MANA1) > 0)
                || inherentSource(stack.getItem()) > 0;
    }

    public static int available(final ItemStack stack) {
        // 放在四角的引力法杖也不能作为供魔载体。
        if (stack.isEmpty() || stack.getItem() instanceof GravityStaffItem
                || stack.getItem() instanceof CreativeGravityStaffItem) return 0;
        final var tag = stack.getTagElement(ManaStorage.TAG_KEY);
        if (tag != null && !tag.isEmpty()) return Math.max(0, ManaStorage.get(tag, ManaAttribute.MANA1));
        return inherentSource(stack.getItem());
    }

    /** 仅修改调用者分出的单件副本。未参与供魔的物品原样保留。 */
    public static int drainOne(final ItemStack stack, final int requested) {
        if (stack.getCount() != 1 || requested <= 0) return 0;
        final int amount = available(stack);
        if (amount == 0) return 0;
        final int used = Math.min(amount, requested);
        final var tag = ManaStorage.itemTag(stack);
        ManaStorage.set(tag, ManaAttribute.MANA1, amount - used);
        if (ManaStorage.total(tag) == 0 && !(stack.is(TheKerllos.VOID_MANA_TANK_ITEM.get())
                && VoidManaTankItem.storedMana(stack) > 0)) {
            stack.shrink(1);
        }
        return used;
    }
}
