// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class TemperingGameTests {
    @GameTest(template = "small_arena", timeoutTicks = 50)
    public static void temperGold(GameTestHelper helper) {
        var level = helper.getLevel();
        var rel = new BlockPos(4, 2, 4);
        var pos = helper.absolutePos(rel);
        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(pos);
        var gold = new ItemStack(Items.GOLD_INGOT, 2);
        ManaStorage.set(ManaStorage.itemTag(gold), ManaAttribute.MANA2, 11);
        var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, gold, 0, 0, 0);
        drop.setNoGravity(true);
        level.addFreshEntity(drop);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 450), IFluidHandler.FluidAction.EXECUTE);
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(drop.getItem().getCount() == 2 && basin.getFluid().getAmount() < 452, "未满池不扣金锭");
            basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 50), IFluidHandler.FluidAction.EXECUTE);
        });
        helper.runAfterDelay(15, () -> {
            var outputs = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2),
                    e -> e.getItem().is(TheKerllos.SOURCE_GILDED_INGOT.get()));
            helper.assertTrue(outputs.size() == 1 && !drop.isRemoved() && drop.getItem().getCount() == 1
                    && basin.getFluid().getAmount() <= 1 && basin.getHeld().isEmpty(), "无催化剂满池只转化一枚");
            var ingot = outputs.get(0).getItem().copy();
            outputs.get(0).discard();
            var moonFirst = ingot.copy();
            SolarTempering.absorbInterval(moonFirst, 12000, 24000);
            helper.assertTrue(SourceGildedIngotItem.modelStage(moonFirst) == 1F, "月华可以先充满");
            SolarTempering.absorbInterval(ingot, 0, 13000);
            helper.assertTrue(SourceGildedIngotItem.modelStage(ingot) == 0.5F
                    && SourceGildedIngotItem.percent(ingot, false) == 8, "日辉充满，月华按整数百分比显示");
            var text = SourceGildedIngotItem.progressLine(ingot).getString();
            helper.assertTrue(text.contains("100%") && text.contains("8%") && !text.contains("█"), "只显示百分比");
            // 放在测试列最高方块之上，避免复用测试世界时的旧结构遮挡。
            var column = pos.east(4);
            int floor = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                    column.getX(), column.getZ());
            var loc = rel.east(4).above(Math.max(0, floor - column.getY()));
            var standPos = helper.absolutePos(loc);
            helper.setBlock(loc, TheKerllos.SOURCE_RITUAL_PEDESTAL.get());
            var stand = (VoidRitualPedestalBlockEntity) level.getBlockEntity(standPos);
            stand.setHeld(ingot);
            var saved = stand.saveWithoutMetadata();
            stand.setHeld(ItemStack.EMPTY);
            stand.load(saved);
            var synced = ItemStack.of(stand.getUpdateTag().getCompound("Held"));
            helper.assertTrue(ItemStack.matches(synced, ingot), "存盘和基座同步均保留日月进度");
            SolarTempering.absorbInterval(stand.getHeld(), 13000, 23999);
            helper.assertTrue(SourceGildedIngotItem.percent(stand.getHeld(), false) == 99, "睡眠时段计入月华");
            helper.setBlock(loc.above(2), Blocks.STONE);
            helper.assertFalse(SolarTempering.exposed(level, standPos), "有遮挡时不淬炼");
            helper.setBlock(loc.above(2), Blocks.AIR);
            long clock = level.getDayTime();
            float rain = level.getRainLevel(1);
            float thunder = level.getThunderLevel(1);
            Runnable tick = () -> VoidRitualPedestalBlockEntity.tickTempering(level, standPos, stand.getBlockState(), stand);
            try {
                level.setDayTime(24000);
                level.setRainLevel(1);
                level.setThunderLevel(0);
                tick.run();
                helper.assertTrue(stand.getHeld().is(TheKerllos.SOURCE_GILDED_INGOT.get()), "雨天应暂停");
                level.setThunderLevel(1);
                tick.run();
                helper.assertTrue(stand.getHeld().is(TheKerllos.SOURCE_GILDED_INGOT.get()), "雷暴应暂停");
                level.setRainLevel(0);
                level.setThunderLevel(0);
                helper.assertTrue(SolarTempering.exposed(level, standPos), "晴天露天基座应允许吸收，位置 " + standPos
                        + "，列高 " + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                        standPos.getX(), standPos.getZ()) + "，日夜循环 "
                        + level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT));
                tick.run();
                helper.assertTrue(stand.getHeld().is(TheKerllos.CONFLUENCE_INGOT.get()),
                        "月华最后一刻应自动转化，当前 " + stand.getHeld().getTag() + "，时间 " + level.getDayTime());
                level.setDayTime(13000);
                SolarTempering.onSleep(new net.minecraftforge.event.level.SleepFinishedTimeEvent(level, 24000, 13000));
            } finally {
                level.setDayTime(clock);
                level.setRainLevel(rain);
                level.setThunderLevel(thunder);
            }
            var result = stand.getHeld();
            helper.assertTrue(result.is(TheKerllos.CONFLUENCE_INGOT.get())
                    && SourceGildedIngotItem.percent(result, true) == 0
                    && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA1) == 500
                    && ManaStorage.get(ManaStorage.peekItemTag(result), ManaAttribute.MANA2) == 11,
                    "同辉锭移除进度并保留满池本源和原料附加魔力");
            helper.setBlock(loc, Blocks.AIR);
            helper.runAfterDelay(1, () -> {
                long current = level.getDayTime();
                try {
                    level.setDayTime(24001);
                    var moved = ingot.copy();
                    SolarTempering.advance(level, standPos, moved, false);
                    helper.assertTrue(SourceGildedIngotItem.percent(moved, false) == 8, "重新放置不能补算睡眠");
                    SolarTempering.advance(level, standPos, ingot, true);
                    helper.assertTrue(SourceGildedIngotItem.percent(ingot, false) == 100, "连续放置应补齐跳过的月华");
                } finally {
                    level.setDayTime(current);
                }
                helper.succeed();
            });
        });
    }
}
