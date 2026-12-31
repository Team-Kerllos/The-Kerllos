// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingData;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingTargets;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.CreativeGravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 三相与四相蚀刻台方块。
 *
 * <p>本类不引用任何 LDLib2 类型：GUI 在 {@link EtchingTableGuiBridge} 中构建，
 * 仅在实例装有 ldlib2 时经由 {@link #use} 触发。</p>
 */
public class EtchingTableBlock extends BaseEntityBlock {
    /** 引力法杖绑定外部魔力储罐的最大有效距离（格）。 */
    public static final int MAX_TANK_LINK_RANGE = 16;

    // 两款共用底座、柱脚、柱帽和台面；三相蚀刻台西侧柱身留空，四相蚀刻台四柱齐全。中央光球没有碰撞。
    private static final VoxelShape SHAPE_THREE_PHASE = Shapes.or(
            box(4, 0, 4, 12, 3, 12), box(4, 10, 4, 12, 11, 12), box(1, 11, 1, 15, 13, 15),
            cross(0, 3), cross(9, 11),
            box(6, 3, 2, 10, 9, 4), box(6, 3, 12, 10, 9, 14),
            box(12, 3, 6, 14, 9, 10));
    private static final VoxelShape SHAPE_FOUR_PHASE = Shapes.or(
            SHAPE_THREE_PHASE, box(2, 3, 6, 4, 9, 10));

    private static VoxelShape cross(int bottom, int top) {
        return Shapes.or(box(5, bottom, 1, 11, top, 4), box(5, bottom, 12, 11, top, 15),
                box(1, bottom, 5, 4, top, 11), box(12, bottom, 5, 15, top, 11));
    }

    public EtchingTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.is(TheKerllos.FOUR_PHASE_ETCHING_TABLE.get()) ? SHAPE_FOUR_PHASE : SHAPE_THREE_PHASE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        // 潜行主手持引力法杖时交由法杖处理外部储罐绑定/解绑，不打开 GUI。
        if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown()
                && player.getMainHandItem().is(TheKerllos.GRAVITY_STAFF.get())) {
            return InteractionResult.PASS;
        }
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer) || TableEntity.at(level, pos) == null) {
            return InteractionResult.PASS;
        }
        EtchingTableGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())
                && level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof TableEntity table) {
            EtchingCrystalLinkManager.reconcileTable(serverLevel, pos, table);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        List<BlockPos> freedCrystals = List.of();
        if (!state.is(newState.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof TableEntity table) {
            final ItemStackHandler items = table.getItems();
            for (int i = 0; i < items.getSlots(); i++) {
                final ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    items.setStackInSlot(i, ItemStack.EMPTY);
                    spawnUnconditionalDrop(level, pos, stack);
                }
            }
            table.unbindTank();
            freedCrystals = table.getLinkedCrystalsSnapshot();
            table.applyLinkedCrystals(List.of());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!freedCrystals.isEmpty() && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.releaseCrystalsAfterTableRemoval(serverLevel, pos, freedCrystals);
        }
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TableEntity table) {
            table.materialMana = ManaStorage.peekItemTag(stack).copy();
            table.setChanged();
        }
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        final List<ItemStack> drops = super.getDrops(state, params);
        final BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof TableEntity table) {
            // 拆台解除全部聚魔水晶链接后，仅保留基础容量 2000（单侧 1000）以内的余额；超额储魔直接消失，空台不写冗余 NBT。
            final int retained = Math.min(table.getTotalMana(), TableEntity.DEFAULT_MANA_CAPACITY * 2);
            final ManaAttribute attr = table.getStoredAttribute();
            if (retained > 0 && attr != null) {
                final int left = Math.min(retained, TableEntity.DEFAULT_MANA_CAPACITY);
                final int right = retained - left;
                for (final ItemStack drop : drops) {
                    if (drop.is(asItem())) {
                        final CompoundTag beTag = drop.getOrCreateTagElement("BlockEntityTag");
                        beTag.putInt("LeftMana", left);
                        beTag.putInt("RightMana", right);
                        beTag.putString("ManaType", attr.id());
                    }
                }
            }
        }
        return drops;
    }

    public static void spawnUnconditionalDrop(Level level, BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        final ItemEntity entity = new ItemEntity(
                level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack.copy());
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TableEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return createTickerHelper(type, TheKerllos.ETCHING_TABLE_BE.get(),
                level.isClientSide ? TableEntity::clientTick : TableEntity::serverTick);
    }

    /** 判断给定位置的方块实体是否为可供蚀刻台绑定的外部魔力储罐。 */
    public static boolean isBindableManaTank(final Level level, final BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) {
            return false;
        }
        final BlockEntity be = level.getBlockEntity(pos);
        return be instanceof VoidManaTankBlockEntity
                || be instanceof SourceEnrichmentBasinBlockEntity
                || be instanceof ConstructionTankBlock.Tank
                || be instanceof ConstructAssemblyCoreBlock.CoreEntity;
    }

    /** 三相与四相蚀刻台的 GUI 差分配置：两款均使用双无色魔力槽。 */
    public enum Variant {
        THREE_PHASE("three_phase", false),
        FOUR_PHASE("four_phase", true);

        public final String key;
        public final boolean fourPhase;

        Variant(String key, boolean fourPhase) {
            this.key = key;
            this.fourPhase = fourPhase;
        }

        public String titleTranslationKey() {
            return fourPhase
                    ? "gui.thekerllos.four_phase_etching_table"
                    : "gui.thekerllos.three_phase_etching_table";
        }

        public static Variant of(BlockState state) {
            if (state.is(TheKerllos.FOUR_PHASE_ETCHING_TABLE.get())) {
                return FOUR_PHASE;
            }
            return THREE_PHASE;
        }
    }

    /**
     * 蚀刻台方块实体：维护 3 槽物品栏（左能源/代价、中蚀刻对象、右辅料）、
     * 4×4 临时选路位掩码、左右两道无色魔力槽及外部绑定储罐坐标。
     */
    public static final class TableEntity extends BlockEntity {
        public static final int SLOT_LEFT = 0;
        public static final int SLOT_TARGET = 1;
        public static final int SLOT_AUXILIARY = 2;
        public static final int SLOT_COUNT = 3;
        public static final int BUTTON_COUNT = 16;
        public static final int BUTTON_MASK_ALL = (1 << BUTTON_COUNT) - 1;
        public static final int DEFAULT_MANA_CAPACITY = 1000;
        public static final int TANK_TRANSFER_INTERVAL = 20;
        public static final int EVENT_IMPORT_BOOST = 1;
        public static final int EVENT_REFRESH_PULSE = 2;
        public static final int EVENT_CONFIRM_CONVERGE = 3;

        private static final String TAG_ITEMS = "Items";
        private static final String TAG_BUTTON_MASK = "ButtonMask";
        private static final String TAG_LEFT_MANA = "LeftMana";
        private static final String TAG_RIGHT_MANA = "RightMana";
        private static final String TAG_MANA_CAPACITY = "ManaCapacity";
        private static final String TAG_BOUND_TANK = "BoundTank";
        private static final String TAG_MANA_TYPE = "ManaType";
        private static final String TAG_LINKED_CRYSTALS = "LinkedCrystals";

        private boolean suppressingSlotCallback;

        private final ItemStackHandler items = new ItemStackHandler(SLOT_COUNT) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                if (slot == SLOT_TARGET) {
                    return EtchingTargets.isEtchable(stack);
                }
                if (slot == SLOT_LEFT) {
                    return stack.is(TheKerllos.DISORDER_CRYSTAL.get()) || isLeftSlotFuel(stack);
                }
                return true;
            }

            @Override
            public int getSlotLimit(int slot) {
                return slot == SLOT_TARGET ? 1 : super.getSlotLimit(slot);
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                if (suppressingSlotCallback) {
                    return;
                }
                if (slot == SLOT_TARGET) {
                    onTargetSlotChanged();
                } else if (slot == SLOT_LEFT && level != null && !level.isClientSide) {
                    tickLeftSlotFuel();
                }
            }
        };
        /** 对外自动化包装：仅允许向左侧能源/代价槽输入，禁止漏斗等外部设备抽走中槽武器或任意槽位。 */
        private final IItemHandler automationHandler = new IItemHandler() {
            @Override
            public int getSlots() {
                return 1;
            }

            @Override
            public @NotNull ItemStack getStackInSlot(int slot) {
                return slot == 0 ? items.getStackInSlot(SLOT_LEFT) : ItemStack.EMPTY;
            }

            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return slot == 0 ? items.insertItem(SLOT_LEFT, stack, simulate) : stack;
            }

            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return slot == 0 ? items.getSlotLimit(SLOT_LEFT) : 0;
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slot == 0 && items.isItemValid(SLOT_LEFT, stack);
            }
        };
        private LazyOptional<IItemHandler> itemHandlerCap = LazyOptional.of(() -> automationHandler);

        private int buttonMask;
        private long revision;

        /** 每次打开菜单单独创建。换武器、刷新和结算都会使其他菜单的选择失效。 */
        public final class Draft {
            private long seen = revision;
            private int selection;

            public int mask() {
                if (seen != revision) {
                    selection = 0;
                    seen = revision;
                }
                return selection;
            }

            public boolean toggle(int index) {
                if (seen != revision || index < 0 || index >= EtchingData.BOARD_SIZE
                        || !EtchingData.hasRemainingOpportunities(getTargetStack())
                        || EtchingData.peekBoardIds(getTargetStack())[index].isEmpty()
                        || !EtchingData.canToggle(selection, index)) return false;
                selection ^= 1 << index;
                return true;
            }

            public boolean confirm(Player actor) {
                return seen == revision && tryConfirmEtching(actor, selection);
            }

            public boolean refresh(Player actor) {
                return seen == revision && tryRefreshBoard(actor);
            }
        }
        private int leftMana;
        private int rightMana;
        private CompoundTag materialMana = new CompoundTag();
        private int manaCapacity = DEFAULT_MANA_CAPACITY;
        @Nullable
        private ManaAttribute storedAttribute;
        @Nullable
        private BlockPos boundTankPos;
        private final List<BlockPos> linkedCrystals = new ArrayList<>();
        private boolean pendingLoadReconcile;
        private long clientBeamBoostUntil = Long.MIN_VALUE;

        public TableEntity(BlockPos pos, BlockState state) {
            super(TheKerllos.ETCHING_TABLE_BE.get(), pos, state);
        }

        public List<BlockPos> getLinkedCrystalsSnapshot() {
            return Collections.unmodifiableList(new ArrayList<>(linkedCrystals));
        }

        public int getLinkedCrystalCount() {
            return linkedCrystals.size();
        }

        public boolean hasLinkedCrystal(final BlockPos crystalPos) {
            return linkedCrystals.contains(crystalPos);
        }

        public boolean hasLinkedCrystalInColumn(final int x, final int z) {
            for (final BlockPos p : linkedCrystals) {
                if (p.getX() == x && p.getZ() == z) {
                    return true;
                }
            }
            return false;
        }

        /** 由链接管理器统一更新已绑定的聚魔水晶集合，同步重算容量并在缩容时静默截断超额储魔。 */
        public void applyLinkedCrystals(final List<BlockPos> nextCrystals) {
            final int newSideCap = EtchingCrystalLinkManager.sideCapacityForCount(nextCrystals.size());
            final boolean listChanged = !linkedCrystals.equals(nextCrystals);
            final boolean capChanged = newSideCap != manaCapacity;
            if (!listChanged && !capChanged) {
                return;
            }
            linkedCrystals.clear();
            for (final BlockPos p : nextCrystals) {
                linkedCrystals.add(p.immutable());
            }
            manaCapacity = newSideCap;
            final int totalBefore = getTotalMana();
            final int totalAfter = Math.min(totalBefore, manaCapacity * 2);
            if (totalAfter < totalBefore || leftMana > manaCapacity || rightMana > manaCapacity) {
                leftMana = Math.min(totalAfter, manaCapacity);
                rightMana = Math.max(0, totalAfter - leftMana);
                if (getTotalMana() <= 0) {
                    storedAttribute = null;
                }
            }
            setChanged();
            sendUpdate();
        }

        public boolean isClientBeamBoosting(final long gameTime) {
            return gameTime <= clientBeamBoostUntil;
        }

        @Override
        public boolean triggerEvent(final int id, final int type) {
            if (id == EVENT_IMPORT_BOOST) {
                if (level != null && level.isClientSide) {
                    clientBeamBoostUntil = level.getGameTime() + 20L;
                }
                return true;
            }
            if (id == EVENT_REFRESH_PULSE || id == EVENT_CONFIRM_CONVERGE) {
                if (level != null && level.isClientSide) {
                    final boolean converge = id == EVENT_CONFIRM_CONVERGE;
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            io.github.andrewnovkerllos.thekerllos.client.EtchingCrystalBeams.triggerPulse(
                                    level, worldPosition, this, converge));
                }
                return true;
            }
            return super.triggerEvent(id, type);
        }

        @Nullable
        public static TableEntity at(Level level, BlockPos pos) {
            return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TableEntity table ? table : null;
        }

        /** 判断物品是否可放入左槽作为魔力供能物（通用本源供能物或携带显式魔力的非武器/非法杖/非可复用衍构容器物品）。 */
        public static boolean isLeftSlotFuel(final ItemStack stack) {
            if (stack.isEmpty() || EtchingTargets.isEtchable(stack)
                    || stack.getItem() instanceof GravityStaffItem
                    || stack.getItem() instanceof CreativeGravityStaffItem
                    || stack.is(TheKerllos.CONSTRUCTION_TANK_ITEM.get())
                    || stack.is(TheKerllos.CONSTRUCTION_CELL.get())) {
                return false;
            }
            if (SourceCarrier.isSourceEnergyProvider(stack)) {
                return true;
            }
            return ManaStorage.total(ManaStorage.peekItemTag(stack)) > 0L;
        }

        /** 判断本蚀刻台是否允许承载指定属性的魔力（三相允许本源/虚无/衍构，四相允许全部四系）。 */
        public boolean isAttributeAllowed(final ManaAttribute attribute) {
            return variant().fourPhase || attribute != ManaAttribute.MANA4;
        }

        @Nullable
        public ManaAttribute getStoredAttribute() {
            return getTotalMana() > 0 ? storedAttribute : null;
        }

        /**
         * 校验并向蚀刻台注入指定属性的魔力。
         *
         * <p>每个三相/四相蚀刻台同时仅能含有三/四种魔力中的一种；
         * 若接入不被允许的属性，或在台内尚存魔力时强行接入其他种类魔力，则拒绝输入！</p>
         *
         * @return 实际充入量；拒绝输入返回 {@code -1}
         */
        public int injectMana(final ManaAttribute incoming, final int amount) {
            if (amount <= 0) {
                return 0;
            }
            if (!isAttributeAllowed(incoming)
                    || (getTotalMana() > 0 && storedAttribute != null && storedAttribute != incoming)) {
                return -1;
            }
            final int added = addTableManaQuiet(amount);
            if (added > 0) {
                storedAttribute = incoming;
                setChanged();
                sendUpdate();
                if (level != null && !level.isClientSide && !linkedCrystals.isEmpty()) {
                    level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_IMPORT_BOOST, 0);
                }
            }
            return added;
        }

        public Variant variant() {
            return Variant.of(getBlockState());
        }

        public ItemStackHandler getItems() {
            return items;
        }

        public ItemStack getTargetStack() {
            return items.getStackInSlot(SLOT_TARGET);
        }

        public int getLeftCrystalCount() {
            final ItemStack left = items.getStackInSlot(SLOT_LEFT);
            return left.is(TheKerllos.DISORDER_CRYSTAL.get()) ? left.getCount() : 0;
        }

        public int getButtonMask() {
            return buttonMask;
        }

        public boolean isButtonPressed(int index) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return false;
            }
            return (buttonMask & (1 << index)) != 0;
        }

        public void setButtonPressed(int index, boolean pressed) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return;
            }
            final int bit = 1 << index;
            final int next = pressed ? (buttonMask | bit) : (buttonMask & ~bit);
            setButtonMask(next);
        }

        public boolean toggleButton(int index) {
            if (index < 0 || index >= BUTTON_COUNT) {
                return false;
            }
            final int next = buttonMask ^ (1 << index);
            setButtonMask(next);
            return (next & (1 << index)) != 0;
        }

        /**
         * 服务端按蚀刻连通规则切换 4×4 按钮选路（2~4 格四邻域连通，撤销不得断连）。
         *
         * @return true 表示成功切换，false 表示不符合连通/上限/对象条件
         */
        public boolean tryToggleEtchingSlot(int index) {
            final ItemStack target = getTargetStack();
            if (!EtchingData.hasRemainingOpportunities(target)) {
                return false;
            }
            if (level != null && !level.isClientSide && !EtchingData.hasBoard(target)) {
                EtchingData.ensureBoard(target, level.random);
                setChanged();
            }
            if (!EtchingData.hasBoard(target) || !EtchingData.canToggle(buttonMask, index)
                    || EtchingData.peekBoardIds(target)[index].isEmpty()) {
                return false;
            }
            toggleButton(index);
            return true;
        }

        /** 原子化校验并刷新 4×4 待选刻印（消耗无序结晶与台内魔力）。 */
        public boolean tryRefreshBoard(@Nullable Player actor) {
            if (level == null || level.isClientSide) {
                return false;
            }
            final ItemStack target = getTargetStack();
            if (!EtchingData.hasRemainingOpportunities(target)) {
                playFailSound(actor);
                return false;
            }
            if (getLeftCrystalCount() < EtchingData.REFRESH_CRYSTAL_COST
                    || getTotalMana() < EtchingData.REFRESH_MANA_COST) {
                playFailSound(actor);
                return false;
            }
            if (!EtchingData.refreshBoard(target, level.random)) {
                playFailSound(actor);
                return false;
            }
            revision++;
            consumeLeftCrystal(EtchingData.REFRESH_CRYSTAL_COST);
            consumeTableMana(EtchingData.REFRESH_MANA_COST);
            setButtonMask(0);
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.BLOCKS, 0.7F, 1.15F);
            if (!linkedCrystals.isEmpty()) {
                level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_REFRESH_PULSE, 0);
            }
            return true;
        }

        /** 原子化校验并确认蚀刻（选格越少代价越高：2 格最贵、4 格最省）。 */
        public boolean tryConfirmEtching(@Nullable Player actor) {
            return tryConfirmEtching(actor, buttonMask);
        }

        private boolean tryConfirmEtching(@Nullable Player actor, int selection) {
            if (level == null || level.isClientSide) {
                return false;
            }
            final ItemStack target = getTargetStack();
            if (!EtchingData.hasRemainingOpportunities(target) || !EtchingData.isSelectionValid(selection)) {
                playFailSound(actor);
                return false;
            }
            var quote = EtchingData.quote(EtchingData.peekBoardIds(target), selection);
            if (quote == null || getLeftCrystalCount() < quote.crystals() || getTotalMana() < quote.total()) {
                playFailSound(actor);
                return false;
            }
            if (!EtchingData.applySelection(target, selection, level.random)) {
                playFailSound(actor);
                return false;
            }
            revision++;
            consumeLeftCrystal(quote.crystals());
            consumeTableMana(quote.total());
            setButtonMask(0);
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.BLOCKS, 0.85F, 1.05F);
            if (!linkedCrystals.isEmpty()) {
                level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_CONFIRM_CONVERGE, 0);
            }
            return true;
        }

        private void playFailSound(@Nullable Player actor) {
            if (level == null || level.isClientSide) {
                return;
            }
            final BlockPos p = actor != null ? actor.blockPosition() : worldPosition;
            level.playSound(null, p, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.5F, 0.7F);
        }

        private void consumeLeftCrystal(int count) {
            if (count <= 0) {
                return;
            }
            final ItemStack left = items.getStackInSlot(SLOT_LEFT);
            if (left.is(TheKerllos.DISORDER_CRYSTAL.get())) {
                left.shrink(count);
                items.setStackInSlot(SLOT_LEFT, left.isEmpty() ? ItemStack.EMPTY : left);
            }
        }

        public void setButtonMask(int mask) {
            final int clamped = mask & BUTTON_MASK_ALL;
            if (clamped == buttonMask) {
                return;
            }
            buttonMask = clamped;
            setChanged();
            sendUpdate();
        }

        public int getLeftMana() {
            return leftMana;
        }

        public int getRightMana() {
            return rightMana;
        }

        public int getManaCapacity() {
            return manaCapacity;
        }

        public int getTotalMana() {
            return leftMana + rightMana;
        }

        public int getTotalCapacity() {
            return manaCapacity * 2;
        }

        public int getFreeManaCapacity() {
            return Math.max(0, getTotalCapacity() - getTotalMana());
        }

        /** 向双无色魔力槽充入魔力（优先填左槽，余量填右槽），返回实际充入量。 */
        public int addTableMana(int amount) {
            final int added = addTableManaQuiet(amount);
            if (added > 0) {
                setChanged();
                sendUpdate();
            }
            return added;
        }

        private int addTableManaQuiet(int amount) {
            if (amount <= 0) {
                return 0;
            }
            int remaining = amount;
            final int leftSpace = Math.max(0, manaCapacity - leftMana);
            final int addLeft = Math.min(leftSpace, remaining);
            remaining -= addLeft;
            final int rightSpace = Math.max(0, manaCapacity - rightMana);
            final int addRight = Math.min(rightSpace, remaining);
            final int added = addLeft + addRight;
            if (added > 0) {
                leftMana += addLeft;
                rightMana += addRight;
            }
            return added;
        }

        /** 从双无色魔力槽均摊扣除魔力（不足部分由另一槽补齐）。 */
        public boolean consumeTableMana(int amount) {
            if (amount <= 0) {
                return true;
            }
            if (getTotalMana() < amount) {
                return false;
            }
            int half = amount / 2;
            int takeLeft = Math.min(leftMana, half);
            int takeRight = Math.min(rightMana, amount - takeLeft);
            int deficit = amount - takeLeft - takeRight;
            if (deficit > 0) {
                final int extraLeft = Math.min(leftMana - takeLeft, deficit);
                takeLeft += extraLeft;
                deficit -= extraLeft;
            }
            if (deficit > 0) {
                final int extraRight = Math.min(rightMana - takeRight, deficit);
                takeRight += extraRight;
            }
            leftMana -= takeLeft;
            rightMana -= takeRight;
            if (getTotalMana() <= 0) {
                storedAttribute = null;
            }
            setChanged();
            sendUpdate();
            return true;
        }

        public void setLeftMana(int amount) {
            final int clamped = clampMana(amount, manaCapacity);
            if (clamped == leftMana) {
                return;
            }
            leftMana = clamped;
            if (getTotalMana() <= 0) {
                storedAttribute = null;
            }
            setChanged();
            sendUpdate();
        }

        public void setRightMana(int amount) {
            final int clamped = clampMana(amount, manaCapacity);
            if (clamped == rightMana) {
                return;
            }
            rightMana = clamped;
            if (getTotalMana() <= 0) {
                storedAttribute = null;
            }
            setChanged();
            sendUpdate();
        }

        public void setManaCapacity(int capacity) {
            final int clamped = Math.max(1, capacity);
            if (clamped == manaCapacity) {
                return;
            }
            manaCapacity = clamped;
            leftMana = clampMana(leftMana, manaCapacity);
            rightMana = clampMana(rightMana, manaCapacity);
            setChanged();
            sendUpdate();
        }

        @Nullable
        public BlockPos getBoundTank() {
            return boundTankPos;
        }

        public boolean hasBoundTank() {
            return boundTankPos != null;
        }

        public void bindTank(final BlockPos tankPos) {
            final BlockPos immutable = tankPos.immutable();
            final boolean changed = !immutable.equals(boundTankPos);
            boundTankPos = immutable;
            if (changed) {
                setChanged();
                sendUpdate();
            }
            if (level != null && !level.isClientSide) {
                tickBoundTankTransfer();
            }
        }

        public void unbindTank() {
            if (boundTankPos == null) {
                return;
            }
            boundTankPos = null;
            setChanged();
            sendUpdate();
        }

        private void onTargetSlotChanged() {
            revision++;
            if (buttonMask != 0) {
                setButtonMask(0);
            }
            if (level != null && !level.isClientSide) {
                final ItemStack target = getTargetStack();
                if (EtchingData.hasRemainingOpportunities(target) && !EtchingData.hasBoard(target)) {
                    EtchingData.ensureBoard(target, level.random);
                    setChanged();
                }
            }
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state, TableEntity table) {
            if (level.isClientSide) {
                return;
            }
            if (table.pendingLoadReconcile && level instanceof ServerLevel serverLevel) {
                table.pendingLoadReconcile = false;
                EtchingCrystalLinkManager.reconcileTable(serverLevel, pos, table);
                // 重新放置带 BlockEntityTag 的含魔蚀刻台时，即使水晶列表未变动也须同步储魔与属性色到客户端。
                table.sendUpdate();
            }
            table.tickLeftSlotFuel();
            if (level.getGameTime() % TANK_TRANSFER_INTERVAL == 0L) {
                table.tickBoundTankTransfer();
            }
        }

        public static void clientTick(Level level, BlockPos pos, BlockState state, TableEntity table) {
            if (!level.isClientSide || table.isRemoved() || table.linkedCrystals.isEmpty()) {
                return;
            }
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    io.github.andrewnovkerllos.thekerllos.client.EtchingCrystalBeams.tick(level, pos, table));
        }

        /** 左槽放入供能物时，校验单属性排他（异种或混种冲突拒绝输入）并按件批量抽魔至双无色魔力槽（满则停、保留余量）。 */
        public void tickLeftSlotFuel() {
            if (isRemoved()) {
                return;
            }
            final ItemStack left = items.getStackInSlot(SLOT_LEFT);
            if (left.isEmpty() || left.is(TheKerllos.DISORDER_CRYSTAL.get()) || !isLeftSlotFuel(left)) {
                return;
            }
            final CompoundTag manaTag = ManaStorage.peekItemTag(left);
            ManaAttribute singleAttr = null;
            int attrCount = 0;
            int availableForSingle = 0;
            if (!manaTag.isEmpty()) {
                for (final ManaAttribute attr : ManaAttribute.values()) {
                    final int val = ManaStorage.get(manaTag, attr);
                    if (val > 0) {
                        attrCount++;
                        if (!isAttributeAllowed(attr)
                                || (getTotalMana() > 0 && storedAttribute != null && storedAttribute != attr)) {
                            return;
                        }
                        singleAttr = attr;
                        availableForSingle = val;
                    }
                }
                if (attrCount > 1) {
                    return;
                }
            } else {
                final int inherent = SourceCarrier.inherentSource(left.getItem());
                if (inherent > 0) {
                    singleAttr = ManaAttribute.MANA1;
                    availableForSingle = inherent;
                }
            }
            if (singleAttr == null || availableForSingle <= 0) {
                return;
            }
            if (!isAttributeAllowed(singleAttr)
                    || (getTotalMana() > 0 && storedAttribute != null && storedAttribute != singleAttr)) {
                return;
            }
            int free = getFreeManaCapacity();
            if (free <= 0) {
                return;
            }
            suppressingSlotCallback = true;
            try {
                int totalDrained = 0;
                if (singleAttr == ManaAttribute.MANA1) {
                    // 整堆按件批量吸收，循环结束后统一注入一次魔力与同步包，避免单刻触发多达 64 次块事件风暴。
                    while (!left.isEmpty() && free > 0) {
                        if (left.getCount() == 1) {
                            final int drained = SourceCarrier.drainOne(left, free);
                            if (drained <= 0) {
                                break;
                            }
                            totalDrained += drained;
                            free -= drained;
                            break;
                        }
                        if (free < availableForSingle) {
                            break;
                        }
                        final ItemStack one = left.split(1);
                        final int drained = SourceCarrier.drainOne(one, free);
                        if (drained <= 0) {
                            left.grow(1);
                            break;
                        }
                        totalDrained += drained;
                        free -= drained;
                        if (!one.isEmpty() && level != null) {
                            spawnUnconditionalDrop(level, worldPosition.above(), one);
                        }
                    }
                    items.setStackInSlot(SLOT_LEFT, left.isEmpty() ? ItemStack.EMPTY : left);
                } else {
                    final boolean preserveContainer = left.is(TheKerllos.VOID_MANA_TANK_ITEM.get())
                            || left.is(TheKerllos.CONSTRUCTION_TANK_ITEM.get())
                            || left.is(TheKerllos.CONSTRUCTION_CELL.get());
                    while (!left.isEmpty() && free > 0) {
                        if (left.getCount() == 1) {
                            final int used = Math.min(availableForSingle, free);
                            final CompoundTag writable = ManaStorage.itemTag(left);
                            ManaStorage.set(writable, singleAttr, availableForSingle - used);
                            if (ManaStorage.total(writable) == 0L) {
                                if (preserveContainer) {
                                    clearZeroedManaTag(left);
                                } else {
                                    left.shrink(1);
                                }
                            }
                            totalDrained += used;
                            free -= used;
                            break;
                        }
                        if (free < availableForSingle) {
                            break;
                        }
                        final ItemStack one = left.split(1);
                        final CompoundTag writable = ManaStorage.itemTag(one);
                        ManaStorage.set(writable, singleAttr, 0);
                        if (preserveContainer) {
                            clearZeroedManaTag(one);
                            if (level != null) {
                                spawnUnconditionalDrop(level, worldPosition.above(), one);
                            }
                        }
                        totalDrained += availableForSingle;
                        free -= availableForSingle;
                    }
                    items.setStackInSlot(SLOT_LEFT, left.isEmpty() ? ItemStack.EMPTY : left);
                }
                if (totalDrained > 0) {
                    injectMana(singleAttr, totalDrained);
                }
            } finally {
                suppressingSlotCallback = false;
            }
        }

        private static void clearZeroedManaTag(final ItemStack stack) {
            final CompoundTag root = stack.getTag();
            if (root == null) {
                return;
            }
            root.remove(ManaStorage.TAG_KEY);
            if (root.isEmpty()) {
                stack.setTag(null);
            }
        }

        @Nullable
        private static ManaAttribute attributeOfFluid(final FluidStack fluid) {
            if (fluid.isEmpty()) {
                return null;
            }
            if (fluid.getFluid().isSame(ManaFluids.SOURCE.source.get())) return ManaAttribute.MANA1;
            if (fluid.getFluid().isSame(ManaFluids.VOID.source.get())) return ManaAttribute.MANA2;
            if (fluid.getFluid().isSame(ManaFluids.CONSTRUCT.source.get())) return ManaAttribute.MANA3;
            if (fluid.getFluid().isSame(ManaFluids.FOURTH.source.get())) return ManaAttribute.MANA4;
            return null;
        }

        /** 从引力法杖绑定的外部魔力储罐按节奏抽魔；异种魔力接入拒绝输入。 */
        public void tickBoundTankTransfer() {
            if (isRemoved() || boundTankPos == null || level == null) {
                return;
            }
            if (worldPosition.distSqr(boundTankPos) > (double) MAX_TANK_LINK_RANGE * MAX_TANK_LINK_RANGE) {
                unbindTank();
                return;
            }
            if (!level.isLoaded(boundTankPos)) {
                return;
            }
            if (!isBindableManaTank(level, boundTankPos)) {
                unbindTank();
                return;
            }
            final BlockEntity be = level.getBlockEntity(boundTankPos);
            if (!(be instanceof IFluidHandler handler)) {
                unbindTank();
                return;
            }
            final int free = getFreeManaCapacity();
            if (free <= 0) {
                return;
            }
            final FluidStack peek = handler.drain(free, IFluidHandler.FluidAction.SIMULATE);
            final ManaAttribute incoming = attributeOfFluid(peek);
            if (incoming == null || peek.getAmount() <= 0) {
                return;
            }
            if (!isAttributeAllowed(incoming)
                    || (getTotalMana() > 0 && storedAttribute != null && storedAttribute != incoming)) {
                return;
            }
            final int want = Math.min(free, peek.getAmount());
            final FluidStack drained = handler.drain(want, IFluidHandler.FluidAction.EXECUTE);
            if (!drained.isEmpty()) {
                injectMana(incoming, drained.getAmount());
            }
        }

        private static int clampMana(int amount, int capacity) {
            return Math.max(0, Math.min(amount, Math.max(1, capacity)));
        }

        private void sendUpdate() {
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.getChunkSource().blockChanged(worldPosition);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (!materialMana.isEmpty()) tag.put("MaterialMana", materialMana.copy());
            writeState(tag);
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            materialMana = tag.getCompound("MaterialMana").copy();
            if (tag.contains(TAG_ITEMS)) {
                suppressingSlotCallback = true;
                try {
                    final CompoundTag itemsTag = tag.getCompound(TAG_ITEMS);
                    items.deserializeNBT(itemsTag);
                    if (items.getSlots() != SLOT_COUNT) {
                        final ItemStack[] preserved = new ItemStack[SLOT_COUNT];
                        for (int i = 0; i < SLOT_COUNT; i++) {
                            preserved[i] = i < items.getSlots() ? items.getStackInSlot(i).copy() : ItemStack.EMPTY;
                        }
                        items.setSize(SLOT_COUNT);
                        for (int i = 0; i < SLOT_COUNT; i++) {
                            items.setStackInSlot(i, preserved[i]);
                        }
                    }
                } finally {
                    suppressingSlotCallback = false;
                }
            }
            buttonMask = tag.contains(TAG_BUTTON_MASK) ? (tag.getInt(TAG_BUTTON_MASK) & BUTTON_MASK_ALL) : 0;
            if (tag.contains(TAG_LINKED_CRYSTALS, Tag.TAG_LONG_ARRAY)) {
                linkedCrystals.clear();
                for (final long packed : tag.getLongArray(TAG_LINKED_CRYSTALS)) {
                    linkedCrystals.add(BlockPos.of(packed));
                }
            }
            if (tag.contains(TAG_MANA_CAPACITY)) {
                manaCapacity = Math.max(1, tag.getInt(TAG_MANA_CAPACITY));
            } else if (!linkedCrystals.isEmpty()) {
                manaCapacity = EtchingCrystalLinkManager.sideCapacityForCount(linkedCrystals.size());
            } else {
                manaCapacity = Math.max(DEFAULT_MANA_CAPACITY, manaCapacity);
            }
            leftMana = tag.contains(TAG_LEFT_MANA) ? clampMana(tag.getInt(TAG_LEFT_MANA), manaCapacity) : 0;
            rightMana = tag.contains(TAG_RIGHT_MANA) ? clampMana(tag.getInt(TAG_RIGHT_MANA), manaCapacity) : 0;
            storedAttribute = (getTotalMana() > 0 && tag.contains(TAG_MANA_TYPE))
                    ? parseAttribute(tag.getString(TAG_MANA_TYPE)) : null;
            boundTankPos = tag.contains(TAG_BOUND_TANK) ? BlockPos.of(tag.getLong(TAG_BOUND_TANK)) : null;
            if (level == null || !level.isClientSide) {
                pendingLoadReconcile = true;
            }
        }

        @Nullable
        private static ManaAttribute parseAttribute(final String id) {
            for (final ManaAttribute attr : ManaAttribute.values()) {
                if (attr.id().equals(id)) {
                    return attr;
                }
            }
            return null;
        }

        private long[] packLinkedCrystals() {
            final long[] packed = new long[linkedCrystals.size()];
            for (int i = 0; i < linkedCrystals.size(); i++) {
                packed[i] = linkedCrystals.get(i).asLong();
            }
            return packed;
        }

        private void writeState(CompoundTag tag) {
            tag.put(TAG_ITEMS, items.serializeNBT());
            tag.putInt(TAG_BUTTON_MASK, buttonMask);
            tag.putInt(TAG_LEFT_MANA, leftMana);
            tag.putInt(TAG_RIGHT_MANA, rightMana);
            tag.putInt(TAG_MANA_CAPACITY, manaCapacity);
            tag.putLongArray(TAG_LINKED_CRYSTALS, packLinkedCrystals());
            if (storedAttribute != null && getTotalMana() > 0) {
                tag.putString(TAG_MANA_TYPE, storedAttribute.id());
            }
            if (boundTankPos != null) {
                tag.putLong(TAG_BOUND_TANK, boundTankPos.asLong());
            }
        }

        @Override
        public CompoundTag getUpdateTag() {
            final CompoundTag tag = new CompoundTag();
            tag.putInt(TAG_LEFT_MANA, leftMana);
            tag.putInt(TAG_RIGHT_MANA, rightMana);
            tag.putInt(TAG_MANA_CAPACITY, manaCapacity);
            tag.putLongArray(TAG_LINKED_CRYSTALS, packLinkedCrystals());
            // 区块更新会被所有观察者接收，只公开普通三系，隐藏属性不写 ID。
            ManaAttribute attr = getStoredAttribute();
            if (attr != null && attr != ManaAttribute.MANA4) tag.putString(TAG_MANA_TYPE, attr.id());
            return tag;
        }

        @Nullable
        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            if (cap == ForgeCapabilities.ITEM_HANDLER) {
                return itemHandlerCap.cast();
            }
            return super.getCapability(cap, side);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            itemHandlerCap.invalidate();
        }

        @Override
        public void reviveCaps() {
            super.reviveCaps();
            itemHandlerCap = LazyOptional.of(() -> automationHandler);
        }
    }
}
