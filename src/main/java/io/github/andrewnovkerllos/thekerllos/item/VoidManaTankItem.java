// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 虚无魔力储罐的物品形态：破坏时把罐内魔力写进 {@code BlockEntityTag}，
 * 因此放下后能原样恢复；悬浮窗会显示当前存量。
 */
public class VoidManaTankItem extends BlockItem {
    private static final String TAG_BLOCK_ENTITY = "BlockEntityTag";
    private static final String TAG_TANK = "Tank";
    private static final String TAG_AMOUNT = "Amount";

    public VoidManaTankItem(final Block block, final Properties properties) {
        super(block, properties);
    }

    /** 从物品 NBT 里读出存了多少 mB；没有存魔力的罐子返回 0。 */
    public static int storedMana(final ItemStack stack) {
        final CompoundTag be = stack.getTagElement(TAG_BLOCK_ENTITY);
        if (be == null || !be.contains(TAG_TANK, Tag.TAG_COMPOUND)) {
            return 0;
        }
        final CompoundTag tank = be.getCompound(TAG_TANK);
        // A corrupt FluidName (or a foreign fluid smuggled in by hand-written NBT) must not
        // show a fake amount: placement sanitizes it away, so the tooltip shows 0 too.
        if (!tank.contains("FluidName", Tag.TAG_STRING)) {
            return 0;
        }
        final net.minecraft.world.level.material.Fluid fluid;
        try {
            fluid = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(
                    new net.minecraft.resources.ResourceLocation(tank.getString("FluidName")));
        } catch (final net.minecraft.ResourceLocationException exception) {
            return 0;
        }
        if (fluid == null || !fluid.isSame(io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get())) {
            return 0;
        }
        return Math.max(0, Math.min(VoidManaTankBlockEntity.CAPACITY, tank.getInt(TAG_AMOUNT)));
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        final int amount = storedMana(stack);
        if (amount <= 0) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.thekerllos.void_mana_tank.stored",
                        amount, VoidManaTankBlockEntity.CAPACITY)
                .withStyle(ChatFormatting.AQUA));
    }
}
