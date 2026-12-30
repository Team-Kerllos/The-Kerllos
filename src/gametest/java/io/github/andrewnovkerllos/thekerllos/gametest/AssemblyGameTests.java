// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyMenu;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine.Port;
import io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class AssemblyGameTests {
    @GameTest(batch = "constructLogistics", template = "construct_assembly_array")
    public static void optionalRoofAndPorts(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(BlockPos.ZERO);
        var pos = BlockPos.betweenClosedStream(origin, origin.offset(15, 8, 15))
                .filter(p -> level.getBlockState(p).is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get()))
                .findFirst().orElseThrow().immutable();
        var port = TheKerllos.CONSTRUCT_PORT.get().defaultBlockState();
        int count = 0, roof = 0;
        for (var part : ConstructAssemblyArray.parts()) {
            if (ConstructAssemblyArray.optional(part)) {
                level.removeBlock(pos.offset(part.offset()),false);
                roof++;
                h.assertTrue(ConstructAssemblyArray.formed(level,pos),"顶盖应逐格可省");
            }
            if (part.state().is(TheKerllos.DIORITE_ALLOY_BLOCK.get())) {
                level.setBlockAndUpdate(pos.offset(part.offset()),port);
                count++;
            }
        }
        h.assertTrue(count==52 && roof==9 && ConstructAssemblyArray.formed(level,pos),"允许全换接口并移除顶盖");
        var base = pos.east();
        var old = level.getBlockState(base);
        level.setBlockAndUpdate(base,port);
        h.assertTrue(!ConstructAssemblyArray.formed(level,pos),"底部装配平台仍为必需");
        level.setBlockAndUpdate(base,old);
        var input = pos.offset(-3,-1,0);
        var wire = input.above();
        h.assertTrue(level.isEmptyBlock(wire) && level.isEmptyBlock(wire.above()),"测试接线位置应为空");
        level.setBlockAndUpdate(wire.above(),TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState());
        var tank = (io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock.Tank)
                level.getBlockEntity(wire.above());
        tank.fill(new net.minecraftforge.fluids.FluidStack(
                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get(),1000),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        level.setBlockAndUpdate(wire,TheKerllos.REDGLOW_LINE.get().defaultBlockState());
        h.runAfterDelay(8, () -> {
            h.assertTrue(tank.amount()==600 && level.getBlockState(input).getValue(Port.LIT),"接口输入应亮起并均分八核");
            for (var part : ConstructAssemblyArray.parts()) if (part.state().is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get()))
                h.assertTrue(((CoreEntity)level.getBlockEntity(pos.offset(part.offset()))).amount()==50,"八核均衡");
            level.setBlockAndUpdate(input,level.getBlockState(input).cycle(Port.OUTPUT));
            h.runAfterDelay(8, () -> {
                h.assertTrue(tank.amount()==1000 && level.getBlockState(input).getValue(Port.LIT),"输出时发光并返还全部魔力");
                h.runAfterDelay(7, () -> {
                    h.assertTrue(!level.getBlockState(input).getValue(Port.LIT),"空闲必须熄灭");
                    level.setBlockAndUpdate(wire.north(),TheKerllos.REDGLOW_LINE.get().defaultBlockState());
                    h.runAfterDelay(24, () -> {
                        h.assertTrue(tank.amount()==0,"同阵输入输出接在同一网时不得借储罐回流");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(batch = "constructAssembly", template = "compact_arena")
    public static void pedestalStorage(GameTestHelper h) {
        var pos = new BlockPos(1,1,1);
        h.setBlock(pos, TheKerllos.CONSTRUCT_PEDESTAL.get());
        var stand = (AssemblyEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        var player = h.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 60));
        stand.exchange(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 8));
        stand.exchange(player);
        h.assertTrue(stand.items.getItem(0).getCount() == 64 && player.getMainHandItem().getCount() == 4,
                "置物台最多接收一组");
        var copy = new AssemblyEntity(stand.getBlockPos(), stand.getBlockState());
        copy.load(stand.saveWithoutMetadata());
        h.assertTrue(copy.items.getItem(0).getCount() == 64, "物品堆应持久化");
        var synced = new AssemblyEntity(stand.getBlockPos(), stand.getBlockState());
        synced.handleUpdateTag(stand.getUpdateTag());
        h.assertTrue(synced.items.getItem(0).is(Items.IRON_INGOT) && synced.items.getItem(0).getCount() == 64,
                "客户端同步包应携带置物台完整物品数量供渲染与 Jade 读取");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        stand.exchange(player);
        h.assertTrue(stand.items.isEmpty() && player.getInventory().countItem(Items.IRON_INGOT) == 64, "整组取回");
        synced.handleUpdateTag(stand.getUpdateTag());
        h.assertTrue(synced.items.getItem(0).isEmpty(), "取回后客户端同步包应清空置物台显示");
        h.succeed();
    }

    @GameTest(batch = "constructAssembly", template = "construct_assembly_array", timeoutTicks = 210)
    public static void assemblyTrial(GameTestHelper h) {
        var materials = ConstructAssemblyArray.ingredients();
        h.assertTrue(materials.size() == 11 && materials.stream().mapToInt(ItemStack::getCount).sum() == 622,
                "装配阵预览应按物品合并必需的 622 块方块");
        h.assertTrue(materials.stream().anyMatch(s -> s.is(TheKerllos.CONSTRUCT_PEDESTAL_ITEM.get())
                && s.getCount() == 12), "装配阵应有十二座置物台");
        h.assertTrue(ConstructAssemblyArray.parts().stream().map(p -> p.offset().getY()).distinct().count() == 13,
                "十三层预览不能漏层");
        var level = h.getLevel();
        // GameTest 的结构起点与模板局部原点可能相差结构方块的高度。
        var origin = h.absolutePos(BlockPos.ZERO);
        var pos = BlockPos.betweenClosedStream(origin, origin.offset(15, 8, 15))
                .filter(p -> level.getBlockState(p).is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get()))
                .findFirst().orElseThrow().immutable();
        var tile = (AssemblyEntity) level.getBlockEntity(pos);
        h.assertTrue(tile != null, "装配台实体未生成 " + level.getBlockState(pos));
        if (!tile.checkStructure()) {
            for (var part : ConstructAssemblyArray.parts()) {
                var actual = level.getBlockState(pos.offset(part.offset()));
                h.assertTrue(actual == part.state(), part.offset() + " expected " + part.state() + " actual " + actual);
            }
            h.fail("装配阵未加载");
        }
        var player = h.makeMockSurvivalPlayer();
        player.setPos(pos.getX()+.5, pos.getY()+1, pos.getZ()+.5);
        var staff = io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem.constructionSample();
        var emptyStaff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, emptyStaff);
        var gold = TheKerllos.MOLTEN_GOLD_INGOT.get();
        var alloy = TheKerllos.DIORITE_ALLOY_INGOT.get();
        var core = TheKerllos.CONSTRUCTION_CORE.get();
        Item[] grid = {gold, TheKerllos.REDGLOW_CRYSTAL_BLOCK_ITEM.get(), gold, alloy, Items.ENCHANTING_TABLE,
                alloy, alloy, core, alloy};
        Item[] outer = {TheKerllos.DISORDER_CRYSTAL.get(), core, TheKerllos.VOID_OBSIDIAN_ITEM.get(),
                TheKerllos.SOURCE_GILDED_INGOT.get(), TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(),
                TheKerllos.VOID_REACTION_CORE.get(), TheKerllos.CONSTRUCTION_CRYSTAL.get(),
                TheKerllos.SOURCE_CRYSTAL.get()};
        for (int i = 0; i < 9; i++) tile.items.setItem(i, new ItemStack(grid[i], 2));
        for (int i = 0; i < 8; i++) tile.stand(i*5%12).items.setItem(0, new ItemStack(outer[i], 2));
        var menu = new AssemblyMenu(1, player.getInventory(), tile);
        h.assertTrue(menu.slots.size() == 57 && menu.getSlot(9).getItem().is(outer[0]), "外围镜像错位");
        menu.clicked(9, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && menu.quickMoveStack(player,9).isEmpty(), "禁止取出镜像");
        tile.activate(player);
        h.assertTrue(!tile.running(), "空杖不得启动");
        ManaStorage.set(ManaStorage.itemTag(emptyStaff), ManaAttribute.MANA1, 25);
        tile.activate(player);
        h.assertTrue(!tile.running(), "本源杖不得启动");
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        tile.items.setItem(4, new ItemStack(Items.BOOK));
        tile.activate(player);
        h.assertTrue(!tile.running(), "中央配方错位不得启动");
        tile.items.setItem(4, new ItemStack(Items.ENCHANTING_TABLE, 2));
        tile.stand(2).items.setItem(0, new ItemStack(Items.STICK));
        tile.activate(player);
        h.assertTrue(!tile.running(), "多余材料必须拒绝");
        tile.stand(2).items.clearContent();
        tile.activate(player);
        h.assertTrue(tile.running() && !menu.stillValid(player), "启动后锁定中央输入");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        tile.stand(0).exchange(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        h.assertTrue(tile.stand(0).items.getItem(0).getCount() == 2, "运行时外围应锁定");
        var corner = pos.offset(6,9,6);
        var original = level.getBlockState(corner);
        level.removeBlock(corner, false);
        h.assertTrue(!tile.checkStructure() && !tile.running() && tile.items.getItem(7).getCount() == 2
                && tile.stand(0).items.getItem(0).getCount() == 2, "拆阵不得吞料");
        level.setBlockAndUpdate(corner, original);
        tile.activate(player);
        h.assertTrue(tile.running(), "复原后应能重启");
        h.runAfterDelay(155, () -> h.assertTrue(tile.running() && tile.result().isEmpty()
                && tile.stand(0).items.getItem(0).getCount() == 2, "装配完成前不能扣料或提前出件"));
        h.runAfterDelay(165, () -> {
            h.assertTrue(!tile.running() && tile.result().is(TheKerllos.THREE_PHASE_ETCHING_TABLE.get().asItem())
                    && tile.result().getCount() == 1, "应仅生成一台三相蚀刻台");
            for (int i = 0; i < 9; i++) h.assertTrue(tile.items.getItem(i).getCount() == 1, "中央扣费错误");
            for (int i = 0; i < 8; i++) h.assertTrue(tile.stand(i*5%12).items.getItem(0).getCount() == 1, "外围扣费错误");
            h.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(staff), ManaAttribute.MANA3) == 25,
                    "试装配方不应扣除法杖魔力");
            tile.collect(player);
            tile.collect(player);
            h.assertTrue(player.getInventory().countItem(TheKerllos.THREE_PHASE_ETCHING_TABLE.get().asItem()) == 1,
                    "重复取件不得复制");
            h.succeed();
        });
    }
}
