// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 本源镶晶炼药锅：可存放**任意流体**的炼药锅，内部液面按原版炼药锅的三档水位渲染，
 * 经 Forge 流体能力对外暴露（桶、管道都能装/倒）。
 */
public class SourceCrystalCauldronBlock extends BaseEntityBlock {
    /** Vanilla cauldron fill levels 1..3; empty is level 1 with no fluid surface drawn. */
    public static final IntegerProperty LEVEL = BlockStateProperties.LEVEL_CAULDRON;

    /**
     * Same collision as the vanilla cauldron: a full block with the inner cavity (x/z 2..14 from
     * y=4 up) and the gaps between the four feet carved out, so players can stand inside it.
     * The carve set mirrors AbstractCauldronBlock.SHAPE: the x band, the z band, the bottom
     * platform and the inner cavity.
     */
    private static final VoxelShape SHAPE = Shapes.join(Shapes.block(), Shapes.or(
            net.minecraft.world.level.block.Block.box(0.0d, 0.0d, 4.0d, 16.0d, 3.0d, 12.0d),
            net.minecraft.world.level.block.Block.box(4.0d, 0.0d, 0.0d, 12.0d, 3.0d, 16.0d),
            net.minecraft.world.level.block.Block.box(2.0d, 0.0d, 2.0d, 14.0d, 3.0d, 14.0d),
            net.minecraft.world.level.block.Block.box(2.0d, 4.0d, 2.0d, 14.0d, 16.0d, 14.0d)),
            net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST);

    public SourceCrystalCauldronBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LEVEL, 1));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LEVEL);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final net.minecraft.world.level.BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new SourceCrystalCauldronBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            final @Nullable LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof SourceCrystalCauldronBlockEntity cauldron) {
            final CompoundTag mana = ManaStorage.peekItemTag(stack);
            if (ManaStorage.total(mana) > 0L) {
                cauldron.setItemMana(mana);
            }
        }
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand,
                                 final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SourceCrystalCauldronBlockEntity cauldron)) {
            return InteractionResult.PASS;
        }
        final ItemStack stack = player.getItemInHand(hand);
        // 空桶舀取：Forge 的 FluidUtil 在创造模式下不会替换手持容器（桶永远是空桶），
        // 手动替换一次操作所用的空桶，创造模式也直接在手中得到满桶。
        if (stack.is(Items.BUCKET)) {
            final FluidStack contents = cauldron.getFluid();
            // 桶只能整桶舀取：液量不满 1000 mB 或该流体没有对应桶时不消耗、不挥手，
            // 与原版炼药锅「水位不满不能装瓶」一致；双端保持相同判断防止挥手失步。
            if (contents.isEmpty() || contents.getAmount() < SourceCrystalCauldronBlockEntity.CAPACITY) {
                return InteractionResult.PASS;
            }
            final ItemStack filled = FluidUtil.getFilledBucket(contents);
            if (filled.isEmpty() || filled.is(Items.BUCKET)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (cauldron.drain(SourceCrystalCauldronBlockEntity.CAPACITY,
                    IFluidHandler.FluidAction.EXECUTE).getAmount()
                    != SourceCrystalCauldronBlockEntity.CAPACITY) {
                return InteractionResult.PASS;
            }
            if (player.getAbilities().instabuild) {
                final ItemStack remainder = stack.copy();
                remainder.shrink(1);
                player.setItemInHand(hand, filled);
                if (!remainder.isEmpty() && !player.getInventory().add(remainder)) {
                    player.drop(remainder, false);
                }
            } else {
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // 其他流体容器（有内容物的桶）与管道：走 Forge 通用交互。
        if (FluidUtil.interactWithFluidHandler(player, hand, cauldron)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean hasAnalogOutputSignal(final BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(final BlockState state, final Level level, final BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SourceCrystalCauldronBlockEntity cauldron)) {
            return 0;
        }
        final int amount = cauldron.getFluid().getAmount();
        if (amount <= 0) {
            return 0;
        }
        return Math.max(1, Math.min(15, 1 + amount * 14 / SourceCrystalCauldronBlockEntity.CAPACITY));
    }
}
