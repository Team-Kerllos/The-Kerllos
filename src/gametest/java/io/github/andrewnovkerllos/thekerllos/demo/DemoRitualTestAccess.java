// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 仅位于 gametest 源集的仪式台同包桥接：用于在测试中批量推进 {@link DemoCraftingBlockEntity#serverTick}，
 * 其余关键节点仍交由真实服务端刻推进以完整校验 {@code BlockEntityTicker} 注册与结算。
 */
public final class DemoRitualTestAccess {
    private DemoRitualTestAccess() {
    }

    public static void advanceRitualTicks(final ServerLevel level, final BlockPos pos,
                                          final DemoCraftingBlockEntity table, final int ticks) {
        final BlockState state = level.getBlockState(pos);
        for (int i = 0; i < ticks; i++) {
            DemoCraftingBlockEntity.serverTick(level, pos, state, table);
        }
    }
}
