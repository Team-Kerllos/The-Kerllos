// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * 仅属于 {@code gametest} 源集的测试专用道具（不进入发布 JAR）：
 * <ul>
 *   <li>{@link #BREAK_BLOCKER}：覆写 {@code onBlockStartBreak} 返回 {@code true}，用于复现并锁死 Codex P1-01 拦截破坏场景；</li>
 *   <li>{@link #MODDED_DRILL}：不加入 {@code #minecraft:pickaxes} 但实现 {@code isCorrectToolForDrops(mineable/pickaxe)}，用于验证第三方可镐挖工具掉落兼容。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GameTestToolItems {
    public static Item BREAK_BLOCKER;
    public static Item MODDED_DRILL;

    private GameTestToolItems() {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            BREAK_BLOCKER = new Item(new Item.Properties()) {
                @Override
                public boolean onBlockStartBreak(final ItemStack itemstack, final BlockPos pos, final Player player) {
                    return true;
                }
            };
            helper.register(new ResourceLocation(TheKerllos.MODID, "gametest_break_blocker"), BREAK_BLOCKER);

            MODDED_DRILL = new Item(new Item.Properties()) {
                @Override
                public boolean isCorrectToolForDrops(final ItemStack stack, final BlockState state) {
                    return state.is(BlockTags.MINEABLE_WITH_PICKAXE);
                }
            };
            helper.register(new ResourceLocation(TheKerllos.MODID, "gametest_modded_drill"), MODDED_DRILL);
        });
    }
}
