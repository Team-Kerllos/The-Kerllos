// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 聚魔水晶方块：无底座，可在任何方块上直接放置；但只有直接放在蚀刻基座正上方时才有效链接 9×9 内的蚀刻台。
 * 由 BER 渲染双层纯玻璃旋转外框与内部符文核心，并通过轻量无 tick 方块实体持久化自身魔力与独占绑定坐标。
 */
public final class ManaGatheringCrystalBlock extends Block implements EntityBlock {
    private static final VoxelShape SHAPE = box(3, 2, 3, 13, 14, 13);

    public ManaGatheringCrystalBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos,
                        final BlockState oldState, final boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos);
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        BlockPos previousOwner = null;
        if (!level.isClientSide && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof CrystalEntity be) {
            previousOwner = be.getLinkedTable();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos, previousOwner);
        }
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            @Nullable final LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CrystalEntity be) {
            // 防止创造模式 Ctrl+中键复制携带旧 BlockEntityTag.LinkedTable 污染新放置水晶。
            if (be.getLinkedTable() != null) {
                be.setLinkedTable(null);
            }
            final CompoundTag mana = stack.getTagElement(ManaStorage.TAG_KEY);
            if (mana != null && !mana.isEmpty()) {
                be.setItemMana(mana);
            }
            if (level instanceof ServerLevel serverLevel) {
                EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos);
            }
        }
    }

    @Override
    public ItemStack getCloneItemStack(final BlockGetter level, final BlockPos pos, final BlockState state) {
        final ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof CrystalEntity be) {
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
        return new CrystalEntity(pos, state);
    }

    /** 创造栏标准样品：继承标准无序之星的魔力（3100 本源 + 8000 虚无）。 */
    public static ItemStack sampleItem() {
        final ItemStack star = RitualRecipe.DISORDER_STAR.baseResult();
        final ItemStack crystal = new ItemStack(TheKerllos.MANA_GATHERING_CRYSTAL_ITEM.get());
        final CompoundTag mana = star.getTagElement(ManaStorage.TAG_KEY);
        if (mana != null && !mana.isEmpty()) {
            crystal.getOrCreateTag().put(ManaStorage.TAG_KEY, mana.copy());
        }
        return crystal;
    }

    /** 轻量无 tick 方块实体：持久化聚魔水晶自身携带的魔力与独占链接的蚀刻台坐标。 */
    public static final class CrystalEntity extends BlockEntity {
        public static final String TAG_ITEM_MANA = "ItemMana";
        public static final String TAG_LINKED_TABLE = "LinkedTable";
        private CompoundTag itemMana = new CompoundTag();
        @Nullable
        private BlockPos linkedTable;

        public CrystalEntity(final BlockPos pos, final BlockState state) {
            super(TheKerllos.MANA_GATHERING_CRYSTAL_BE.get(), pos, state);
        }

        public CompoundTag getItemMana() {
            return itemMana.copy();
        }

        public void setItemMana(final CompoundTag manaTag) {
            this.itemMana = (manaTag == null || manaTag.isEmpty()) ? new CompoundTag() : manaTag.copy();
            setChanged();
        }

        @Nullable
        public BlockPos getLinkedTable() {
            return linkedTable;
        }

        public void setLinkedTable(@Nullable final BlockPos tablePos) {
            final BlockPos next = tablePos == null ? null : tablePos.immutable();
            if (java.util.Objects.equals(linkedTable, next)) {
                return;
            }
            linkedTable = next;
            setChanged();
        }

        @Override
        protected void saveAdditional(final CompoundTag tag) {
            super.saveAdditional(tag);
            if (!itemMana.isEmpty()) {
                tag.put(TAG_ITEM_MANA, itemMana.copy());
            }
            if (linkedTable != null) {
                tag.putLong(TAG_LINKED_TABLE, linkedTable.asLong());
            }
        }

        @Override
        public void load(final CompoundTag tag) {
            super.load(tag);
            itemMana = tag.contains(TAG_ITEM_MANA, Tag.TAG_COMPOUND)
                    ? tag.getCompound(TAG_ITEM_MANA).copy() : new CompoundTag();
            linkedTable = tag.contains(TAG_LINKED_TABLE, Tag.TAG_LONG)
                    ? BlockPos.of(tag.getLong(TAG_LINKED_TABLE)) : null;
        }
    }
}
