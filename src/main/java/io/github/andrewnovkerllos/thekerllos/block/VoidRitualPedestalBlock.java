// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 虚无仪式基座：三段贴合碰撞箱（底座 12×2、立柱 8×12、顶盖 12×2），
 * 台面可悬浮存放一件物品，右键放入、潜行右键取回。
 */
public class VoidRitualPedestalBlock extends BaseEntityBlock {
    private static final VoxelShape BASE = Block.box(2.0d, 0.0d, 2.0d, 14.0d, 2.0d, 14.0d);
    private static final VoxelShape PILLAR = Block.box(4.0d, 2.0d, 4.0d, 12.0d, 14.0d, 12.0d);
    private static final VoxelShape TOP_CAP = Block.box(2.0d, 14.0d, 2.0d, 14.0d, 16.0d, 14.0d);
    private static final VoxelShape SHAPE = Shapes.or(BASE, PILLAR, TOP_CAP);

    public VoidRitualPedestalBlock(final Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any());
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new VoidRitualPedestalBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get(),
                VoidRitualPedestalBlockEntity::tickTempering);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof VoidRitualPedestalBlockEntity pedestal)) {
            return InteractionResult.PASS;
        }
        if (pedestal.isLocked()) return InteractionResult.CONSUME;
        final ItemStack inHand = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            // 潜行取下：空手进背包，手上有东西则丢在脚下。
            if (pedestal.getHeld().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                final ItemStack removed = pedestal.getHeld();
                pedestal.setHeld(ItemStack.EMPTY);
                if (inHand.isEmpty()) {
                    if (!player.getInventory().add(removed)) {
                        player.drop(removed, false);
                    }
                } else {
                    player.drop(removed, false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (pedestal.getHeld().isEmpty() && !inHand.isEmpty()) {
            if (!level.isClientSide) {
                pedestal.setHeld(inHand.copyWithCount(1));
                if (!player.getAbilities().instabuild) {
                    inHand.shrink(1);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState newState,
                         final boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof VoidRitualPedestalBlockEntity pedestal) {
            // 拆掉基座会使主台结束校验失败，仅掉出实际存放的物品。
            if (pedestal.isLocked()) pedestal.release(false);
            final ItemStack drop = pedestal.getHeld().copy();
            pedestal.setHeld(ItemStack.EMPTY);
            Block.popResource(level, pos, drop);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class PedestalEvents {
        private PedestalEvents() {
        }

        /**
         * 原版在潜行且任一手非空时会跳过方块 use()；台面有物时放行主手，避免副手物品阻断潜行取物。
         * 内部类与方法使用独立命名，避免 Forge EventBus 6.0.5 同包下同名内部类包装名冲突。
         */
        @SubscribeEvent
        public static void onPedestalRightClickBlock(final PlayerInteractEvent.RightClickBlock event) {
            if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()) {
                return;
            }
            if (event.getLevel().getBlockEntity(event.getPos()) instanceof VoidRitualPedestalBlockEntity pedestal
                    && !pedestal.getHeld().isEmpty()) {
                event.setUseBlock(Event.Result.ALLOW);
            }
        }
    }
}
