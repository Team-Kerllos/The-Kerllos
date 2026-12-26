// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
 * 聚魔水晶方块：无底座，可在任何方块上直接放置；由 BER 渲染双层纯玻璃旋转外框与内部符文核心，
 * 并通过轻量方块实体持久化自身魔力标签以保障放置、采集与读档全生命周期魔力守恒。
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
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            @Nullable final LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CrystalEntity be) {
            final CompoundTag mana = stack.getTagElement(ManaStorage.TAG_KEY);
            if (mana != null && !mana.isEmpty()) {
                be.setItemMana(mana);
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

    /** 轻量方块实体：无 tick，持久化聚魔水晶自身携带的魔力（预留 M3.6 独占链接蚀刻台扩展点）。 */
    public static final class CrystalEntity extends BlockEntity {
        public static final String TAG_ITEM_MANA = "ItemMana";
        private CompoundTag itemMana = new CompoundTag();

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
}
