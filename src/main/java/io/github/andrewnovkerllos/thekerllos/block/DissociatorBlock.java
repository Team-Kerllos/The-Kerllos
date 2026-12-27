// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DissociatorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            VoxelShape body = Shapes.or(box(1, 0, 1, 15, 12, 15),
                    box(0, 12, 0, 16, 15, 16), box(0, 15, 0, 16, 16, 2),
                    box(0, 15, 14, 16, 16, 16), box(0, 15, 2, 2, 16, 14), box(14, 15, 2, 16, 16, 14));
            for (int x : new int[]{0, 12}) {
                for (int z : new int[]{0, 12}) body = Shapes.or(body, box(x, 0, z, x+4, 12, z+4));
            }
            VoxelShape front = switch (dir) {
                case NORTH -> box(4, 1, 0, 12, 7, 1);
                case SOUTH -> box(4, 1, 15, 12, 7, 16);
                case WEST -> box(0, 1, 4, 1, 7, 12);
                default -> box(15, 1, 4, 16, 7, 12);
            };
            VoxelShape hubs = dir.getAxis() == Direction.Axis.Z
                    ? box(0, 4, 4, 16, 12, 12) : box(4, 4, 0, 12, 12, 16);
            SHAPES[dir.get2DDataValue()] = Shapes.or(body, front, hubs);
        }
    }

    private static final VoxelShape MOUTH = Shapes.or(box(0, 0, 0, 16, 6, 16),
            box(0, 6, 0, 16, 16, 2), box(0, 6, 14, 16, 16, 16),
            box(0, 6, 2, 2, 16, 14), box(14, 6, 2, 16, 16, 14));
    private static final Vec3 DRAG = new Vec3(0.55, 0.13, 0.55);

    private static boolean vulnerable(Player player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator() && !player.isPassenger();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext c && c.getEntity() instanceof Player player
                && vulnerable(player) && player.getY() < pos.getY() + 0.9999) return MOUTH;
        return getShape(state, level, pos, context);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof Player player) || !vulnerable(player) || player.getY() >= pos.getY() + 1
                || player.getY() < pos.getY() || Math.abs(player.getX() - pos.getX() - 0.5) > 0.375
                || Math.abs(player.getZ() - pos.getZ() - 0.5) > 0.375) return;
        player.makeStuckInBlock(state, DRAG);
        player.setDeltaMovement(player.getDeltaMovement().with(Direction.Axis.Y, -0.08));
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DissociatorBlockEntity machine) {
            machine.grindPlayer(player);
        }
    }

    public DissociatorBlock() {
        super(Properties.copy(Blocks.BLAST_FURNACE).lightLevel(s -> 0).noOcclusion().dynamicShape());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DissociatorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, TheKerllos.DISSOCIATOR_BE.get(),
                DissociatorBlockEntity::tick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DissociatorBlockEntity machine) {
            player.openMenu(machine);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof DissociatorBlockEntity machine) machine.setMaterialMana(stack);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof DissociatorBlockEntity machine) {
            var items = machine.inventory();
            for (int i = 0; i < items.getSlots(); i++) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(),
                        items.extractItem(i, items.getSlotLimit(i), false));
            }
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
