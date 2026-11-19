// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * 虚无仪式台：右键打开与设计表 AC9:AK17 对应的 17 槽界面。
 * 外观使用 blockbench/虚无仪式台.bbmodel 导出的方块模型（虚无主题桌布 + 金边 + 顶面符文）。
 * 碰撞箱与原版附魔台一致：0,0,0 → 16,12,16（高 12/16）。
 *
 * <p>本类不引用任何 LDLib2 类型：GUI 在 {@link DemoGuiBridge} 中构建，仅在实例装有
 * ldlib2 时通过 {@link #use} 的守卫触发，未安装时方块照常放置/挖掘。</p>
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
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (ModList.get().isLoaded("ldlib2")) {
            DemoGuiBridge.open(serverPlayer, pos);
            return InteractionResult.sidedSuccess(false);
        }
        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new DemoCraftingBlockEntity(pos, state);
    }
}
