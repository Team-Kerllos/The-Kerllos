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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * 萤红结晶砂轮方块：支持地板、贴墙、吸顶三态放置（与原版砂轮一致），具备原版砂轮全部功能与
 * 「已蚀刻武器 + 瓶装源质果汁 → 洗净全部刻印并返还玻璃瓶」重铸功能，并通过轻量方块实体
 * 持久化自身魔力以实现放置/挖回全生命周期魔力守恒。
 */
public class RedglowCrystalGrindstoneBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock {
    /** 基准形态（face=floor, facing=north）的 10 个精确模型包围盒（单位：1/16 格）。 */
    private static final double[][] BASE_BOXES = {
            {1, 0, 4, 5, 2, 12},
            {11, 0, 4, 15, 2, 12},
            {5, 0, 6, 11, 1, 10},
            {2, 2, 6, 4, 7, 10},
            {12, 2, 6, 14, 7, 10},
            {2, 7, 5, 4, 13, 11},
            {12, 7, 5, 14, 13, 11},
            {1, 9, 7, 2, 11, 9},
            {14, 9, 7, 15, 11, 9},
            {4, 4, 2, 12, 16, 14}
    };

    private static final Map<AttachFace, Map<Direction, VoxelShape>> SHAPES = buildShapes();

    public RedglowCrystalGrindstoneBlock(final Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACE, AttachFace.FLOOR)
                .setValue(FACING, Direction.NORTH));
    }

    private static Map<AttachFace, Map<Direction, VoxelShape>> buildShapes() {
        final Map<AttachFace, Map<Direction, VoxelShape>> map = new EnumMap<>(AttachFace.class);
        for (final AttachFace face : AttachFace.values()) {
            final Map<Direction, VoxelShape> byDir = new EnumMap<>(Direction.class);
            for (final Direction dir : Direction.Plane.HORIZONTAL) {
                byDir.put(dir, rotatedShape(xRotFor(face), yRotFor(face, dir)));
            }
            map.put(face, byDir);
        }
        return map;
    }

    private static int xRotFor(final AttachFace face) {
        return switch (face) {
            case FLOOR -> 0;
            case WALL -> 90;
            case CEILING -> 180;
        };
    }

    /** 与 blockstates/redglow_crystal_grindstone.json（对齐原版 grindstone.json）完全一致的旋转角。 */
    private static int yRotFor(final AttachFace face, final Direction dir) {
        if (face == AttachFace.CEILING) {
            return switch (dir) {
                case SOUTH -> 0;
                case WEST -> 90;
                case NORTH -> 180;
                case EAST -> 270;
                default -> 0;
            };
        }
        return switch (dir) {
            case NORTH -> 0;
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static VoxelShape rotatedShape(final int xDeg, final int yDeg) {
        VoxelShape shape = Shapes.empty();
        for (final double[] b : BASE_BOXES) {
            double x1 = b[0], y1 = b[1], z1 = b[2];
            double x2 = b[3], y2 = b[4], z2 = b[5];
            // 按 blockstate 先绕 X 轴顺时针转 xDeg（(x, y, z) -> (x, z, 16-y)）
            for (int r = 0; r < xDeg / 90; r++) {
                final double ny1 = z1, nz1 = 16.0d - y2;
                final double ny2 = z2, nz2 = 16.0d - y1;
                y1 = ny1;
                y2 = ny2;
                z1 = nz1;
                z2 = nz2;
            }
            // 再绕 Y 轴顺时针转 yDeg（(x, y, z) -> (16-z, y, x)）
            for (int r = 0; r < yDeg / 90; r++) {
                final double nx1 = 16.0d - z2, nz1 = x1;
                final double nx2 = 16.0d - z1, nz2 = x2;
                x1 = nx1;
                x2 = nx2;
                z1 = nz1;
                z2 = nz2;
            }
            shape = Shapes.or(shape, box(x1, y1, z1, x2, y2, z2));
        }
        return shape;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    /** 与原版砂轮一致，不依赖附着方块存活，可悬空及任意面贴放。 */
    @Override
    public boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        return true;
    }

    @Override
    public boolean isPathfindable(final BlockState state, final BlockGetter level,
                                  final BlockPos pos, final PathComputationType type) {
        return false;
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        final Map<Direction, VoxelShape> byDir = SHAPES.get(state.getValue(FACE));
        final VoxelShape shape = byDir == null ? null : byDir.get(state.getValue(FACING));
        return shape != null ? shape : SHAPES.get(AttachFace.FLOOR).get(Direction.NORTH);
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
