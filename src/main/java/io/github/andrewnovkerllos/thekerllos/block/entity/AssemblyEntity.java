// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyMenu;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe;
import io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public final class AssemblyEntity extends BlockEntity implements MenuProvider {
    private static final class Layout {
        static final List<BlockPos> CORES = ConstructAssemblyArray.parts().stream()
                .filter(p -> p.state().is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE.get()))
                .map(ConstructAssemblyArray.Part::offset).toList();
    }
    private AssemblyRecipe recipe;
    private int emptyCorner = -1;
    private int elapsed;
    private ItemStack[] snapshot;
    public AssemblyRecipe recipe() { return recipe; }
    public int emptyCorner() { return emptyCorner; }
    public final boolean table;
    public final SimpleContainer items;
    private ItemStack result = ItemStack.EMPTY;
    private boolean formed;
    private CompoundTag materialMana = new CompoundTag();

    public void setMaterialMana(net.minecraft.world.item.ItemStack stack) {
        materialMana = io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.peekItemTag(stack).copy();
        setChanged();
    }

    private long start = -1;
    // 仅客户端记录本次成功出货的时刻，不存档，也不随取件清空。
    private long completionTime = -1;
    public long completionTime() { return completionTime; }
    private boolean loading;

    public AssemblyEntity(BlockPos pos, BlockState state) {
        super(TheKerllos.ASSEMBLY_BE.get(), pos, state);
        table = state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get());
        items = new SimpleContainer(table ? 9 : 1);
        items.addListener(c -> {
            if (loading || level == null || level.isClientSide) return;
            setChanged();
            if (!table) sync();
        });
    }

    public boolean formed() { return formed; }
    public boolean running() { return recipe != null; }
    public long startTime() { return start; }
    public ItemStack result() { return result; }

    public AssemblyEntity stand(int index) {
        BlockPos pos = worldPosition.offset(ConstructAssemblyArray.STANDS.get(index));
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AssemblyEntity tile
                && !tile.table ? tile : null;
    }

    private boolean locked() {
        for (var offset : ConstructAssemblyArray.STANDS) {
            BlockPos pos = worldPosition.subtract(offset);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AssemblyEntity tile
                    && tile.table && tile.running()) return true;
        }
        return false;
    }

    public void exchange(Player player) {
        if (table || level == null || level.isClientSide || locked()) return;
        ItemStack held = player.getMainHandItem();
        ItemStack old = items.getItem(0);
        if (held.isEmpty() || player.isShiftKeyDown()) {
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(items.removeItem(0, old.getCount()));
            return;
        }
        if (!old.isEmpty() && !ItemStack.isSameItemSameTags(old, held)) return;
        int count = Math.min(held.getCount(), Math.min(64, held.getMaxStackSize()) - old.getCount());
        if (count <= 0) return;
        ItemStack next = held.copyWithCount(old.getCount() + count);
        if (!player.getAbilities().instabuild) held.shrink(count);
        items.setItem(0, next);
    }

    public void collect(Player player) {
        if (level == null || level.isClientSide || result.isEmpty()) return;
        var taken = result;
        result = ItemStack.EMPTY;
        sync();
        player.getInventory().placeItemBackInInventory(taken);
    }

    public boolean checkStructure() {
        boolean valid = table && level != null && ConstructAssemblyArray.formed(level, worldPosition);
        if (formed != valid || (!valid && running())) {
            formed = valid;
            if (!valid) cancel();
            sync();
        }
        return valid;
    }

    private CoreEntity core(BlockPos offset) {
        var p = worldPosition.offset(offset);
        return level.hasChunkAt(p) && level.getBlockEntity(p) instanceof CoreEntity core ? core : null;
    }

    private CoreEntity[] cores() {
        if (Layout.CORES.size()!=8) return null;
        var group = new CoreEntity[8];
        for (int i=0; i<8; i++) {
            group[i] = core(Layout.CORES.get(i));
            if (group[i]==null) return null;
        }
        return group;
    }

    private ItemStack input(int index) {
        return index<9 ? items.getItem(index) : stand(index-9).items.getItem(0);
    }

    // 启动前总量已经校验。只给缺额核心补足本单用量，所有余额仍保存在八座核心内。
    private void reserve(CoreEntity[] group, int share) {
        for (var target : group) {
            for (var donor : group) {
                int need = share-target.amount();
                if (need<=0) break;
                int give = Math.min(need,donor.amount()-share);
                if (give>0) target.fill(donor.drain(give,FluidAction.EXECUTE),FluidAction.EXECUTE);
            }
        }
        for (var c : group) c.reserve(worldPosition,share);
    }

    public void cancel() {
        if (!running()) return;
        for (var offset : Layout.CORES) {
            var c = core(offset);
            if (c!=null) c.release(worldPosition);
        }
        recipe = null;
        emptyCorner = -1;
        start = -1;
        elapsed = 0;
        snapshot = null;
    }

    private void fail(Player player, String text) {
        player.displayClientMessage(Component.literal(text),true);
    }

    public void activate(Player player) {
        if (!table || level == null || level.isClientSide || running() || !result.isEmpty()
                || !player.mayBuild() || !level.mayInteract(player,worldPosition)) return;
        var staff = player.getMainHandItem();
        if (!(staff.getItem() instanceof GravityStaffItem) || GravityStaffItem.modelForm(staff)!=0.75F) {
            fail(player,"需要衍构形态的引力法杖");
            return;
        }
        if (!checkStructure()) {
            fail(player,"衍构装配阵尚未成型");
            return;
        }
        var plan = AssemblyRecipe.PEDESTAL.match(this);
        if (plan==null) plan = AssemblyRecipe.THREE_PHASE.match(this);
        if (plan==null) {
            fail(player,"请检查材料与魔力上限，三相蚀刻台须完整留空一角");
            return;
        }
        var group = cores();
        if (group==null) return;
        int total = 0;
        for (var c : group) {
            if (c.reserved()>0) {
                fail(player,"装配核心正在使用中");
                return;
            }
            total += c.amount();
        }
        if (total<plan.recipe().cost) {
            fail(player,"装配核心还需 "+(plan.recipe().cost-total)+" 点衍构魔力");
            return;
        }
        if (!GravityStaffItem.payConstruction(staff,AssemblyRecipe.STAFF_COST)) {
            fail(player,"引力法杖需要 5 点衍构魔力");
            return;
        }
        player.getInventory().setChanged();
        recipe = plan.recipe();
        emptyCorner = plan.corner();
        reserve(group,recipe.cost/8);
        snapshot = new ItemStack[21];
        for (int i=0; i<21; i++) snapshot[i] = input(i).copy();
        start = level.getGameTime();
        elapsed = 0;
        sync();
        level.playSound(null,worldPosition,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.7F,1.3F);
    }

    private ItemStack finish() {
        var plan = recipe.match(this);
        if (plan==null || plan.corner()!=emptyCorner || snapshot==null) return ItemStack.EMPTY;
        for (int i=0; i<21; i++) if (!ItemStack.matches(snapshot[i],input(i))) return ItemStack.EMPTY;
        var group = cores();
        int fee = recipe.cost/8;
        if (group==null) return ItemStack.EMPTY;
        for (var c : group) if (!c.holds(worldPosition,fee)) return ItemStack.EMPTY;
        for (var c : group) {
            c.release(worldPosition);
            c.drain(fee,FluidAction.EXECUTE);
        }
        for (int i=0; i<9; i++) if (!items.getItem(i).isEmpty()) items.removeItem(i,1);
        for (int i=0; i<12; i++) if (plan.take()[i]>0) stand(i).items.removeItem(0,plan.take()[i]);
        return plan.output();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, AssemblyEntity tile) {
        if (level.isClientSide) {
            if (tile.formed && (!tile.running() || tile.start>=0))
                io.github.andrewnovkerllos.thekerllos.client.AssemblyEffects.tick(tile);
            return;
        }
        if (!tile.running()) {
            if ((level.getGameTime()+pos.asLong())%20==0) tile.checkStructure();
            return;
        }
        if (!level.hasChunksAt(pos.offset(-7,-2,-7),pos.offset(7,10,7))) {
            if (tile.formed) {
                tile.formed = false;
                tile.start = -1;
                tile.sync();
            }
            return;
        }
        if (!tile.formed) tile.start = level.getGameTime()-tile.elapsed;
        if (!tile.checkStructure()) return;
        if (++tile.elapsed < tile.recipe.duration) {
            if (tile.elapsed%20==0) level.blockEntityChanged(pos);
            return;
        }
        tile.result = tile.finish();
        tile.cancel();
        tile.sync();
        if (!tile.result.isEmpty())
            level.playSound(null,pos,SoundEvents.BEACON_POWER_SELECT,SoundSource.BLOCKS,.8F,1.5F);
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AssemblyMenu(id, inventory, this);
    }

    private void sync() {
        setChanged();
        if (level instanceof ServerLevel server && !isRemoved()) {
            var packet = getUpdatePacket();
            for (var player : server.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false)) {
                player.connection.send(packet);
            }
        }
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public CompoundTag getUpdateTag() {
        var tag = new CompoundTag();
        tag.putBoolean("Formed", formed);
        tag.putLong("Start", start);
        tag.putString("Recipe",running() ? recipe.name() : "");
        tag.putInt("EmptyCorner",emptyCorner);
        tag.put("Display", (table ? result : items.getItem(0)).save(new CompoundTag()));
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag) {
        formed = tag.getBoolean("Formed");
        start = tag.getLong("Start");
        readJob(tag);
        var shown = ItemStack.of(tag.getCompound("Display"));
        if (table) result = shown;
        else items.setItem(0, shown);
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() == null) return;
        boolean wasRunning = running();
        handleUpdateTag(packet.getTag());
        if (wasRunning && !running() && formed && !result.isEmpty() && level != null) {
            completionTime = level.getGameTime();
        }
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!materialMana.isEmpty()) tag.put("MaterialMana", materialMana.copy());
        tag.put("Result", result.save(new CompoundTag()));
        if (running() && snapshot!=null) {
            tag.putString("Recipe",recipe.name());
            tag.putInt("EmptyCorner",emptyCorner);
            tag.putInt("Elapsed",elapsed);
            for (int i=0; i<21; i++) tag.put("Input"+i,snapshot[i].save(new CompoundTag()));
        }
        for (int i = 0; i < items.getContainerSize(); i++) {
            tag.put("Slot" + i, items.getItem(i).save(new CompoundTag()));
        }
    }

    private void readJob(CompoundTag tag) {
        recipe = null;
        if (table && tag.contains("Recipe")) {
            for (var value : AssemblyRecipe.values()) if (value.name().equals(tag.getString("Recipe"))) recipe = value;
        }
        emptyCorner = running() ? tag.getInt("EmptyCorner") : -1;
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        materialMana = tag.getCompound("MaterialMana").copy();
        start = -1;
        formed = false;
        result = ItemStack.of(tag.getCompound("Result"));
        readJob(tag);
        snapshot = null;
        if (running() && result.isEmpty()) {
            elapsed = Math.max(0,Math.min(recipe.duration-1,tag.getInt("Elapsed")));
            snapshot = new ItemStack[21];
            for (int i=0; i<21; i++) snapshot[i] = ItemStack.of(tag.getCompound("Input"+i));
        } else recipe = null;
        loading = true;
        try {
            for (int i = 0; i < items.getContainerSize(); i++) {
                items.setItem(i, ItemStack.of(tag.getCompound("Slot" + i)));
            }
        } finally {
            loading = false;
        }
    }
}
