// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 本源富集池可含水，正面朝向放置它的玩家。
 * 正面的置物台可以真实放置一枚物品，空手右键取回。
 */
public class SourceEnrichmentBasinBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final BooleanProperty SOURCE_CHARGED = BooleanProperty.create("source_charged");
    /** Which mana attribute this basin converts: it only accepts drops carrying that attribute. */
    private final ManaAttribute basinType;
    // 底座、晶柱与四角石肋、池肩和中空池口共用，只有置物台与托架随朝向旋转。
    private static final VoxelShape BODY = Shapes.or(
            box(2, 0, 2, 14, 2, 14), box(3, 2, 3, 13, 3, 13), box(4, 3, 4, 12, 4, 12),
            box(5, 4, 5, 11, 10, 11),
            box(4, 5, 4, 6, 10, 6), box(10, 5, 4, 12, 10, 6),
            box(4, 5, 10, 6, 10, 12), box(10, 5, 10, 12, 10, 12),
            box(3, 10, 3, 13, 11, 13),
            Shapes.join(box(2, 11, 2, 14, 16, 14), box(4, 12, 4, 12, 16, 12), BooleanOp.ONLY_FIRST));
    private static final VoxelShape NORTH = Shapes.or(BODY, box(4, 12, 0, 12, 13, 2),
            box(5, 11, 1, 6, 12, 2), box(10, 11, 1, 11, 12, 2));
    private static final VoxelShape SOUTH = Shapes.or(BODY, box(4, 12, 14, 12, 13, 16),
            box(5, 11, 14, 6, 12, 15), box(10, 11, 14, 11, 12, 15));
    private static final VoxelShape WEST = Shapes.or(BODY, box(0, 12, 4, 2, 13, 12),
            box(1, 11, 5, 2, 12, 6), box(1, 11, 10, 2, 12, 11));
    private static final VoxelShape EAST = Shapes.or(BODY, box(14, 12, 4, 16, 13, 12),
            box(14, 11, 5, 15, 12, 6), box(14, 11, 10, 15, 12, 11));

    public SourceEnrichmentBasinBlock(final Properties properties, final ManaAttribute basinType) {
        super(properties);
        this.basinType = basinType;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(WATERLOGGED, Boolean.FALSE)
                .setValue(SOURCE_CHARGED, Boolean.FALSE));
    }

    /** The attribute this basin can convert; neighbour basins of other natures use their own. */
    public ManaAttribute basinType() {
        return basinType;
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            final Level level, final BlockState state,
            final net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide
                ? null
                : (lvl, pos, st, be) -> {
                    if (be instanceof SourceEnrichmentBasinBlockEntity basin) {
                        basin.serverTick();
                    }
                };
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED, SOURCE_CHARGED);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        final FluidState fluid = context.getLevel().getFluidState(context.getClickedPos());
        return defaultBlockState()
                // The model's front is the north face, so the opposite of the look direction
                // makes the shelf face whoever placed it.
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
    }

    @Override
    public FluidState getFluidState(final BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(final BlockState state, final Direction direction, final BlockState neighbour,
                                  final LevelAccessor level, final BlockPos pos, final BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    @Override
    public BlockState rotate(final BlockState state, final net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(final BlockState state, final net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            default -> NORTH;
        };
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new SourceEnrichmentBasinBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SourceEnrichmentBasinBlockEntity basin)) {
            return InteractionResult.PASS;
        }
        final ItemStack inHand = player.getItemInHand(hand);

        // A fluid container (bucket, tank, any modded handler) takes priority over the shelf.
        if (net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, basin)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Sneak-use takes the item off the shelf. Empty hand receives it directly,
        // otherwise it is returned to the world as a dropped item.
        if (player.isShiftKeyDown()) {
            if (basin.getHeld().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                final ItemStack removed = basin.getHeld();
                basin.setHeld(ItemStack.EMPTY);
                if (inHand.isEmpty()) {
                    if (!player.getInventory().add(removed)) {
                        player.drop(removed, false);
                    }
                } else {
                    // Dropped at the player's feet rather than on the shelf, so it cannot be
                    // mistaken for an item still on display.
                    player.drop(removed, false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (basin.getHeld().isEmpty()) {
            if (inHand.isEmpty()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                // Copy the full stack so enchantments, custom names and durability survive the trip
                // onto the shelf and back; a fresh stack would silently strip every component.
                basin.setHeld(inHand.copyWithCount(1));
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
                && level.getBlockEntity(pos) instanceof SourceEnrichmentBasinBlockEntity basin
                && !basin.getHeld().isEmpty()) {
            Block.popResource(level, pos, basin.getHeld());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(
            modid = io.github.andrewnovkerllos.thekerllos.TheKerllos.MODID)
    public static final class Events {
        private Events() {
        }

        /** 原版在潜行且任一手非空时会跳过方块 use()；台面有物时放行主手，避免副手物品阻断潜行取物。 */
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onRightClickBlock(
                final net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
            if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()) {
                return;
            }
            if (event.getLevel().getBlockEntity(event.getPos()) instanceof SourceEnrichmentBasinBlockEntity basin
                    && !basin.getHeld().isEmpty()) {
                event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.ALLOW);
            }
        }
    }
}
