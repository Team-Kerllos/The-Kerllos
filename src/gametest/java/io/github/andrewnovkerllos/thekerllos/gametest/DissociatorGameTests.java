// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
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
                    ? DissociatorBlockEntity.standardCrystal() : new ItemStack(items[i]));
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

    @GameTest(template = "tiny")
    public static void constructionRecipes(GameTestHelper h) {
        var d = Items.DIORITE;
        var i = Items.IRON_INGOT;
        var c = Items.COPPER_INGOT;
        var blanks = craft(h, d,i,d,c,d,c,d,i,d);
        h.assertTrue(blanks.is(TheKerllos.DIORITE_ALLOY_BLANK.get()) && blanks.getCount() == 4, "粗胚产量应为四");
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
        h.assertTrue(!inv.isItemValid(0, chest) && DissociatorBlockEntity.FEEDS.size() == 20, "白名单保护");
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
