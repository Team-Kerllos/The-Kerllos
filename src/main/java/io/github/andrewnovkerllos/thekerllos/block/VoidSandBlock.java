// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 虚无沙：物理性质与常规沙子一致（可坠落、锹挖），额外支持用虚无反应核心埋入顶面切换材质。
 * 坠落、空手右键或被破坏时，埋入的虚无反应核心以掉落物形式返还至环境中。
 */
public class VoidSandBlock extends SandBlock {
    /** 悬空时掉落沙尘粒子的主题色（取自 void_sand.png 均值）。 */
    public static final int DUST_COLOR = 0x343A9B;
    public static final BooleanProperty HAS_CORE = BooleanProperty.create("has_core");

    public VoidSandBlock(final Properties properties) {
        super(DUST_COLOR, properties);
        registerDefaultState(stateDefinition.any().setValue(HAS_CORE, Boolean.FALSE));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HAS_CORE);
    }

    @Override
    public float getExplosionResistance(final BlockState state, final BlockGetter level,
                                        final BlockPos pos, final Explosion explosion) {
        if (state.getValue(HAS_CORE)) {
            return Blocks.OBSIDIAN.getExplosionResistance();
        }
        return super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        final ItemStack inHand = player.getItemInHand(hand);
        if (!state.getValue(HAS_CORE)) {
            if (!inHand.is(TheKerllos.VOID_REACTION_CORE.get())) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                if (!level.setBlock(pos, state.setValue(HAS_CORE, Boolean.TRUE), Block.UPDATE_ALL)) {
                    return InteractionResult.PASS;
                }
                if (!player.getAbilities().instabuild) {
                    inHand.shrink(1);
                }
                level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.8f, 0.9f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 仅主手空手右键时取出核心，避免主手持物时由副手空手误触发。
        if (hand == InteractionHand.MAIN_HAND && inHand.isEmpty()) {
            if (!level.isClientSide) {
                if (!level.setBlock(pos, state.setValue(HAS_CORE, Boolean.FALSE), Block.UPDATE_ALL)) {
                    return InteractionResult.PASS;
                }
                Block.popResourceFromFace(level, pos, Direction.UP,
                        new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
                level.playSound(null, pos, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.8f, 1.0f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void tick(final BlockState state, final ServerLevel level, final BlockPos pos,
                     final RandomSource random) {
        if (isFree(level.getBlockState(pos.below())) && pos.getY() >= level.getMinBuildHeight()) {
            BlockState fallingState = state;
            if (state.getValue(HAS_CORE)) {
                // 先用 UPDATE_CLIENTS 清为纯虚无沙（同方块切换不触发 onRemove 核心掉落，也不触发多余邻居重入），
                // 成功后再弹出核心并由紧接着的 FallingBlockEntity.fall 发出真正的邻居更新。
                fallingState = state.setValue(HAS_CORE, Boolean.FALSE);
                if (!level.setBlock(pos, fallingState, Block.UPDATE_CLIENTS)) {
                    return;
                }
                Block.popResource(level, pos, new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
            }
            final FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, fallingState);
            this.falling(falling);
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        // 活塞推动会以 movedByPiston=true 将源位替换为 MOVING_PISTON 并保留原状态到目标格，不得在此弹出核心。
        if (!movedByPiston && !level.isClientSide && !state.is(newState.getBlock()) && state.getValue(HAS_CORE)) {
            Block.popResource(level, pos, new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
