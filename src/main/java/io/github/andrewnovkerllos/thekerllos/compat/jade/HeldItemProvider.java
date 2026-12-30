// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jade;

import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.client.ClientFourthState;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade line that shows the single item held by a Kerllos block: the source enrichment basin's
 * pedestal item and the void sacrifice altar's offering. The item is synced to the client with
 * the block entity, so the client-side accessor can read it directly.
 */
public class HeldItemProvider implements IBlockComponentProvider {
    private final ResourceLocation uid;

    public HeldItemProvider(final ResourceLocation uid) {
        this.uid = uid;
    }

    @Override
    public void appendTooltip(final ITooltip tooltip, final BlockAccessor accessor,
                              final IPluginConfig config) {
        final BlockEntity blockEntity = accessor.getBlockEntity();
        final ItemStack held = heldItem(blockEntity);
        if (held.isEmpty()) {
            return;
        }
        if (!ClientFourthState.isKnown() && FourthState.isFourthStateItem(held)) {
            tooltip.add(Component.literal("????????")
                    .withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(tooltip.getElementHelper().item(held));
        tooltip.add(formatLabel(blockEntity, held));
        if (held.getItem() instanceof SourceGildedIngotItem && !(blockEntity instanceof AssemblyEntity)) {
            tooltip.add(SourceGildedIngotItem.progressLine(held));
        }
    }

    private static Component formatLabel(final BlockEntity blockEntity, final ItemStack held) {
        final boolean showCount = held.getCount() > 1
                || (blockEntity instanceof AssemblyEntity assembly && !assembly.table);
        return showCount
                ? Component.literal(held.getCount() + " × ").append(held.getHoverName())
                : held.getHoverName();
    }

    private static ItemStack heldItem(final BlockEntity blockEntity) {
        if (blockEntity instanceof SourceEnrichmentBasinBlockEntity basin) {
            return basin.getHeld();
        }
        if (blockEntity instanceof VoidSacrificeAltarBlockEntity altar) {
            return altar.getHeld();
        }
        if (blockEntity instanceof VoidRitualPedestalBlockEntity pedestal) {
            return pedestal.getHeld();
        }
        if (blockEntity instanceof AssemblyEntity assembly) {
            return assembly.table ? assembly.result() : assembly.items.getItem(0);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public ResourceLocation getUid() {
        return this.uid;
    }
}
