// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity;
import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;

import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** 先于方块菜单和方块放置处理，潜行同样生效。 */
public final class ConstructionTransfer {
    private ConstructionTransfer() {}

    public static final class Cell extends Item {
        public Cell() { super(new Properties().stacksTo(1)); }
        @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            return ConstructionTransfer.use(stack, context);
        }
    }

    public static final class TankItem extends BlockItem {
        public TankItem() { super(TheKerllos.CONSTRUCTION_TANK.get(), new Properties().stacksTo(1)); }
        @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            return ConstructionTransfer.use(stack, context);
        }
    }

    private static InteractionResult use(ItemStack stack, UseOnContext context) {
        var level = context.getLevel();
        var player = context.getPlayer();
        var target = level.getBlockEntity(context.getClickedPos());
        if (player == null || player.isSpectator() || target == null || target.isRemoved()) return InteractionResult.PASS;
        boolean source = target instanceof DissociatorBlockEntity;
        boolean tank = target instanceof ConstructionTankBlock.Tank && stack.is(TheKerllos.CONSTRUCTION_CELL.get());
        if (!source && !tank && !(target instanceof CoreEntity) && !(target instanceof TableEntity)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            boolean reverse = player.isShiftKeyDown();
            if (reverse && (source || target instanceof TableEntity)) return InteractionResult.FAIL;
            int moved = transfer(stack, target, (source || tank) != reverse);
            if (moved == 0) return InteractionResult.FAIL;
            player.getInventory().setChanged();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // 两种载体均不可堆叠。只改第三属性，保留改名、附魔及其他魔力。
    private static int transfer(ItemStack stack, BlockEntity target, boolean withdraw) {
        if (stack.getCount() != 1) return 0;
        var attr = ManaAttribute.MANA3;
        var data = ManaStorage.peekItemTag(stack);
        int balance = ManaStorage.get(data, attr);
        int space = ConstructionTankBlock.limit(stack, attr) - balance;
        if (ManaStorage.itemCapped()) {
            space = (int)Math.max(0, Math.min(space, ManaStorage.itemMax() - ManaStorage.total(data)));
        }
        if (withdraw ? space <= 0 : balance <= 0) return 0;
        int moved;
        if (target instanceof TableEntity table) {
            moved = table.injectMana(attr, balance);
        } else {
            var handler = target.getCapability(ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
            if (handler == null) return 0;
            var fluid = ManaFluids.CONSTRUCT.source.get();
            if (withdraw) {
                var offered = handler.drain(space, SIMULATE);
                if (offered.isEmpty() || !offered.getFluid().isSame(fluid)) return 0;
                moved = handler.drain(offered.getAmount(), EXECUTE).getAmount();
            } else {
                var offer = new FluidStack(fluid, balance);
                int accepted = handler.fill(offer, SIMULATE);
                if (accepted <= 0) return 0;
                offer.setAmount(accepted);
                moved = handler.fill(offer, EXECUTE);
            }
        }
        if (moved <= 0) return 0;
        var writable = ManaStorage.itemTag(stack);
        ManaStorage.set(writable, attr, balance + (withdraw ? moved : -moved));
        if (ManaStorage.total(writable) == 0) ManaConservation.clearManaTag(stack);
        return moved;
    }
}
