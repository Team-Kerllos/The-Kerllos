// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * 萤红结晶砂轮方块：水平朝向，具备原版砂轮全部功能与「武器 + 占位洗净物 → 洗净全部刻印」重铸功能，
 * 并通过轻量方块实体持久化自身魔力以实现放置/挖回全生命周期魔力守恒。
 */
public class RedglowCrystalGrindstoneBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final VoxelShape SHAPE_NS = Shapes.or(
            box(1, 0, 4, 5, 2, 12),
            box(11, 0, 4, 15, 2, 12),
            box(5, 0, 6, 11, 1, 10),
            box(2, 2, 6, 4, 7, 10),
            box(12, 2, 6, 14, 7, 10),
            box(2, 7, 5, 4, 13, 11),
            box(12, 7, 5, 14, 13, 11),
            box(1, 9, 7, 2, 11, 9),
            box(14, 9, 7, 15, 11, 9),
            box(4, 4, 2, 12, 16, 14));

    private static final VoxelShape SHAPE_EW = Shapes.or(
            box(4, 0, 1, 12, 2, 5),
            box(4, 0, 11, 12, 2, 15),
            box(6, 0, 5, 10, 1, 11),
            box(6, 2, 2, 10, 7, 4),
            box(6, 2, 12, 10, 7, 14),
            box(5, 7, 2, 11, 13, 4),
            box(5, 7, 12, 11, 13, 14),
            box(7, 9, 1, 9, 11, 2),
            box(7, 9, 14, 9, 11, 15),
            box(2, 4, 4, 14, 16, 12));

    public RedglowCrystalGrindstoneBlock(final Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        final Direction dir = state.getValue(FACING);
        return (dir == Direction.EAST || dir == Direction.WEST) ? SHAPE_EW : SHAPE_NS;
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            @Nullable final LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof GrindstoneEntity be) {
            final CompoundTag mana = stack.getTagElement(ManaStorage.TAG_KEY);
            if (mana != null && !mana.isEmpty()) {
                be.setItemMana(mana);
            }
        }
    }

    @Override
    public ItemStack getCloneItemStack(final BlockGetter level, final BlockPos pos, final BlockState state) {
        final ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof GrindstoneEntity be) {
            final CompoundTag mana = be.getItemMana();
            if (!mana.isEmpty()) {
                stack.getOrCreateTag().put(ManaStorage.TAG_KEY, mana.copy());
            }
        }
        return stack;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new GrindstoneEntity(pos, state);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        RedglowCrystalGrindstoneGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }

    /** 轻量方块实体：仅持久化砂轮本体携带的魔力标签（无 tick 开销）。 */
    public static final class GrindstoneEntity extends BlockEntity {
        public static final String TAG_ITEM_MANA = "ItemMana";
        private CompoundTag itemMana = new CompoundTag();

        public GrindstoneEntity(final BlockPos pos, final BlockState state) {
            super(TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_BE.get(), pos, state);
        }

        public CompoundTag getItemMana() {
            return itemMana.copy();
        }

        public void setItemMana(final CompoundTag manaTag) {
            this.itemMana = (manaTag == null || manaTag.isEmpty()) ? new CompoundTag() : manaTag.copy();
            setChanged();
        }

        @Override
        protected void saveAdditional(final CompoundTag tag) {
            super.saveAdditional(tag);
            if (!itemMana.isEmpty()) {
                tag.put(TAG_ITEM_MANA, itemMana.copy());
            }
        }

        @Override
        public void load(final CompoundTag tag) {
            super.load(tag);
            itemMana = tag.contains(TAG_ITEM_MANA, Tag.TAG_COMPOUND)
                    ? tag.getCompound(TAG_ITEM_MANA).copy() : new CompoundTag();
        }
    }

    /** 容器关闭返还监听放在公共类，避免无 ldlib2 时强制加载桥接类。 */
    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class GrindstoneEvents {
        private GrindstoneEvents() {
        }

        @SubscribeEvent
        public static void onGrindstoneContainerClose(final PlayerContainerEvent.Close event) {
            if (event.getEntity().level().isClientSide || !ModList.get().isLoaded("ldlib2")) {
                return;
            }
            RedglowCrystalGrindstoneGuiBridge.handleContainerClose(event.getEntity(), event.getContainer());
        }
    }
}
