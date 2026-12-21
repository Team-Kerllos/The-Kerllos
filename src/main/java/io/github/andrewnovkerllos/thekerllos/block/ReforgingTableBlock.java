// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 三相与四相重铸台方块。
 *
 * <p>本类不引用任何 LDLib2 类型：GUI 在 {@link ReforgingTableGuiBridge} 中构建，
 * 仅在实例装有 ldlib2 时经由 {@link #use} 触发。</p>
 */
public class ReforgingTableBlock extends BaseEntityBlock {
    // 四款共用底座、柱脚、撑杆、柱帽和台面。中央光球没有碰撞。
    private static final VoxelShape SHAPE = Shapes.or(
            box(4, 0, 4, 12, 3, 12), box(4, 10, 4, 12, 11, 12), box(1, 11, 1, 15, 13, 15),
            cross(0, 3), cross(9, 11),
            box(6, 3, 2, 10, 9, 4), box(6, 3, 12, 10, 9, 14),
            box(2, 3, 6, 4, 9, 10), box(12, 3, 6, 14, 9, 10));

    private static VoxelShape cross(int bottom, int top) {
        return Shapes.or(box(5, bottom, 1, 11, top, 4), box(5, bottom, 12, 11, top, 15),
                box(1, bottom, 5, 4, top, 11), box(12, bottom, 5, 15, top, 11));
    }

    public ReforgingTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer) || TableEntity.at(level, pos) == null) {
            return InteractionResult.PASS;
        }
        ReforgingTableGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof TableEntity table) {
            final ItemStackHandler items = table.getItems();
            for (int i = 0; i < items.getSlots(); i++) {
                final ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    items.setStackInSlot(i, ItemStack.EMPTY);
                    spawnUnconditionalDrop(level, pos, stack);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    public static void spawnUnconditionalDrop(Level level, BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        final ItemEntity entity = new ItemEntity(
                level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack.copy());
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TableEntity(pos, state);
    }

    /** 四款重铸台的 GUI 差分配置：左右魔力槽属性严格对应方块顶面外框镶晶。 */
    public enum Variant {
        SOURCE("source", false, ManaAttribute.MANA3, ManaAttribute.MANA2, "construct", "void"),
        VOID("void", false, ManaAttribute.MANA1, ManaAttribute.MANA3, "source", "construct"),
        CONSTRUCT("construct", false, ManaAttribute.MANA2, ManaAttribute.MANA1, "void", "source"),
        FOUR_PHASE("four_phase", true, ManaAttribute.MANA4, ManaAttribute.MANA3, "fourth", "construct");

        public final String key;
        public final boolean fourPhase;
        public final ManaAttribute leftAttribute;
        public final ManaAttribute rightAttribute;
        public final String leftBarKey;
        public final String rightBarKey;

        Variant(String key, boolean fourPhase, ManaAttribute leftAttribute, ManaAttribute rightAttribute,
                String leftBarKey, String rightBarKey) {
            this.key = key;
            this.fourPhase = fourPhase;
            this.leftAttribute = leftAttribute;
            this.rightAttribute = rightAttribute;
            this.leftBarKey = leftBarKey;
            this.rightBarKey = rightBarKey;
        }

        public String titleTranslationKey() {
            return fourPhase
                    ? "gui.thekerllos.four_phase_reforging_table"
                    : "gui.thekerllos.three_phase_reforging_table";
        }

        public static Variant of(BlockState state) {
            if (state.is(TheKerllos.VOID_REFORGING_TABLE.get())) {
                return VOID;
            }
            if (state.is(TheKerllos.CONSTRUCT_REFORGING_TABLE.get())) {
                return CONSTRUCT;
            }
            if (state.is(TheKerllos.FOUR_PHASE_REFORGING_TABLE.get())) {
                return FOUR_PHASE;
            }
            return SOURCE;
        }
    }

    /** 重铸台方块实体：维护 3 槽物品栏、4×4 按钮位掩码与左右两道魔力读条状态。 */
    public static final class TableEntity extends BlockEntity {
        public static final int SLOT_COUNT = 3;
        public static final int BUTTON_COUNT = 16;
        public static final int BUTTON_MASK_ALL = (1 << BUTTON_COUNT) - 1;
        public static final int DEFAULT_MANA_CAPACITY = 1000;

        private static final String TAG_ITEMS = "Items";
        private static final String TAG_BUTTON_MASK = "ButtonMask";
        private static final String TAG_LEFT_MANA = "LeftMana";
        private static final String TAG_RIGHT_MANA = "RightMana";
        private static final String TAG_MANA_CAPACITY = "ManaCapacity";

        private final ItemStackHandler items = new ItemStackHandler(SLOT_COUNT) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        private LazyOptional<IItemHandler> itemHandlerCap = LazyOptional.of(() -> items);

        private int buttonMask;
        private int leftMana;
        private int rightMana;
        private int manaCapacity = DEFAULT_MANA_CAPACITY;

        public TableEntity(BlockPos pos, BlockState state) {
            super(TheKerllos.REFORGING_TABLE_BE.get(), pos, state);
        }

        @Nullable
        public static TableEntity at(Level level, BlockPos pos) {
            return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TableEntity table ? table : null;
        }

        public Variant variant() {
            return Variant.of(getBlockState());
        }

        public ItemStackHandler getItems() {
            return items;
        }

        public int getButtonMask() {
            return buttonMask;
        }

        public boolean isButtonPressed(int index) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return false;
            }
            return (buttonMask & (1 << index)) != 0;
        }

        public void setButtonPressed(int index, boolean pressed) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return;
            }
            final int bit = 1 << index;
            final int next = pressed ? (buttonMask | bit) : (buttonMask & ~bit);
            setButtonMask(next);
        }

        public boolean toggleButton(int index) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return false;
            }
            final int next = buttonMask ^ (1 << index);
            setButtonMask(next);
            return (next & (1 << index)) != 0;
        }

        public void setButtonMask(int mask) {
            final int clamped = mask & BUTTON_MASK_ALL;
            if (clamped == buttonMask) {
                return;
            }
            buttonMask = clamped;
            setChanged();
            sendUpdate();
        }

        public int getLeftMana() {
            return leftMana;
        }

        public int getRightMana() {
            return rightMana;
        }

        public int getManaCapacity() {
            return manaCapacity;
        }

        public void setLeftMana(int amount) {
            final int clamped = clampMana(amount, manaCapacity);
            if (clamped == leftMana) {
                return;
            }
            leftMana = clamped;
            setChanged();
            sendUpdate();
        }

        public void setRightMana(int amount) {
            final int clamped = clampMana(amount, manaCapacity);
            if (clamped == rightMana) {
                return;
            }
            rightMana = clamped;
            setChanged();
            sendUpdate();
        }

        public void setManaCapacity(int capacity) {
            final int clamped = Math.max(1, capacity);
            if (clamped == manaCapacity) {
                return;
            }
            manaCapacity = clamped;
            leftMana = clampMana(leftMana, manaCapacity);
            rightMana = clampMana(rightMana, manaCapacity);
            setChanged();
            sendUpdate();
        }

        private static int clampMana(int amount, int capacity) {
            return Math.max(0, Math.min(amount, Math.max(1, capacity)));
        }

        private void sendUpdate() {
            if (!(level instanceof ServerLevel serverLevel)) {
                return;
            }
            final ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
            final double cx = worldPosition.getX() + 0.5D;
            final double cy = worldPosition.getY() + 0.5D;
            final double cz = worldPosition.getZ() + 0.5D;
            for (ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(cx, cy, cz) <= 64.0D * 64.0D) {
                    player.connection.send(packet);
                }
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            writeState(tag);
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            if (tag.contains(TAG_ITEMS)) {
                final CompoundTag itemsTag = tag.getCompound(TAG_ITEMS);
                items.deserializeNBT(itemsTag);
                if (items.getSlots() != SLOT_COUNT) {
                    final ItemStack[] preserved = new ItemStack[SLOT_COUNT];
                    for (int i = 0; i < SLOT_COUNT; i++) {
                        preserved[i] = i < items.getSlots() ? items.getStackInSlot(i).copy() : ItemStack.EMPTY;
                    }
                    items.setSize(SLOT_COUNT);
                    for (int i = 0; i < SLOT_COUNT; i++) {
                        items.setStackInSlot(i, preserved[i]);
                    }
                }
            }
            buttonMask = tag.contains(TAG_BUTTON_MASK) ? (tag.getInt(TAG_BUTTON_MASK) & BUTTON_MASK_ALL) : 0;
            manaCapacity = tag.contains(TAG_MANA_CAPACITY)
                    ? Math.max(1, tag.getInt(TAG_MANA_CAPACITY)) : DEFAULT_MANA_CAPACITY;
            leftMana = tag.contains(TAG_LEFT_MANA) ? clampMana(tag.getInt(TAG_LEFT_MANA), manaCapacity) : 0;
            rightMana = tag.contains(TAG_RIGHT_MANA) ? clampMana(tag.getInt(TAG_RIGHT_MANA), manaCapacity) : 0;
        }

        private void writeState(CompoundTag tag) {
            tag.put(TAG_ITEMS, items.serializeNBT());
            tag.putInt(TAG_BUTTON_MASK, buttonMask);
            tag.putInt(TAG_LEFT_MANA, leftMana);
            tag.putInt(TAG_RIGHT_MANA, rightMana);
            tag.putInt(TAG_MANA_CAPACITY, manaCapacity);
        }

        @Override
        public CompoundTag getUpdateTag() {
            final CompoundTag tag = new CompoundTag();
            writeState(tag);
            return tag;
        }

        @Nullable
        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            if (cap == ForgeCapabilities.ITEM_HANDLER) {
                return itemHandlerCap.cast();
            }
            return super.getCapability(cap, side);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            itemHandlerCap.invalidate();
        }

        @Override
        public void reviveCaps() {
            super.reviveCaps();
            itemHandlerCap = LazyOptional.of(() -> items);
        }
    }
}
