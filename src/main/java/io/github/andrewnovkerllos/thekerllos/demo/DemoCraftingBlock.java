// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 本源仪式台：本源仪式阵（11×9×11）成型后，右键打开 21 槽界面（中央 3×3 九宫格可交互，
 * 外圈 12 格只读映射结构内十字四臂对应 12 座本源仪式基座上的物品；内圈四角 4 座基座必选但不映射）；
 * 未成型时提示缺失/错放位置并拒绝打开 GUI。
 * 虚无仪式台：虚无仪式阵（9×7×9）成型后，右键打开 17 槽界面（中央 3×3 九宫格可交互，
 * 外圈 8 格只读显示结构内对应 8 座虚无仪式基座上的物品）；未成型时提示缺失位置并拒绝打开 GUI。
 * 碰撞箱与原版附魔台一致：0,0,0 → 16,12,16（高 12/16）。
 *
 * <p>本类不引用任何 LDLib2 类型：GUI 在 {@link DemoGuiBridge} 中构建，仅在实例装有
 * ldlib2 且满足对应开启条件时通过 {@link #use} 触发，未安装时方块照常放置/挖掘。</p>
 */
public class DemoCraftingBlock extends Block implements EntityBlock {
    /** 原版附魔台的碰撞箱（模型高 12/16）。 */
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);

    public DemoCraftingBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()
                && level.getBlockEntity(pos) instanceof DemoCraftingBlockEntity table
                && !table.getResult().isEmpty()) {
            if (!level.isClientSide) {
                ItemStack result = table.takeResult();
                if (!player.getInventory().add(result)) player.drop(result, false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        final boolean source = state.is(DemoRegistry.SOURCE_TABLE.get());
        if (level.isClientSide) {
            final boolean formed = source
                    ? SourceRitualArrayMultiblock.isFormed(level, pos)
                    : VoidRitualArrayMultiblock.isFormed(level, pos);
            if (!formed) {
                return InteractionResult.CONSUME;
            }
            return ModList.get().isLoaded("ldlib2")
                    ? InteractionResult.sidedSuccess(true)
                    : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)
                || DemoCraftingBlockEntity.at(level, pos) == null) {
            return InteractionResult.PASS;
        }
        if (source) {
            final SourceRitualArrayMultiblock.CheckResult check = SourceRitualArrayMultiblock.check(level, pos);
            if (!check.formed()) {
                serverPlayer.displayClientMessage(check.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
        } else {
            final VoidRitualArrayMultiblock.CheckResult check = VoidRitualArrayMultiblock.check(level, pos);
            if (!check.formed()) {
                serverPlayer.displayClientMessage(check.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
        }
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        DemoGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof DemoCraftingBlockEntity demo) {
            final ItemStackHandler items = demo.getItems();
            for (int i = 0; i < items.getSlots(); i++) {
                final ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    items.setStackInSlot(i, ItemStack.EMPTY);
                    DemoCraftingBlockEntity.spawnUnconditionalDrop(level, pos, stack);
                }
            }
            demo.dropRitualContents(level, pos);
            demo.dropPendingLegacyDrops(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new DemoCraftingBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level level, final BlockState state,
                                                                  final BlockEntityType<T> type) {
        if (type == DemoRegistry.DEMO_BLOCK_ENTITY.get() || type == DemoRegistry.SOURCE_BLOCK_ENTITY.get()) {
            if (!level.isClientSide) {
                return (BlockEntityTicker<T>) (BlockEntityTicker<DemoCraftingBlockEntity>) DemoCraftingBlockEntity::serverTick;
            }
            return (BlockEntityTicker<T>) (BlockEntityTicker<DemoCraftingBlockEntity>) DemoCraftingBlockEntity::clientTick;
        }
        return null;
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class RitualTableEvents {
        private RitualTableEvents() {
        }

        /**
         * 原版在潜行且任一手非空时会跳过方块 use()；主手为空且台面已有成品时放行主手，
         * 避免副手盾牌、火把或引力法杖阻断潜行取回仪式产物。
         * 内部类与方法使用独立命名，避免 Forge EventBus 6.0.5 同包下同名内部类包装名冲突。
         */
        @SubscribeEvent
        public static void onRitualTableRightClickBlock(final PlayerInteractEvent.RightClickBlock event) {
            if (event.getHand() != InteractionHand.MAIN_HAND
                    || !event.getEntity().isShiftKeyDown()
                    || !event.getEntity().getMainHandItem().isEmpty()) {
                return;
            }
            if (event.getLevel().getBlockEntity(event.getPos()) instanceof DemoCraftingBlockEntity table
                    && !table.getResult().isEmpty()) {
                event.setUseBlock(Event.Result.ALLOW);
            }
        }
    }
}
