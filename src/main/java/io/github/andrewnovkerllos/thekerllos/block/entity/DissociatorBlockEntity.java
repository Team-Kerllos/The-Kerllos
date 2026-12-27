// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorBlock;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorMenu;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class DissociatorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int CAPACITY = 2000, COST = 100, GRIND_TIME = 20, FUSE_TIME = 40;
    public static final int FEED = 0, CRYSTAL = 1, DUST = 2, OUTPUT = 3;
    public static final int STANDARD = COST + SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB;

    // 与 JEI 共用同一份原料表，不接受其他模组添加到木板标签的含魔材料。
    public record Feed(int amount, List<Item> items) {
        Feed(int amount, Item... items) { this(amount, List.of(items)); }
    }

    public static final List<Feed> FEEDS = List.of(
            new Feed(1, Items.STICK),
            new Feed(2, Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS, Items.JUNGLE_PLANKS,
                    Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS, Items.MANGROVE_PLANKS, Items.CHERRY_PLANKS,
                    Items.BAMBOO_PLANKS, Items.CRIMSON_PLANKS, Items.WARPED_PLANKS),
            new Feed(10, Items.CRAFTING_TABLE), new Feed(15, Items.BARREL), new Feed(20, Items.CHEST),
            new Feed(5, Items.IRON_BARS), new Feed(10, Items.RAIL), new Feed(20, Items.REDSTONE_TORCH),
            new Feed(25, Items.TRIPWIRE_HOOK), new Feed(40, Items.DROPPER), new Feed(60, Items.DISPENSER),
            new Feed(80, Items.REPEATER), new Feed(100, Items.PISTON), new Feed(125, Items.STICKY_PISTON),
            new Feed(150, Items.HOPPER), new Feed(200, Items.COMPARATOR), new Feed(250, Items.OBSERVER),
            new Feed(300, Items.DAYLIGHT_DETECTOR), new Feed(350, Items.REDSTONE_LAMP), new Feed(500, Items.ANVIL));
    private static final Map<Item, Integer> VALUES = new java.util.IdentityHashMap<>();
    static {
        for (Feed feed : FEEDS) for (Item item : feed.items()) VALUES.put(item, feed.amount());
    }

    private int stored, grinding, fusing;
    private CompoundTag materialMana;
    private boolean dirtyResult = true;
    private ItemStack result = ItemStack.EMPTY;
    private final ItemStackHandler inventory = new ItemStackHandler(4) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return accepts(slot, stack); }

        @Override protected void onContentsChanged(int slot) {
            if (slot == CRYSTAL || slot == DUST) dirtyResult = true;
            if (getStackInSlot(slot).isEmpty()) {
                if (slot == FEED) grinding = 0;
                if (slot == CRYSTAL || slot == DUST) fusing = 0;
            }
            setChanged();
        }
    };
    private final ContainerData data = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) { case 0 -> stored; case 1 -> grinding; default -> fusing; };
        }
        @Override public int getCount() { return 3; }
        @Override public void set(int index, int value) {}
    };
    private final EnumMap<Direction, LazyOptional<IItemHandler>> ports = new EnumMap<>(Direction.class);
    private LazyOptional<IFluidHandler> fluid = LazyOptional.of(Drain::new);

    public DissociatorBlockEntity(BlockPos pos, BlockState state) {
        super(TheKerllos.DISSOCIATOR_BE.get(), pos, state);
    }

    public ItemStackHandler inventory() { return inventory; }
    public int stored() { return stored; }

    public static int value(ItemStack stack) {
        return stack.isEmpty() || stack.hasTag() ? 0 : VALUES.getOrDefault(stack.getItem(), 0);
    }

    public static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case FEED -> value(stack) > 0;
            case CRYSTAL -> stack.is(TheKerllos.SOURCE_CRYSTAL.get());
            case DUST -> stack.is(TheKerllos.REDGLOW_MIXED_DUST.get());
            default -> false;
        };
    }

    public static ItemStack standardCrystal() {
        return ManaConservation.applyExact(new ItemStack(TheKerllos.CONSTRUCTION_CRYSTAL.get()),
                new long[]{0, 0, STANDARD, 0});
    }

    public static ItemStack standardCore() {
        return ManaConservation.applyExact(new ItemStack(TheKerllos.CONSTRUCTION_CORE.get()),
                new long[]{0, 0, STANDARD * 4L, 0});
    }

    public static ItemStack fuse(ItemStack crystal, ItemStack dust) {
        if (!accepts(CRYSTAL, crystal) || !accepts(DUST, dust)) return ItemStack.EMPTY;
        long[] totals = new long[4];
        ManaConservation.addItemMana(totals, crystal);
        // 仅转换这枚本源结晶中实际剩余的本源，粉末附带的魔力仍按原属性继承。
        totals[2] += totals[0] + COST;
        totals[0] = 0;
        ManaConservation.addItemMana(totals, dust);
        return ManaConservation.applyExact(new ItemStack(TheKerllos.CONSTRUCTION_CRYSTAL.get()), totals);
    }

    private boolean canFuse() {
        if (stored < COST) return false;
        if (dirtyResult) {
            result = fuse(inventory.getStackInSlot(CRYSTAL), inventory.getStackInSlot(DUST));
            dirtyResult = false;
        }
        var out = inventory.getStackInSlot(OUTPUT);
        return !result.isEmpty() && (out.isEmpty() || (out.getCount() < out.getMaxStackSize()
                && ItemStack.isSameItemSameTags(result, out)));
    }

    public static void tick(Level level, BlockPos pos, BlockState state, DissociatorBlockEntity machine) {
        boolean running = machine.process();
        if (running != state.getValue(BlockStateProperties.LIT)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, running), Block.UPDATE_CLIENTS);
        }
    }

    private boolean process() {
        // 两条进度独立。输出堵塞不消耗融合原料，也不妨碍解离。
        if (canFuse()) {
            if (++fusing == FUSE_TIME) {
                dirtyResult = true;
                if (canFuse()) {
                    var out = inventory.getStackInSlot(OUTPUT);
                    inventory.setStackInSlot(OUTPUT, result.copyWithCount(out.getCount() + 1));
                    inventory.extractItem(CRYSTAL, 1, false);
                    inventory.extractItem(DUST, 1, false);
                    stored -= COST;
                }
                fusing = 0;
                setChanged();
            }
        } else if (fusing != 0) {
            fusing = 0;
            setChanged();
        }
        int gain = value(inventory.getStackInSlot(FEED));
        if (gain == 0 || stored + gain > CAPACITY) {
            if (grinding != 0) {
                grinding = 0;
                setChanged();
            }
            return false;
        }
        if (++grinding == GRIND_TIME) {
            inventory.extractItem(FEED, 1, false);
            stored += gain;
            grinding = 0;
            setChanged();
            return value(inventory.getStackInSlot(FEED)) > 0
                    && stored + gain <= CAPACITY;
        }
        return true;
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory player, Player owner) {
        return new DissociatorMenu(id, player, this, data);
    }

    public void setMaterialMana(ItemStack stack) {
        var tag = stack.getTagElement(ManaStorage.TAG_KEY);
        materialMana = tag == null ? null : tag.copy();
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Inventory", inventory.serializeNBT());
        if (stored > 0) tag.putInt("Stored", stored);
        tag.putInt("Grinding", grinding);
        tag.putInt("Fusing", fusing);
        if (materialMana != null) tag.put("MaterialMana", materialMana.copy());
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        var contents = tag.getCompound("Inventory").copy();
        contents.putInt("Size", 4);
        inventory.deserializeNBT(contents);
        dirtyResult = true;
        stored = Mth.clamp(tag.getInt("Stored"), 0, CAPACITY);
        grinding = Mth.clamp(tag.getInt("Grinding"), 0, GRIND_TIME - 1);
        fusing = Mth.clamp(tag.getInt("Fusing"), 0, FUSE_TIME - 1);
        materialMana = tag.contains("MaterialMana") ? tag.getCompound("MaterialMana").copy() : null;
    }

    // 正对面板时玩家的左手边是机器朝向的顺时针方向。
    private int port(Direction face) {
        if (face == Direction.UP) return FEED;
        if (face == Direction.DOWN) return OUTPUT;
        Direction front = getBlockState().getValue(DissociatorBlock.FACING);
        if (face == front.getClockWise()) return CRYSTAL;
        if (face == front.getCounterClockWise()) return DUST;
        return -1;
    }

    private final class Port implements IItemHandler {
        private final Direction face;
        Port(Direction face) { this.face = face; }
        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return slot == 0 ? 64 : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return !isRemoved() && slot == 0 && accepts(port(face), stack);
        }
        @Override public ItemStack getStackInSlot(int slot) {
            int index = port(face);
            return !isRemoved() && slot == 0 && index >= 0 ? inventory.getStackInSlot(index) : ItemStack.EMPTY;
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? inventory.insertItem(port(face), stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return !isRemoved() && slot == 0 && port(face) == OUTPUT && amount > 0
                    ? inventory.extractItem(OUTPUT, amount, simulate) : ItemStack.EMPTY;
        }
    }

    private final class Drain implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? CAPACITY : 0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? drain(CAPACITY, FluidAction.SIMULATE) : FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return false; }
        @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            return stack.isFluidEqual(getFluidInTank(0)) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            int take = Math.min(stored, amount);
            if (take <= 0 || isRemoved()) return FluidStack.EMPTY;
            if (action.execute()) {
                stored -= take;
                setChanged();
            }
            return new FluidStack(ManaFluids.CONSTRUCT.source.get(), take);
        }
    }

    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction face) {
        if (!isRemoved() && cap == ForgeCapabilities.ITEM_HANDLER && face != null && port(face) >= 0) {
            return ports.computeIfAbsent(face, side -> LazyOptional.of(() -> new Port(side))).cast();
        }
        if (!isRemoved() && cap == ForgeCapabilities.FLUID_HANDLER) return fluid.cast();
        return super.getCapability(cap, face);
    }

    @Override public void invalidateCaps() {
        super.invalidateCaps();
        ports.values().forEach(LazyOptional::invalidate);
        ports.clear();
        fluid.invalidate();
    }

    @Override public void reviveCaps() {
        super.reviveCaps();
        fluid = LazyOptional.of(Drain::new);
    }
}
