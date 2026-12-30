// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public abstract class ConstructLine extends BaseEntityBlock {
    protected ConstructLine(Properties props) { super(props); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Node(p, s); }
    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity placer, ItemStack stack) {
        if (l.getBlockEntity(p) instanceof Node node) {
            node.material = ManaStorage.peekItemTag(stack).copy();
            node.setChanged();
        }
    }

    public static final class Port extends ConstructLine {
        public static final BooleanProperty OUTPUT = BooleanProperty.create("output");
        public static final BooleanProperty LIT = BooleanProperty.create("lit");
        public Port() {
            super(Properties.copy(Blocks.IRON_BLOCK));
            registerDefaultState(defaultBlockState().setValue(OUTPUT, false).setValue(LIT, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(OUTPUT, LIT);
        }
        @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
        @Override public InteractionResult use(BlockState s, Level l, BlockPos p, Player player,
                                                InteractionHand hand, BlockHitResult hit) {
            if (!player.isShiftKeyDown() || !player.getItemInHand(hand).isEmpty() || !player.mayBuild())
                return InteractionResult.PASS;
            if (!l.isClientSide) l.setBlockAndUpdate(p, s.cycle(OUTPUT));
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override public void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource random) {
            if (l.getBlockEntity(p) instanceof Node n && n.until > l.getGameTime())
                l.scheduleTick(p, this, (int)(n.until - l.getGameTime()));
            else l.setBlock(p, s.setValue(LIT, false), 2);
        }
    }

    public static final class Dust extends ConstructLine {
        private static final VoxelShape SHAPE = box(0,0,0,16,1,16);
        public Dust() { super(Properties.of().noCollission().instabreak().sound(SoundType.STONE)); }
        @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return SHAPE;
        }
        @Override public boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
            var base = l.getBlockState(p.below());
            return base.isFaceSturdy(l,p.below(),Direction.UP) || base.is(Blocks.HOPPER) || endpoint(base.getBlock());
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            if (ConstructGrid.fits(ctx.getLevel(),ctx.getClickedPos())) return defaultBlockState();
            if (ctx.getPlayer() != null && ctx.getLevel().isClientSide)
                ctx.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.thekerllos.line_limit"),true);
            return null;
        }
        @Override public BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor l,
                                                BlockPos p, BlockPos q) {
            if (d == Direction.DOWN && !canSurvive(s,l,p)) return Blocks.AIR.defaultBlockState();
            if (l instanceof ServerLevel server) ConstructGrid.dirty(server);
            return s;
        }
        @Override public void neighborChanged(BlockState s, Level l, BlockPos p, Block block, BlockPos q, boolean piston) {
            if (l instanceof ServerLevel server) ConstructGrid.dirty(server);
        }
    }

    public static boolean endpoint(Block b) {
        return b instanceof Port || b instanceof ConstructionTankBlock || b instanceof DissociatorBlock
                || b instanceof ConstructAssemblyCoreBlock || b instanceof EtchingTableBlock;
    }

    // 低端上方必须留空。上下两端使用同一通行条件。
    public static BlockPos link(Level l, BlockPos p, Direction d) {
        var q = p.relative(d);
        if (!l.hasChunkAt(q)) return null;
        var side = l.getBlockState(q);
        if (side.getBlock() instanceof Dust) return q;
        if (d.getAxis().isVertical()) return null;
        if (l.getBlockState(q.above()).getBlock() instanceof Dust && l.getBlockState(p.above()).isAir())
            return q.above();
        if (side.isAir() && l.getBlockState(q.below()).getBlock() instanceof Dust) return q.below();
        return null;
    }

    // 低四位为水平臂，其次四位为向上爬墙的臂。孤立十字仅影响外观。
    public static int visualLinks(Level l, BlockPos p) {
        int dust = 0, machines = 0, walls = 0;
        for (var d : Direction.Plane.HORIZONTAL) {
            int bit = 1 << d.get2DDataValue();
            var q = link(l,p,d);
            if (q != null) {
                dust |= bit;
                if (q.getY() > p.getY()) walls |= bit;
            } else {
                var side = p.relative(d);
                if (l.hasChunkAt(side) && endpoint(l.getBlockState(side).getBlock())) machines |= bit;
            }
        }
        return dust == 0 ? 15 : dust | machines | (walls << 4);
    }

    public static final class Node extends BlockEntity {
        private CompoundTag material = new CompoundTag();
        public long until;
        // 每条支路独立续亮，避免轮询多个目标时互相覆盖。仅粉线收到事件后分配。
        private static final int FADE = 18, HOLD = 7;
        private long[] expiry, start;
        private float ramp(int i, long now, float partial) {
            return Math.max(0,Math.min(FADE,Math.min((now-start[i])+partial,(expiry[i]-now)-partial)));
        }
        public float brightness(Direction side, long now, float partial) {
            if (expiry == null) return 0;
            float t = ramp(side.ordinal(),now,partial) / FADE;
            return t*t*(3-2*t);
        }
        private void renew(int i, long now) {
            // 正在渐暗时重新收发，沿当前亮度回升。
            start[i] = now - (long)ramp(i,now,0);
            // 短脉冲也要先完成 18 刻渐入，再用 18 刻渐出。
            expiry[i] = Math.max(start[i] + FADE, now + HOLD) + FADE;
        }
        private int[] offsets;
        public int phase;
        public boolean active(Direction side, long now) {
            return expiry != null && expiry[side.ordinal()] > now;
        }
        public int offset(Direction side) { return offsets[side.ordinal()] & 3; }
        public boolean incoming(Direction side) { return offsets[side.ordinal()] >= 4; }
        public boolean needsPulse(int in, int out, int distance, long now) {
            return expiry == null || expiry[in] <= now+FADE+2 || expiry[out] <= now+FADE+2
                    || offsets[in] != (distance | 4) || offsets[out] != distance;
        }
        BlockPos center;
        public Node(BlockPos p, BlockState s) { super(TheKerllos.LINE_BE.get(), p, s); }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server && getBlockState().getBlock() instanceof Dust)
                ConstructGrid.track(server, worldPosition, true);
        }
        @Override public void setRemoved() {
            if (level instanceof ServerLevel server && getBlockState().getBlock() instanceof Dust)
                ConstructGrid.track(server, worldPosition, false);
            super.setRemoved();
        }
        @Override public void onChunkUnloaded() {
            if (level instanceof ServerLevel server && getBlockState().getBlock() instanceof Dust)
                ConstructGrid.track(server, worldPosition, false);
            super.onChunkUnloaded();
        }
        void glow(ServerLevel l) {
            until = l.getGameTime()+5;
            var s = getBlockState();
            if (!s.getValue(Port.LIT)) {
                l.setBlock(worldPosition,s.setValue(Port.LIT,true),2);
                l.scheduleTick(worldPosition,s.getBlock(),5);
            }
        }
        @Override public boolean triggerEvent(int event, int data) {
            if (event < 1 || event > 4 || level == null || !(getBlockState().getBlock() instanceof Dust))
                return super.triggerEvent(event,data);
            int in = data & 7, out = data >> 3;
            if (in >= 6 || out < 0 || out >= 6) return false;
            if (expiry == null) {
                expiry = new long[6];
                start = new long[6];
                offsets = new int[6];
            }
            phase = event-1;
            long now = level.getGameTime();
            renew(in,now);
            renew(out,now);
            until = Math.max(until,Math.max(expiry[in],expiry[out]));
            offsets[in] = phase | 4;
            offsets[out] = phase;
            return true;
        }
        @Override protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (!material.isEmpty()) tag.put("MaterialMana",material.copy());
        }
        @Override public void load(CompoundTag tag) {
            super.load(tag);
            material = tag.getCompound("MaterialMana").copy();
        }
    }
}
