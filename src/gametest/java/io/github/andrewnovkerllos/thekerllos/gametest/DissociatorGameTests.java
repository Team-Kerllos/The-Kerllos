// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import net.minecraft.world.InteractionHand;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class DissociatorGameTests {
    @GameTest(batch = "constructLogistics", template = "medium_arena")
    public static void loopAndEtchingPriority(GameTestHelper h) {
        var l = h.getLevel();
        var p = h.absolutePos(new BlockPos(3,2,3));
        for (var q : java.util.List.of(p,p.east(),p.south(),p.east().south())) {
            l.setBlockAndUpdate(q.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(q,TheKerllos.REDGLOW_LINE.get().defaultBlockState());
        }
        l.setBlockAndUpdate(p.west(),TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var machine = (DissociatorBlockEntity)l.getBlockEntity(p.west());
        var tag = machine.saveWithoutMetadata();
        tag.putInt("Stored",271);
        machine.load(tag);
        l.setBlockAndUpdate(p.north(),TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState());
        var tank = (ConstructionTankBlock.Tank)l.getBlockEntity(p.north());
        tank.fill(new net.minecraftforge.fluids.FluidStack(
                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get(),500),
                IFluidHandler.FluidAction.EXECUTE);
        var target = p.east(2);
        var table = TheKerllos.THREE_PHASE_ETCHING_TABLE.get().defaultBlockState();
        l.setBlockAndUpdate(target,table);
        l.setBlockAndUpdate(target.south(),table);
        var valid = (TableEntity)l.getBlockEntity(target);
        var wrong = (TableEntity)l.getBlockEntity(target.south());
        wrong.injectMana(ManaAttribute.MANA1,1);
        h.runAfterDelay(4, () -> {
            h.assertTrue(valid.getTotalMana()==200 && machine.stored()==71 && tank.amount()==500,
                    "环路仅结算一次，优先解离机供魔");
            h.runAfterDelay(4, () -> {
                h.assertTrue(valid.getTotalMana()==400 && wrong.getTotalMana()==1 && tank.amount()==371
                        && machine.stored()==0,"储罐补差，异种魔力拒收");
                h.succeed();
            });
        });
    }

    @GameTest(batch = "constructLogistics", template = "medium_arena")
    public static void dustRateAndSteps(GameTestHelper h) {
        var l = h.getLevel();
        var p = h.absolutePos(new BlockPos(3,2,3));
        var wire = TheKerllos.REDGLOW_LINE.get().defaultBlockState();
        l.setBlockAndUpdate(p.west(),TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var machine = (DissociatorBlockEntity)l.getBlockEntity(p.west());
        var tag = machine.saveWithoutMetadata();
        tag.putInt("Stored",2000);
        machine.load(tag);
        l.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(p.east(),Blocks.STONE.defaultBlockState());
        var upper = p.east().above();
        l.setBlockAndUpdate(p,wire);
        h.assertTrue(ConstructLine.visualLinks(l,p)==15,"单独粉末即使紧邻设备也应显示十字");
        var sample = new ConstructLine.Node(p,wire);
        sample.setLevel(l);
        long start = l.getGameTime();
        sample.triggerEvent(1,Direction.WEST.ordinal() | (Direction.EAST.ordinal()<<3));
        var side = Direction.EAST;
        h.assertTrue(sample.brightness(side,start,0)==0 && sample.brightness(side,start+9,0)==.5f
                && sample.brightness(side,start+18,0)==1 && sample.brightness(side,start+27,0)==.5f
                && sample.brightness(side,start+36,0)==0,"即使仅传输一次，流光也须各用 18 刻渐入和渐出");
        l.setBlockAndUpdate(upper,wire);
        int east = 1 << Direction.EAST.get2DDataValue();
        int west = 1 << Direction.WEST.get2DDataValue();
        h.assertTrue(ConstructLine.visualLinks(l,p)==(east | west | east<<4),"接通后只显示实际线路与爬墙段");
        var tank = TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState();
        l.setBlockAndUpdate(upper.north(),tank);
        l.setBlockAndUpdate(upper.south(),tank);
        var a = (ConstructionTankBlock.Tank)l.getBlockEntity(upper.north());
        var b = (ConstructionTankBlock.Tank)l.getBlockEntity(upper.south());
        h.runAfterDelay(20, () -> {
            h.assertTrue(a.amount()==500 && b.amount()==500 && machine.stored()==1000,
                    "爬墙分叉每秒合计 1000，实际 " + a.amount()+"/"+b.amount()+"/"+machine.stored());
            var low = (io.github.andrewnovkerllos.thekerllos.block.ConstructLine.Node)l.getBlockEntity(p);
            var high = (io.github.andrewnovkerllos.thekerllos.block.ConstructLine.Node)l.getBlockEntity(upper);
            h.assertTrue(low.offset(Direction.EAST)==0 && high.offset(Direction.WEST)==2
                    && high.incoming(Direction.WEST) && !low.incoming(Direction.EAST),"爬升须计入立面长度");
            h.assertTrue(high.active(Direction.NORTH,l.getGameTime()) && high.active(Direction.SOUTH,l.getGameTime()),
                    "轮流供魔时两支路均应连续发光");
            h.assertTrue(low.brightness(Direction.EAST,l.getGameTime(),0)==1,"持续供魔时渐入完成后保持满亮");
            l.removeBlock(upper,false);
            h.assertTrue(ConstructLine.visualLinks(l,p)==15,"断开后恢复十字");
            h.runAfterDelay(5, () -> {
                h.assertTrue(machine.stored()==1000,"断路不扣魔");
                h.succeed();
            });
        });
    }

    @GameTest(batch = "constructionLogistics", template = "compact_arena")
    public static void assemblyMaterials(GameTestHelper h) {
        var a = TheKerllos.DIORITE_ALLOY_INGOT.get();
        var g = Items.GLASS;
        var s = Items.POLISHED_DIORITE;
        var k = TheKerllos.CONSTRUCTION_CORE.get();
        var p = Items.PISTON;
        var core = craft(h, a,g,a,g,k,g,a,p,a);
        h.assertTrue(core.is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get()) && core.getCount()==2
                && mana(core)==250, "两座装配核心各继承250点");
        var table = craft(h, a,TheKerllos.CONSTRUCTION_CRYSTAL.get(),a,p,k,p,a,Items.CRAFTING_TABLE,a);
        h.assertTrue(table.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get()) && mana(table)==625, "装配台材料魔力");
        h.assertTrue(craft(h, a,s,a,s,Items.REDSTONE,s,a,s,a).getCount()==8, "装配平台一出八");
        h.assertTrue(craft(h, s,s,s,s,a,s,s,s,s).getCount()==8, "合金块一出八");
        h.assertTrue(craft(h, Items.GOLD_NUGGET,g,Items.GOLD_NUGGET,Items.AIR,a,Items.AIR,s,s,s)
                .getCount()==4, "置物台一出四");

        var level = h.getLevel();
        var player = h.makeMockSurvivalPlayer();
        var menu = new net.minecraft.world.inventory.StonecutterMenu(1, player.getInventory());
        var brick = new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get(), 2);
        menu.getSlot(0).set(brick);
        int index = -1;
        for (int i=0; i<menu.getRecipes().size(); i++) {
            if (menu.getRecipes().get(i).getResultItem(level.registryAccess())
                    .is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get())) index=i;
        }
        h.assertTrue(index>=0 && menu.clickMenuButton(player,index), "应可切制本源台阶");
        var slabs = menu.getSlot(1).getItem();
        h.assertTrue(slabs.getCount()==2 && !slabs.hasTag(), "一块固有20点的砖应切出两块普通台阶");
        var changed = brick.copy();
        ManaStorage.set(ManaStorage.itemTag(changed), ManaAttribute.MANA3, 3);
        menu.getSlot(0).set(changed);
        h.assertTrue(menu.getSlot(1).getItem().isEmpty() && menu.getRecipes().stream().noneMatch(
                recipe -> recipe.getResultItem(level.registryAccess()).is(slabs.getItem())), "换堆后不得继承旧预览或均分奇数魔力");
        var even = brick.copy();
        ManaStorage.set(ManaStorage.itemTag(even), ManaAttribute.MANA3, 6);
        menu.getSlot(0).set(even);
        menu.clickMenuButton(player,index);
        h.assertTrue(mana(menu.getSlot(1).getItem())==3, "切石按单件分摊附加属性");
        h.succeed();
    }

    private static void useCarrier(Player player, ItemStack held, BlockPos pos, boolean reverse) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(reverse);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        held.getItem().onItemUseFirst(held, new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND, hit));
        player.setShiftKeyDown(false);
    }

    @GameTest(batch = "constructionLogistics", template = "compact_arena")
    public static void manualConstructionTransfer(GameTestHelper h) {
        var level = h.getLevel();
        var p = h.absolutePos(new BlockPos(2, 2, 2));
        var player = h.makeMockSurvivalPlayer();
        var cell = new ItemStack(TheKerllos.CONSTRUCTION_CELL.get());
        var portable = new ItemStack(TheKerllos.CONSTRUCTION_TANK_ITEM.get());
        level.setBlockAndUpdate(p, TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var machine = (DissociatorBlockEntity)level.getBlockEntity(p);
        var tag = machine.saveWithoutMetadata();
        tag.putInt("Stored", 1800);
        tag.putInt("Fusing", 1);
        machine.load(tag);
        useCarrier(player, cell, p, false);
        useCarrier(player, portable, p, false);
        h.assertTrue(mana(cell)==1000 && mana(portable)==700 && machine.stored()==100, "解离机应保留融合费用");
        useCarrier(player, portable, p, true);
        h.assertTrue(machine.stored()==100, "解离机禁止回灌");

        level.setBlockAndUpdate(p, TheKerllos.CONSTRUCTION_TANK.get().defaultBlockState());
        var tank = (ConstructionTankBlock.Tank)level.getBlockEntity(p);
        useCarrier(player, cell, p, true);
        h.assertTrue(tank.amount()==1000 && mana(cell)==0 && !cell.isEmpty(), "放电后应保留空单元");
        useCarrier(player, cell, p, false);
        h.assertTrue(tank.amount()==0 && mana(cell)==1000, "应可从储罐回充");

        level.setBlockAndUpdate(p, TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get().defaultBlockState());
        var core = (io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity)level.getBlockEntity(p);
        var material = new ItemStack(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get());
        ManaStorage.set(ManaStorage.itemTag(material), ManaAttribute.MANA3, 250);
        core.setMaterialMana(material);
        core.refill();
        core.drain(250, IFluidHandler.FluidAction.EXECUTE);
        useCarrier(player, cell, p, false);
        h.assertTrue(core.amount()==16000 && mana(cell)==750, "核心仅收剩余空间");
        useCarrier(player, portable, p, true);
        h.assertTrue(core.amount()==12700 && mana(portable)==4000, "核心可向手持罐放电");
        useCarrier(player, portable, p, false);
        var drop = net.minecraft.world.level.block.Block.getDrops(core.getBlockState(), level, p, core).get(0);
        h.assertTrue(mana(drop)==250 && core.amount()==16000 && mana(portable)==700, "材料与工作量必须独立");

        level.setBlockAndUpdate(p, TheKerllos.THREE_PHASE_ETCHING_TABLE.get().defaultBlockState());
        var table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, p);
        useCarrier(player, cell, p, false);
        h.assertTrue(table.getTotalMana()==750 && mana(cell)==0, "单元直充蚀刻台");
        useCarrier(player, cell, p, true);
        h.assertTrue(table.getTotalMana()==750 && mana(cell)==0, "禁止反抽蚀刻台");
        level.removeBlock(p, false);
        level.setBlockAndUpdate(p, TheKerllos.THREE_PHASE_ETCHING_TABLE.get().defaultBlockState());
        table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, p);
        table.injectMana(ManaAttribute.MANA1, 1);
        useCarrier(player, portable, p, false);
        h.assertTrue(table.getTotalMana()==1 && mana(portable)==700, "异种拒收不得吞魔");
        h.succeed();
    }

    private static int mana(ItemStack stack) {
        return ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA3);
    }

    private static ItemStack craft(GameTestHelper h, Item... items) {
        var grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        }, 3, 3);
        for (int i = 0; i < items.length; i++) {
            grid.setItem(i, items[i] == TheKerllos.CONSTRUCTION_CRYSTAL.get()
                    ? DissociatorBlockEntity.standardCrystal() : items[i] == TheKerllos.CONSTRUCTION_CORE.get()
                    ? DissociatorBlockEntity.standardCore() : new ItemStack(items[i]));
        }
        var level = h.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var result = recipe.assemble(grid, level.registryAccess());
        if (result.is(TheKerllos.CONSTRUCTION_CORE.get())) {
            ManaStorage.set(ManaStorage.itemTag(grid.getItem(1)), ManaAttribute.MANA3, 124);
            h.assertTrue(!recipe.matches(grid, level), "少一点衍构不能冒充满晶");
        }
        return result;
    }

    @GameTest(template = "compact_arena")
    public static void constructionStorage(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var a = TheKerllos.DIORITE_ALLOY_INGOT.get();
        var c = TheKerllos.CONSTRUCTION_CRYSTAL.get();
        var g = Items.GLASS;
        var cell = craft(h, Items.AIR, Items.GOLD_NUGGET, Items.AIR, a, TheKerllos.REDGLOW_MIXED_DUST.get(),
                a, Items.AIR, Items.COPPER_INGOT, Items.AIR);
        h.assertTrue(cell.is(TheKerllos.CONSTRUCTION_CELL.get()) && mana(cell) == 0
                && ConstructionTankBlock.cellLevel(cell) == 0, "新制单元应为空");
        ManaStorage.set(ManaStorage.itemTag(cell), ManaAttribute.MANA3, 500);
        h.assertTrue(ConstructionTankBlock.cellLevel(cell) == 0.5F
                && ConstructionTankBlock.cellLevel(new ItemStack(cell.getItem())) == 0, "单元中间和空档");
        var item = craft(h, a,g,a,g,c,g,a,g,a);
        var block = TheKerllos.CONSTRUCTION_TANK.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var tank = (ConstructionTankBlock.Tank) level.getBlockEntity(pos);
        var player = h.makeMockSurvivalPlayer();
        block.setPlacedBy(level, pos, tank.getBlockState(), player, item);
        h.assertTrue(item.is(block.asItem()) && tank.amount() == 125, "储罐应继承结晶余额");
        player.setPos(pos.getX()+0.5, pos.getY()+1, pos.getZ()+0.5);
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        for (int tick = 1; tick <= 100; tick++) {
            player.tickCount++;
            player.setOnGround(tick != 20);
            staff.inventoryTick(level, player, 0, true);
            if (tick == 59) h.assertTrue(tank.amount() == 125 && mana(staff) == 0, "离罐必须重新计时");
            if (tick == 60) h.assertTrue(tank.amount() == 100 && mana(staff) == 25, "持续站罐应充能");
        }
        h.assertTrue(tank.amount() == 100 && GravityStaffItem.modelForm(staff.copy()) == 0.75F, "形态排他");
        var drops = net.minecraft.world.level.block.Block.getDrops(tank.getBlockState(), level, pos, tank);
        h.assertTrue(drops.size() == 1 && mana(drops.get(0)) == 100, "拆下仅保留余量");
        tank.refill();
        h.assertTrue(tank.amount() == 4000 && !tank.drain(4001)
                && tank.getBlockState().getValue(ConstructionTankBlock.CHARGE) == 6, "满罐与超额扣费保护");

        // 校验衍构魔力储罐 Forge IFluidHandler 流体接口、排他过滤、客户端同步、以及绑定蚀刻台输魔。
        var cap = tank.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER,
                net.minecraft.core.Direction.UP).orElseThrow(AssertionError::new);
        h.assertTrue(cap.getTanks() == 1 && cap.getTankCapacity(0) == 4000
                        && cap.getFluidInTank(0).getAmount() == 4000
                        && cap.getFluidInTank(0).getFluid().isSame(
                                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get()),
                "储罐 IFluidHandler 应实时映射 4000 mB 衍构魔力流体");
        var drained = cap.drain(1500, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(drained.getAmount() == 1500 && tank.amount() == 2500
                        && Math.abs(tank.fillRatio() - 2500.0F / 4000.0F) < 1e-4F,
                "抽取 1500 mB 后余额与液面比例必须同步更新为 2500");
        h.assertTrue(cap.fill(new net.minecraftforge.fluids.FluidStack(
                                net.minecraft.world.level.material.Fluids.WATER, 500),
                        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0
                        && cap.fill(new net.minecraftforge.fluids.FluidStack(
                                io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get(), 500),
                        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0,
                "衍构魔力储罐必须拒绝水与非衍构魔力流体");
        int filled = cap.fill(new net.minecraftforge.fluids.FluidStack(
                        io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.CONSTRUCT.source.get(), 2000),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(filled == 1500 && tank.amount() == 4000, "超容注入必须精准截断至 4000 mB 上限");

        // 校验可作为蚀刻台绑定外部储罐批量供给衍构魔力。
        var tableRel = new BlockPos(4, 2, 2);
        var tablePos = h.absolutePos(tableRel);
        h.setBlock(tableRel, TheKerllos.THREE_PHASE_ETCHING_TABLE.get());
        h.assertTrue(io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.isBindableManaTank(level, pos),
                "衍构魔力储罐必须允许蚀刻台通过引力法杖绑定");
        var table = io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity.at(level, tablePos);
        h.assertTrue(table != null, "测试蚀刻台应就绪");
        table.bindTank(pos);
        h.assertTrue(table.getTotalMana() == 2000
                        && table.getStoredAttribute() == ManaAttribute.MANA3
                        && tank.amount() == 2000,
                "绑定蚀刻台应立即批量转入 2000 mB 衍构魔力且储罐精准余留 2000 mB");

        // 校验本源结晶悬浮窗只读补显固有 25 本源（不写 NBT，显式归零不回落，余晶显示实际余额）。
        var plainCrystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        var plainDisplay = io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.effectiveDisplayTag(plainCrystal);
        h.assertTrue(!plainCrystal.hasTag()
                        && ManaStorage.get(plainDisplay, ManaAttribute.MANA1) == 25,
                "普通本源结晶应只读补显 25 本源且不写入 NBT");
        var zeroCrystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        ManaStorage.set(ManaStorage.itemTag(zeroCrystal), ManaAttribute.MANA1, 0);
        h.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.effectiveDisplayTag(zeroCrystal)).isEmpty(),
                "显式归零的本源结晶不得回落补显 25");
        var partialCrystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        ManaStorage.set(ManaStorage.itemTag(partialCrystal), ManaAttribute.MANA1, 9);
        h.assertTrue(ManaStorage.get(
                        io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.effectiveDisplayTag(partialCrystal),
                        ManaAttribute.MANA1) == 9,
                "余晶应按显式余额 9 显示");

        // 校验衍构系列建材（闪长合金块、衍构合金砖套、錾制衍构合金砖、衍构合金柱）与装配阵 4 方块注册，及 16000 mB 装配核心。
        var corePos = h.absolutePos(new BlockPos(2, 2, 4));
        level.setBlockAndUpdate(corePos, TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get().defaultBlockState());
        var core = (io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity)
                level.getBlockEntity(corePos);
        h.assertTrue(core != null && core.getTankCapacity(0) == 16000 && core.amount() == 0,
                "衍构装配核心容量必须为 16000 mB 且初始为空");
        var coreEmptyDrops = net.minecraft.world.level.block.Block.getDrops(core.getBlockState(), level, corePos, core);
        h.assertTrue(coreEmptyDrops.size() == 1 && !coreEmptyDrops.get(0).hasTag(),
                "空衍构装配核心挖下不得携带冗余 NBT");
        h.assertTrue(core.fill(new net.minecraftforge.fluids.FluidStack(
                        io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.VOID.source.get(), 1000),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0,
                "衍构装配核心必须拒绝非衍构魔力流体");
        core.refill();
        h.assertTrue(core.amount() == 16000 && Math.abs(core.fillRatio() - 1.0F) < 1e-4F,
                "衍构装配核心补满后应精确持有 16000 mB 衍构魔力");
        var coreFullDrops = net.minecraft.world.level.block.Block.getDrops(core.getBlockState(), level, corePos, core);
        h.assertTrue(coreFullDrops.size() == 1
                        && coreFullDrops.get(0).getTagElement("BlockEntityTag") != null
                        && coreFullDrops.get(0).getTagElement("BlockEntityTag").getCompound("Tank").getInt("Amount") == 16000,
                "满魔衍构装配核心挖下必须完整保留 16000 mB 储量");
        h.assertTrue(io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.isBindableManaTank(level, corePos),
                "衍构装配核心必须支持蚀刻台绑定供能");
        h.assertTrue(TheKerllos.DIORITE_ALLOY_BLOCK.isPresent()
                        && TheKerllos.CONSTRUCT_ALLOY_BRICKS.isPresent()
                        && TheKerllos.CONSTRUCT_ALLOY_BRICK_STAIRS.isPresent()
                        && TheKerllos.CONSTRUCT_ALLOY_BRICK_SLAB.isPresent()
                        && TheKerllos.CONSTRUCT_ALLOY_BRICK_WALL.isPresent()
                        && TheKerllos.CHISELED_CONSTRUCT_ALLOY_BRICKS.isPresent()
                        && TheKerllos.CONSTRUCT_ALLOY_PILLAR.isPresent()
                        && TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.isPresent()
                        && TheKerllos.CONSTRUCT_ASSEMBLY_PLATFORM.isPresent()
                        && TheKerllos.CONSTRUCT_PEDESTAL.isPresent(),
                "全部衍构建材与装配阵专用方块均须正确注册");
        h.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 100)
    public static void dissociatorHazard(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var block = TheKerllos.DISSOCIATOR.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var player = h.makeMockSurvivalPlayer();
        player.setPos(pos.getX()+0.5, pos.getY()+0.9375, pos.getZ()+0.5);
        int[] ticks = {0};
        h.onEachTick(() -> {
            int tick = ++ticks[0];
            if (player.invulnerableTime > 0) player.invulnerableTime--;
            var state = level.getBlockState(pos);
            block.entityInside(state, level, pos, player);
            block.entityInside(state, level, pos, player);
            if (tick == 1) h.assertTrue(player.getDeltaMovement().y < 0, "应向下拉扯");
            if (tick == 50) h.assertTrue(Math.abs(player.getHealth() - 7.6F) < 0.01F, "五次指数伤害");
            if (tick == 59) h.assertTrue(player.isAlive(), "不应提前致死");
            if (tick == 60) {
                h.assertTrue(!player.isAlive(), "第六次伤害应致死");
                var last = player.getLastDamageSource();
                h.assertTrue(last != null && last.is(DissociatorBlockEntity.GRIND_DAMAGE)
                        && "thekerllos.dissociator".equals(last.getMsgId()), "辊口致死应使用衍构解离机自定义伤害类型");
                h.succeed();
            }
        });
    }

    @GameTest(template = "tiny")
    public static void constructionRecipes(GameTestHelper h) {
        var d = Items.DIORITE;
        var i = Items.IRON_INGOT;
        var c = Items.COPPER_INGOT;
        var blanks = craft(h, d,i,d,c,Items.REDSTONE,c,d,i,d);
        h.assertTrue(blanks.is(TheKerllos.DIORITE_ALLOY_BLANK.get()) && blanks.getCount() == 5, "粗胚产量应为五");
        var input = new SimpleContainer(blanks);
        var level = h.getLevel();
        var blast = level.getRecipeManager().getRecipeFor(RecipeType.BLASTING, input, level).orElseThrow();
        var ingot = blast.assemble(input, level.registryAccess());
        var a = TheKerllos.DIORITE_ALLOY_INGOT.get();
        h.assertTrue(ingot.is(a) && ingot.getCount() == 1 && blast.getCookingTime() == 100, "粗胚高炉配方错误");
        var b = TheKerllos.CONSTRUCTION_CRYSTAL.get();
        var core = craft(h, a,b,a,b,Items.COMPARATOR,b,a,b,a);
        h.assertTrue(core.is(TheKerllos.CONSTRUCTION_CORE.get()) && mana(core) == 500, "核心继承四枚结晶");
        var p = Items.POLISHED_DIORITE;
        h.assertTrue(craft(h, i,Items.COMPARATOR,i,Items.PISTON,Items.FURNACE,Items.PISTON,p,Items.HOPPER,p)
                .is(TheKerllos.DISSOCIATOR_ITEM.get()), "解离机中心使用熔炉");
        h.succeed();
    }

    private static IItemHandler port(DissociatorBlockEntity machine, Direction side) {
        return machine.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElseThrow(IllegalStateException::new);
    }

    private static void advance(DissociatorBlockEntity machine, int ticks) {
        for (int i = 0; i < ticks; i++) {
            DissociatorBlockEntity.tick(machine.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
    }

    @GameTest(template = "compact_arena")
    public static void dissociatorFacesAndBalance(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var level = h.getLevel();
        for (var front : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(pos, TheKerllos.DISSOCIATOR.get().defaultBlockState()
                    .setValue(DissociatorBlock.FACING, front));
            var m = (DissociatorBlockEntity) level.getBlockEntity(pos);
            var top = port(m, Direction.UP);
            var left = port(m, front.getClockWise());
            var right = port(m, front.getCounterClockWise());
            var bottom = port(m, Direction.DOWN);
            var crystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
            var dust = new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get());
            h.assertTrue(!m.getCapability(ForgeCapabilities.ITEM_HANDLER, front).isPresent()
                    && !m.getCapability(ForgeCapabilities.ITEM_HANDLER, front.getOpposite()).isPresent()
                    && !left.insertItem(0, dust, false).isEmpty() && !right.insertItem(0, crystal, false).isEmpty()
                    && !bottom.insertItem(0, dust, false).isEmpty(), "正背面与反向输入应拒绝");
            h.assertTrue(top.insertItem(0, new ItemStack(Items.PISTON), true).isEmpty()
                    && top.getStackInSlot(0).isEmpty(), "模拟插入不扣物");
            top.insertItem(0, new ItemStack(Items.PISTON), false);
            left.insertItem(0, crystal, false);
            right.insertItem(0, dust, false);
            h.assertTrue(left.extractItem(0, 1, false).isEmpty(), "输入面禁止抽取");
            advance(m, 19);
            h.assertTrue(m.stored() == 0, "解离过早");
            advance(m, 40);
            h.assertTrue(m.stored() == 100 && bottom.getStackInSlot(0).isEmpty(), "融合提前结算");
            var saved = m.saveWithoutMetadata();
            m.load(saved);
            advance(m, 1);
            h.assertTrue(m.stored() == 0 && left.getStackInSlot(0).isEmpty() && right.getStackInSlot(0).isEmpty()
                    && mana(bottom.extractItem(0, 1, true)) == 125 && mana(bottom.extractItem(0, 1, false)) == 125
                    && bottom.extractItem(0, 1, false).isEmpty(), "重载后仅结算一次");
            level.removeBlock(pos, false);
            h.assertTrue(!top.isItemValid(0, new ItemStack(Items.PISTON)), "拆机后旧接口必须失效");
        }
        h.succeed();
    }

    @GameTest(template = "compact_arena")
    public static void dissociatorLimits(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(pos, TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var m = (DissociatorBlockEntity) h.getLevel().getBlockEntity(pos);
        var inv = m.inventory();
        var chest = new ItemStack(Items.CHEST);
        chest.getOrCreateTagElement("BlockEntityTag").putString("LootTable","test");
        h.assertTrue(!inv.isItemValid(0, chest) && DissociatorBlockEntity.FEEDS.size() == 59, "白名单保护");
        var drain = m.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(IllegalStateException::new);
        for (var feed : DissociatorBlockEntity.FEEDS) {
            for (Item item : feed.items()) {
                inv.setStackInSlot(0, new ItemStack(item));
                advance(m, 20);
                h.assertTrue(drain.drain(2000, IFluidHandler.FluidAction.EXECUTE).getAmount() == feed.amount(),
                        "产魔量错误 " + item);
            }
        }
        inv.setStackInSlot(0, new ItemStack(Items.ANVIL, 5));
        advance(m, 100);
        h.assertTrue(m.stored() == 2000 && inv.getStackInSlot(0).getCount() == 1, "满罐应停机");
        var test = drain.drain(499, IFluidHandler.FluidAction.SIMULATE);
        h.assertTrue(m.stored() == 2000 && drain.fill(test, IFluidHandler.FluidAction.EXECUTE) == 0, "流体只出不进");
        drain.drain(499, IFluidHandler.FluidAction.EXECUTE);
        advance(m, 20);
        h.assertTrue(m.stored() == 1501 && !inv.getStackInSlot(0).isEmpty(), "空间差一点不可吞料");
        inv.setStackInSlot(0, ItemStack.EMPTY);
        var source = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2);
        ManaStorage.set(ManaStorage.itemTag(source), ManaAttribute.MANA1, 7);
        inv.setStackInSlot(1, source);
        inv.setStackInSlot(2, new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get(), 2));
        inv.setStackInSlot(3, DissociatorBlockEntity.standardCrystal());
        advance(m, 40);
        h.assertTrue(m.stored() == 1501 && inv.getStackInSlot(1).getCount() == 2, "异值输出不应混堆");
        inv.setStackInSlot(3, ItemStack.EMPTY);
        advance(m, 40);
        h.assertTrue(m.stored() == 1401 && mana(inv.getStackInSlot(3)) == 107
                && inv.getStackInSlot(1).getCount() == 1, "只转换实际消耗的一枚余晶");
        h.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 140)
    public static void dissociatorHoppers(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, TheKerllos.DISSOCIATOR.get().defaultBlockState());
        for (Direction side : java.util.List.of(Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST)) {
            var hopperPos = pos.relative(side);
            level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState()
                    .setValue(HopperBlock.FACING, side == Direction.DOWN ? Direction.DOWN : side.getOpposite()));
            var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
            if (side != Direction.DOWN) {
                hopper.setItem(0, new ItemStack(switch (side) {
                    case UP -> Items.PISTON;
                    case EAST -> TheKerllos.SOURCE_CRYSTAL.get();
                    default -> TheKerllos.REDGLOW_MIXED_DUST.get();
                }));
            }
        }
        h.succeedWhen(() -> {
            var out = (HopperBlockEntity) level.getBlockEntity(pos.below());
            h.assertTrue(mana(out.getItem(0)) == 125, "上、左、右漏斗应自动投料并由下漏斗取出结晶");
        });
    }

    @GameTest(batch = "constructLogistics", template = "compact_arena")
    public static void dissociatorContinuousDrive(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(2,2,2));
        h.getLevel().setBlockAndUpdate(pos,TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var m = (DissociatorBlockEntity)h.getLevel().getBlockEntity(pos);
        var player = h.makeMockSurvivalPlayer();
        var menu = (io.github.andrewnovkerllos.thekerllos.block.DissociatorMenu)
                m.createMenu(1,player.getInventory(),player);
        m.inventory().setStackInSlot(0,new ItemStack(Items.PISTON,5));
        m.inventory().setStackInSlot(1,new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(),2));
        m.inventory().setStackInSlot(2,new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get(),2));
        for (int tick=1; tick<=101; tick++) {
            advance(m,1);
            h.assertTrue((menu.grinding()>0)==(tick<=100),"解离动画工作态异常 "+tick);
            h.assertTrue((menu.fusing()>0)==(tick>20 && tick<=100),"融合动画工作态异常 "+tick);
        }
        h.assertTrue(m.stored()==300 && m.inventory().getStackInSlot(3).getCount()==2,"产量与耗时保持不变");
        h.succeed();
    }

    @GameTest(template = "compact_arena")
    public static void dissociatorMenuAndDrops(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, TheKerllos.DISSOCIATOR.get().defaultBlockState());
        var m = (DissociatorBlockEntity) level.getBlockEntity(pos);
        var player = new net.minecraftforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "dissociator"));
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        var inv = player.getInventory();
        var menu = m.createMenu(1, inv, player);
        h.assertTrue(menu.slots.size() == 40 && menu.stillValid(player)
                && !menu.getSlot(3).mayPlace(DissociatorBlockEntity.standardCrystal()), "菜单槽位错误");
        inv.setItem(9, new ItemStack(Items.OBSERVER));
        inv.setItem(10, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        inv.setItem(11, new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get()));
        for (int i = 0; i < 3; i++) {
            var moved = menu.quickMoveStack(player, 4 + i);
            h.assertTrue(!moved.isEmpty() && ItemStack.isSameItemSameTags(moved, menu.getSlot(i).getItem())
                    && inv.getItem(9+i).isEmpty(), "快捷移物未进入指定槽");
        }
        advance(m, 60);
        h.assertTrue(m.stored() == 150 && mana(menu.quickMoveStack(player, 3)) == 125
                && menu.getSlot(3).getItem().isEmpty() && mana(inv.getItem(8)) == 125, "快捷取件错误");
        var material = new ItemStack(TheKerllos.DISSOCIATOR_ITEM.get());
        ManaStorage.set(ManaStorage.itemTag(material), ManaAttribute.MANA3, 9);
        m.setMaterialMana(material);
        m.inventory().setStackInSlot(0, new ItemStack(Items.PISTON));
        var drops = net.minecraft.world.level.block.Block.getDrops(m.getBlockState(), level, pos, m);
        h.assertTrue(drops.size() == 1 && drops.get(0).is(TheKerllos.DISSOCIATOR_ITEM.get())
                && mana(drops.get(0)) == 9, "机体材料魔力应保留");
        var saved = drops.get(0).getTagElement("BlockEntityTag");
        h.assertTrue(saved != null && saved.getInt("Stored") == 150 && !saved.contains("Inventory"),
                "机体只保留工作储量，库存不可重复打包");
        level.removeBlock(pos, false);
        h.assertTrue(!menu.stillValid(player), "拆机后菜单失效");
        h.succeed();
    }
}
