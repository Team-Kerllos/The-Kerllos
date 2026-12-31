// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 衍构装配核心：容量 {@value #CAPACITY} mB，仅接收衍构魔力流体（{@code mana3}）。
 * 储罐机身改绘自衍构魔力储罐（1:1 标准像素），上方由 BER 渲染悬浮对称红晶正方体与双层垂直旋转方环。
 */
public final class ConstructAssemblyCoreBlock extends BaseEntityBlock {
    /** 衍构装配核心单座最大衍构魔力储量（mB）。 */
    public static final int CAPACITY = 16000;
    /** 内腔渲染范围（与衍构魔力储罐一致：位于玻璃板 2..3 / 13..14 与上下圈 4..12 之间）。 */
    public static final float INNER_MIN = 3.0F / 16.0F;
    public static final float INNER_MAX = 13.0F / 16.0F;
    public static final float BOTTOM = 4.0F / 16.0F;
    public static final float TOP = 11.95F / 16.0F;

    private static final VoxelShape SHAPE = Shapes.or(
            box(1, 0, 1, 15, 3, 15),
            box(2, 3, 2, 14, 13, 14),
            box(1, 13, 1, 15, 15, 15),
            box(5, 15, 5, 11, 16, 11));

    public ConstructAssemblyCoreBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CoreEntity tile) {
            tile.setMaterialMana(stack);
        }
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new CoreEntity(pos, state);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof CoreEntity core)) {
            return InteractionResult.PASS;
        }
        if (FluidUtil.interactWithFluidHandler(player, hand, core)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** 衍构装配核心方块实体：16,000 mB 衍构魔力流体储仓，暴露六面 Forge 流体能力并实时同步客户端。 */
    public static final class CoreEntity extends BlockEntity implements IFluidHandler {
        private CompoundTag materialMana = new CompoundTag();

        public void setMaterialMana(net.minecraft.world.item.ItemStack stack) {
            materialMana = io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.peekItemTag(stack).copy();
            setChanged();
        }

        // 预约只限制抽取，实际工作余额在出货时才扣除。
        private BlockPos owner;
        private int held;

        public int reserved() {
            if (owner != null && level != null && level.hasChunkAt(owner)
                    && (!(level.getBlockEntity(owner) instanceof io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity table)
                    || !table.running())) release(owner);
            return held;
        }

        public boolean holds(BlockPos pos, int fee) {
            return pos.equals(owner) && held==fee && amount()>=fee;
        }

        public void reserve(BlockPos pos, int fee) {
            owner = pos.immutable();
            held = fee;
            setChanged();
        }

        public void release(BlockPos pos) {
            if (!pos.equals(owner)) return;
            owner = null;
            held = 0;
            setChanged();
        }

        public int available() { return Math.max(0,amount()-reserved()); }

        private static final String TAG_TANK = "Tank";

        private final FluidTank tank = new FluidTank(CAPACITY, this::isConstructMana) {
            @Override
            protected void onContentsChanged() {
                setChanged();
                if (level instanceof net.minecraft.server.level.ServerLevel server) {
                    server.getChunkSource().blockChanged(worldPosition);
                }
            }
        };
        private LazyOptional<IFluidHandler> fluidHandler = LazyOptional.of(() -> this);

        public CoreEntity(final BlockPos pos, final BlockState state) {
            super(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_BE.get(), pos, state);
        }

        public boolean isConstructMana(final FluidStack stack) {
            return !stack.isEmpty() && stack.getFluid().isSame(ManaFluids.CONSTRUCT.source.get());
        }

        public FluidStack getFluid() {
            return tank.getFluid();
        }

        public int amount() {
            return tank.getFluidAmount();
        }

        public float fillRatio() {
            return tank.getFluidAmount() / (float) CAPACITY;
        }

        public float fluidSurfaceY() {
            return BOTTOM + fillRatio() * (TOP - BOTTOM);
        }

        /** 创造引力法杖补满接口：直接将衍构魔力补满至 16,000 mB。 */
        public void refill() {
            if (level == null || level.isClientSide || isRemoved()) {
                return;
            }
            final int missing = CAPACITY - tank.getFluidAmount();
            if (missing > 0) {
                tank.fill(new FluidStack(ManaFluids.CONSTRUCT.source.get(), missing), FluidAction.EXECUTE);
            }
        }

        @Override
        public AABB getRenderBoundingBox() {
            return new AABB(worldPosition.getX() - 0.5D, worldPosition.getY(), worldPosition.getZ() - 0.5D,
                    worldPosition.getX() + 1.5D, worldPosition.getY() + 2.5D, worldPosition.getZ() + 1.5D);
        }

        @Override
        protected void saveAdditional(final CompoundTag tag) {
            super.saveAdditional(tag);
            if (owner != null) {
                tag.putLong("AssemblyOwner",owner.asLong());
                tag.putInt("Reserved",held);
            }
            if (!materialMana.isEmpty()) tag.put("MaterialMana", materialMana.copy());
            if (!tank.getFluid().isEmpty()) {
                tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
            }
        }

        @Override
        public void load(final CompoundTag tag) {
            super.load(tag);
            owner = tag.contains("AssemblyOwner") ? BlockPos.of(tag.getLong("AssemblyOwner")) : null;
            held = owner==null ? 0 : Math.max(0,Math.min(CAPACITY,tag.getInt("Reserved")));
            materialMana = tag.getCompound("MaterialMana").copy();
            if (!tag.contains(TAG_TANK, Tag.TAG_COMPOUND)) {
                tank.setFluid(FluidStack.EMPTY);
                return;
            }
            final CompoundTag tankTag = tag.getCompound(TAG_TANK).copy();
            if (tankTag.contains("FluidName", Tag.TAG_STRING)) {
                try {
                    new ResourceLocation(tankTag.getString("FluidName"));
                } catch (final ResourceLocationException exception) {
                    tankTag.remove("FluidName");
                }
            }
            if (tankTag.contains("Amount", Tag.TAG_ANY_NUMERIC)) {
                tankTag.putInt("Amount", Math.max(0, Math.min(CAPACITY, tankTag.getInt("Amount"))));
            }
            tank.readFromNBT(tankTag);
            if (tank.getFluidAmount() > CAPACITY) {
                tank.getFluid().setAmount(CAPACITY);
            }
            if (!tank.getFluid().isEmpty() && !tank.isFluidValid(0, tank.getFluid())) {
                tank.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
            }
        }

        @Override
        public CompoundTag getUpdateTag() {
            final CompoundTag tag = super.getUpdateTag();
            tag.put(TAG_TANK, tank.writeToNBT(new CompoundTag()));
            return tag;
        }

        @Override
        public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket pkt) {
            final CompoundTag tag = pkt.getTag();
            if (tag != null) {
                load(tag);
            }
        }

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(final @NotNull Capability<T> cap,
                                                          final @Nullable Direction side) {
            if (cap == ForgeCapabilities.FLUID_HANDLER) {
                return fluidHandler.cast();
            }
            return super.getCapability(cap, side);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            fluidHandler.invalidate();
        }

        @Override
        public void reviveCaps() {
            super.reviveCaps();
            fluidHandler = LazyOptional.of(() -> this);
        }

        @Override
        public int getTanks() {
            return tank.getTanks();
        }

        @Override
        public @NotNull FluidStack getFluidInTank(final int tankIndex) {
            return tank.getFluidInTank(tankIndex);
        }

        @Override
        public int getTankCapacity(final int tankIndex) {
            return tank.getTankCapacity(tankIndex);
        }

        @Override
        public boolean isFluidValid(final int tankIndex, final @NotNull FluidStack stack) {
            return tank.isFluidValid(tankIndex, stack);
        }

        @Override
        public int fill(final FluidStack resource, final FluidAction action) {
            return tank.fill(resource, action);
        }

        @Override
        public @NotNull FluidStack drain(final FluidStack resource, final FluidAction action) {
            return resource.isFluidEqual(tank.getFluid()) ? drain(resource.getAmount(),action) : FluidStack.EMPTY;
        }

        @Override
        public @NotNull FluidStack drain(final int maxDrain, final FluidAction action) {
            return tank.drain(Math.min(maxDrain,available()), action);
        }
    }
}
