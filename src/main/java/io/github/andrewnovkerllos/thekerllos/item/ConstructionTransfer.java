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
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** 先于方块菜单和方块放置处理，潜行同样生效。 */
public final class ConstructionTransfer {
    private ConstructionTransfer() {}

    public static final class Cell extends Item {
        /** 每次食用衍构魔力单元衰减的衍构魔力点数。 */
        public static final int EAT_MANA_COST = 100;

        public Cell() {
            super(new Properties().stacksTo(1).food(new FoodProperties.Builder()
                    .nutrition(2)
                    .saturationMod(0.3F)
                    .alwaysEat()
                    .fast()
                    .build()));
        }

        public static int storedConstructMana(final ItemStack stack) {
            return ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA3);
        }

        @Override
        public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
            return ConstructionTransfer.use(stack, context);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
            final ItemStack stack = player.getItemInHand(hand);
            if (storedConstructMana(stack) <= 0) {
                return InteractionResultHolder.pass(stack);
            }
            return super.use(level, player, hand);
        }

        @Override
        public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity eater) {
            final int balance = storedConstructMana(stack);
            if (balance <= 0) {
                return stack;
            }
            if (!level.isClientSide && eater instanceof ServerPlayer serverPlayer) {
                final int next = Math.max(0, balance - EAT_MANA_COST);
                final var writable = ManaStorage.itemTag(stack);
                ManaStorage.set(writable, ManaAttribute.MANA3, next);
                if (ManaStorage.total(writable) == 0) {
                    ManaConservation.clearManaTag(stack);
                }
                ManaRecovery.activateTripleRecovery(serverPlayer, ManaAttribute.MANA3);
                serverPlayer.awardStat(Stats.ITEM_USED.get(this));
                serverPlayer.getFoodData().eat(this, stack, serverPlayer);
                level.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                        SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
                level.gameEvent(serverPlayer, GameEvent.EAT, serverPlayer.getEyePosition());
                serverPlayer.getInventory().setChanged();
            }
            return stack;
        }

        @Override
        public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                    final List<Component> lines, final TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.thekerllos.construction_cell.effect")
                    .withStyle(style -> style.withColor(0xE33D3D)));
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
