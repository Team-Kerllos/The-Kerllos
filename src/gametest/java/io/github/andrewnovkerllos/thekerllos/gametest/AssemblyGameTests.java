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
import io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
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
        int alloyCount = 0, stairCount = 0, roof = 0;
        BlockPos highStairPos = null;
        BlockPos lowerStairPort = null;
        for (var part : ConstructAssemblyArray.parts()) {
            if (ConstructAssemblyArray.optional(part)) {
                level.removeBlock(pos.offset(part.offset()),false);
                roof++;
                h.assertTrue(ConstructAssemblyArray.formed(level,pos),"顶盖应逐格可省");
            }
            if (ConstructAssemblyArray.allowsPort(part)) {
                var target = pos.offset(part.offset());
                level.setBlockAndUpdate(target,port);
                if (part.state().is(TheKerllos.DIORITE_ALLOY_BLOCK.get())) alloyCount++;
                else {
                    stairCount++;
                    if (part.offset().getY() == -1 && level.isEmptyBlock(target.above()) && level.isEmptyBlock(target.above(2))) {
                        lowerStairPort = target;
                    }
                }
            } else if (highStairPos == null && part.state().is(TheKerllos.CONSTRUCT_ALLOY_BRICK_STAIRS.get())) {
                highStairPos = pos.offset(part.offset());
            }
        }
        h.assertTrue(alloyCount==52 && stairCount==92 && roof==9 && ConstructAssemblyArray.formed(level,pos),
                "允许全部合金块及第一、二层楼梯换接口并移除顶盖");
        h.assertTrue(highStairPos != null && lowerStairPort != null, "应定位到高层楼梯与第二层可接线楼梯接口位");
        var oldHighStair = level.getBlockState(highStairPos);
        level.setBlockAndUpdate(highStairPos, port);
        h.assertTrue(!ConstructAssemblyArray.formed(level, pos), "第三层及以上楼梯不得替换为接口");
        level.setBlockAndUpdate(highStairPos, oldHighStair);
        var base = pos.east();
        var old = level.getBlockState(base);
        level.setBlockAndUpdate(base,port);
        h.assertTrue(!ConstructAssemblyArray.formed(level,pos),"底部装配平台仍为必需");
        level.setBlockAndUpdate(base,old);
        var input = lowerStairPort;
        var wire = input.above();
        h.assertTrue(level.isEmptyBlock(wire) && level.isEmptyBlock(wire.above()),"测试接线位置应为空");
        level.setBlockAndUpdate(wire.above(),TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState());
        var tank = (io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock.Tank)
                level.getBlockEntity(wire.above());
        tank.fill(new net.minecraftforge.fluids.FluidStack(
                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get(),1000),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        level.setBlockAndUpdate(wire,TheKerllos.REDGLOW_LINE.get().defaultBlockState());
        var alloyPort = pos.offset(-3, -1, 0);
        var alloyWire = alloyPort.above();
        h.runAfterDelay(8, () -> {
            h.assertTrue(tank.amount()==600 && level.getBlockState(input).getValue(Port.LIT),"楼梯位接口输入应亮起并均分八核");
            for (var part : ConstructAssemblyArray.parts()) if (part.state().is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get()))
                h.assertTrue(((CoreEntity)level.getBlockEntity(pos.offset(part.offset()))).amount()==50,"八核均衡");
            level.setBlockAndUpdate(input,level.getBlockState(input).cycle(Port.OUTPUT));
            h.runAfterDelay(8, () -> {
                h.assertTrue(tank.amount()==1000 && level.getBlockState(input).getValue(Port.LIT),"楼梯位接口输出时发光并返还全部魔力");
                h.runAfterDelay(7, () -> {
                    h.assertTrue(!level.getBlockState(input).getValue(Port.LIT),"空闲必须熄灭");
                    level.removeBlock(wire, false);
                    level.removeBlock(wire.above(), false);
                    level.setBlockAndUpdate(alloyPort, port);
                    level.setBlockAndUpdate(alloyPort.north(), port.cycle(Port.OUTPUT));
                    level.setBlockAndUpdate(alloyWire.above(), TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState());
                    var tank2 = (io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock.Tank)
                            level.getBlockEntity(alloyWire.above());
                    tank2.fill(new net.minecraftforge.fluids.FluidStack(
                            io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get(), 1000),
                            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                    level.setBlockAndUpdate(alloyWire, TheKerllos.REDGLOW_LINE.get().defaultBlockState());
                    level.setBlockAndUpdate(alloyWire.north(), TheKerllos.REDGLOW_LINE.get().defaultBlockState());
                    h.runAfterDelay(24, () -> {
                        h.assertTrue(tank2.amount()==0,"同阵输入输出接在同一网时不得借储罐回流");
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

    @GameTest(batch = "constructAssembly", template = "construct_assembly_array", timeoutTicks = 290)
    public static void threePhaseAssembly(GameTestHelper h) {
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
        Item[] grid = {gold, TheKerllos.DISORDER_CRYSTAL.get(), gold, alloy, Items.CRAFTING_TABLE,
                alloy, alloy, Items.GOLD_BLOCK, alloy};
        Item[] outer = {TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get(), core, TheKerllos.VOID_OBSIDIAN_ITEM.get(),
                TheKerllos.SOURCE_GILDED_INGOT.get(), alloy, TheKerllos.VOID_REACTION_CORE.get(),
                TheKerllos.CONSTRUCTION_CRYSTAL.get(), TheKerllos.SOURCE_CRYSTAL.get(),TheKerllos.SOUL_FLAME_INGOT.get()};
        for (int i = 0; i < 9; i++) tile.items.setItem(i, new ItemStack(grid[i], 2));
        int[] clockwise = {0,3,1,2};
        for (int gap=0; gap<4; gap++) {
            int next = 0;
            for (int i=0; i<12; i++) tile.stand(i).items.setItem(0,i/3==gap ? ItemStack.EMPTY : new ItemStack(outer[next++],2));
            var plan = AssemblyRecipe.THREE_PHASE.match(tile);
            h.assertTrue(plan!=null && plan.corner()==clockwise[gap],"空角顺时针编号错误");
            for (int n=0; n<8; n++) {
                int index = (2*clockwise[gap]+n)%8;
                h.assertTrue(AssemblyRecipe.inwardChannel(index,plan.corner())==n/2-1,
                        "空角两束关闭，顺时针每两道一色");
            }
        }
        var bank = cores(h,pos);
        player.setItemInHand(InteractionHand.MAIN_HAND,staff);
        tile.activate(player);
        h.assertTrue(!tile.running() && charge(staff)==25,"缺魔不得扣杖");
        bank[0].refill();
        tile.stand(9).items.setItem(0,tile.stand(8).items.removeItem(0,2));
        tile.activate(player);
        h.assertTrue(!tile.running() && charge(staff)==25,"零散三个空位不算空角");
        tile.stand(8).items.setItem(0,tile.stand(9).items.removeItem(0,2));
        player.setItemInHand(InteractionHand.MAIN_HAND,emptyStaff);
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
        tile.items.setItem(4, new ItemStack(Items.CRAFTING_TABLE, 2));
        tile.stand(9).items.setItem(0, new ItemStack(Items.STICK));
        tile.activate(player);
        h.assertTrue(!tile.running(), "多余材料必须拒绝");
        tile.stand(9).items.clearContent();
        tile.activate(player);
        h.assertTrue(tile.running() && !menu.stillValid(player), "启动后锁定中央输入");
        h.assertTrue(charge(staff)==20 && tile.emptyCorner()==2,"启动费与空角");
        var client = new AssemblyEntity(pos,tile.getBlockState());
        client.handleUpdateTag(tile.getUpdateTag());
        h.assertTrue(client.recipe()==AssemblyRecipe.THREE_PHASE && client.emptyCorner()==2,"客户端空角同步");
        for (var c : bank) h.assertTrue(c.reserved()==1000 &&
                c.drain(16000,FluidAction.SIMULATE).getAmount()==c.amount()-1000,"不得取出预留");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        tile.stand(0).exchange(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        h.assertTrue(tile.stand(0).items.getItem(0).getCount() == 2, "运行时外围应锁定");
        var corner = pos.offset(6,9,6);
        var original = level.getBlockState(corner);
        level.removeBlock(corner, false);
        h.assertTrue(!tile.checkStructure() && !tile.running() && tile.items.getItem(7).getCount() == 2
                && tile.stand(0).items.getItem(0).getCount() == 2, "拆阵不得吞料");
        h.assertTrue(java.util.Arrays.stream(bank).mapToInt(CoreEntity::available).sum()==16000
                && charge(staff)==20,"取消释放核心额度但不退启动费");
        level.setBlockAndUpdate(corner, original);
        tile.activate(player);
        h.assertTrue(tile.running(), "复原后应能重启");
        h.runAfterDelay(235, () -> h.assertTrue(tile.running() && tile.result().isEmpty()
                && tile.stand(0).items.getItem(0).getCount() == 2, "装配完成前不能扣料或提前出件"));
        h.runAfterDelay(245, () -> {
            h.assertTrue(!tile.running() && tile.result().is(TheKerllos.THREE_PHASE_ETCHING_TABLE.get().asItem())
                    && tile.result().getCount() == 1, "应仅生成一台三相蚀刻台");
            for (int i = 0; i < 9; i++) h.assertTrue(tile.items.getItem(i).getCount() == 1, "中央扣费错误");
            for (int i = 0; i < 9; i++) h.assertTrue(tile.stand(i).items.getItem(0).getCount() == 1, "外围扣费错误");
            h.assertTrue(charge(staff)==15 && charge(tile.result())==8000
                    && java.util.Arrays.stream(bank).mapToInt(CoreEntity::amount).sum()==8000,"三相魔力结算");
            tile.collect(player);
            tile.collect(player);
            h.assertTrue(player.getInventory().countItem(TheKerllos.THREE_PHASE_ETCHING_TABLE.get().asItem()) == 1,
                    "重复取件不得复制");
            h.succeed();
        });
    }

    @GameTest(batch = "constructAssembly", template = "compact_arena")
    public static void equipmentRetainsMaterials(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2,2,2));
        var player = h.makeMockSurvivalPlayer();
        for (var recipe : AssemblyRecipe.values()) {
            var block = recipe.product;
            var state = block.defaultBlockState();
            var stack = recipe.result(new long[4]);
            level.setBlockAndUpdate(pos,state);
            block.setPlacedBy(level,pos,state,player,stack);
            var be = level.getBlockEntity(pos);
            be.load(be.saveWithoutMetadata());
            if (be instanceof io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity table) {
                h.assertTrue(table.getTotalMana()==0,"制作属性不得充入工作槽");
                table.injectMana(ManaAttribute.MANA3,500);
            }
            var drop = net.minecraft.world.level.block.Block.getDrops(state,level,pos,be).get(0);
            h.assertTrue(charge(drop)==recipe.cost/recipe.count,"拆除后应保留单件材料属性");
            level.removeBlock(pos,false);
        }
        h.succeed();
    }

    private static int charge(ItemStack s) {
        return ManaStorage.get(ManaStorage.peekItemTag(s),ManaAttribute.MANA3);
    }

    private static CoreEntity[] cores(GameTestHelper h, BlockPos pos) {
        return ConstructAssemblyArray.parts().stream()
                .filter(p -> p.state().is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get()))
                .map(p -> (CoreEntity)h.getLevel().getBlockEntity(pos.offset(p.offset()))).toArray(CoreEntity[]::new);
    }

    @GameTest(batch = "constructAssembly", template = "construct_assembly_array", timeoutTicks = 180)
    public static void etchingPedestalBatch(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(BlockPos.ZERO);
        var pos = BlockPos.betweenClosedStream(origin, origin.offset(15,8,15))
                .filter(p -> level.getBlockState(p).is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get()))
                .findFirst().orElseThrow().immutable();
        var tile = (AssemblyEntity)level.getBlockEntity(pos);
        var player = h.makeMockSurvivalPlayer();
        player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        var staff = GravityStaffItem.constructionSample();
        player.setItemInHand(InteractionHand.MAIN_HAND,staff);
        var a = TheKerllos.DIORITE_ALLOY_INGOT.get();
        var d = Items.POLISHED_DIORITE;
        var grid = new Item[]{a,Items.AIR,a,d,d,d,a,d,a};
        for (int i=0; i<9; i++) tile.items.setItem(i,new ItemStack(grid[i]));
        tile.stand(1).items.setItem(0,new ItemStack(Items.COPPER_INGOT,5));
        tile.stand(4).items.setItem(0,new ItemStack(Items.GOLD_NUGGET,4));
        tile.stand(6).items.setItem(0,new ItemStack(TheKerllos.DISORDER_PEARL.get(),3));
        tile.stand(9).items.setItem(0,DissociatorBlockEntity.standardCrystal().copyWithCount(2));
        tile.stand(10).items.setItem(0,DissociatorBlockEntity.standardCrystal().copyWithCount(2));
        var bank = cores(h,pos);
        bank[0].refill();
        tile.activate(player);
        h.assertTrue(!tile.running() && charge(staff)==25,"少一颗珍珠应失败");
        tile.stand(6).items.setItem(0,new ItemStack(TheKerllos.DISORDER_PEARL.get(),4));
        ManaStorage.set(ManaStorage.itemTag(staff),ManaAttribute.MANA3,4);
        tile.activate(player);
        h.assertTrue(!tile.running() && charge(staff)==4,"不足五点不可装配");
        ManaStorage.set(ManaStorage.itemTag(staff),ManaAttribute.MANA3,5);
        tile.activate(player);
        h.assertTrue(tile.running() && tile.emptyCorner()==-1 && GravityStaffItem.modelForm(staff)==0,
                "基座启动耗尽法杖恢复空形态");
        for (var c : bank) h.assertTrue(c.reserved()==50,"每核预留五十");
        h.runAfterDelay(60, () -> {
            for (var c : bank) {
                c.load(c.saveWithoutMetadata());
                var handler = c.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER)
                        .resolve().orElseThrow();
                h.assertTrue(handler.drain(16000,FluidAction.SIMULATE).getAmount()==c.amount()-50,
                        "管道不得抽走重载后的预留魔力");
            }
            h.assertTrue(tile.running() && tile.result().isEmpty(),"基座提前出货");
            tile.load(tile.saveWithoutMetadata());
            h.assertTrue(tile.running(),"重载须保留任务");
        });
        h.runAfterDelay(125, () -> {
            var stack = tile.result();
            h.assertTrue(stack.is(TheKerllos.ETCHING_PEDESTAL_ITEM.get()) && stack.getCount()==4
                    && charge(stack)==225,"基座平分材料及装配魔力");
            h.assertTrue(tile.stand(1).items.getItem(0).getCount()==1 && tile.stand(10).items.isEmpty()
                    && tile.items.isEmpty(),"仅扣所需数量");
            h.assertTrue(java.util.Arrays.stream(bank).mapToInt(CoreEntity::available).sum()==15600,"核心只扣一次");
            h.succeed();
        });
    }
}
