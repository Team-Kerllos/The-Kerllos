// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 虚无献祭台：台面上悬浮一件献祭物（当前第一条件需要「虚无反应核心」）。
 */
public class VoidSacrificeAltarBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";
    private static final String TAG_TARGET = "TargetTank";
    private static final double HOVER_Y = 1.37d;
    private static final double PARTICLE_Y_OFFSET = 1.5d;
    private static final int COUNT = 104;
    private static final int SPAWN_COUNT = 20;
    private static final double RADIUS = 1.1d;
    private static final double LIFETIME = 3.0d;
    private static final double EXPAND = 0.2d;
    private static final double RISE = 0.3d;
    private static final double SPIN_TURNS_PER_SECOND = 0.3d;
    private static final double PULSE = 0.06d;
    private static final double PULSE_PERIOD = 2.4d;
    private static final double SPEED = 1.0d;
    private static final float[] SHAPE = {
            0.7071f, -0.7071f, 0f, -0.6953f, -0.6934f, -0.1287f, 0.6603f, -0.6796f, 0.2531f,
            -0.6032f, -0.6659f, -0.369f, 0.526f, -0.6522f, 0.4726f, -0.4312f, -0.6385f, -0.5604f,
            0.322f, -0.6247f, 0.6295f, -0.202f, -0.611f, -0.6776f, 0.0753f, -0.5973f, 0.7031f,
            -0.0269f, -0.5835f, 0.3525f, 0f, -0.5698f, 0f, 0.1513f, -0.5561f, -0.3195f,
            -0.4139f, -0.5423f, 0.5733f, 0.5113f, -0.5286f, -0.4884f, -0.5917f, -0.5149f, 0.3872f,
            0.6522f, -0.5012f, -0.2731f, -0.6911f, -0.4874f, 0.1498f, 0.7068f, -0.4737f, -0.0216f,
            -0.6989f, -0.46f, -0.1074f, 0.6677f, -0.4462f, 0.2328f, -0.6142f, -0.4325f, -0.3504f,
            -0.2701f, -0.4188f, -0.2282f, 0f, -0.405f, 0f, 0.1705f, -0.3913f, 0.3097f,
            -0.2226f, -0.3776f, -0.6712f, 0.0967f, -0.3639f, 0.7005f, 0.0323f, -0.3501f, -0.7064f,
            -0.1603f, -0.3364f, 0.6887f, 0.283f, -0.3227f, -0.648f, -0.3962f, -0.3089f, 0.5857f,
            0.4962f, -0.2952f, -0.5038f, -0.5796f, -0.2815f, 0.4051f, 0.6436f, -0.2677f, -0.2929f,
            0.3431f, -0.254f, -0.0854f, 0f, -0.2403f, 0f, -0.3509f, -0.2265f, -0.043f,
            0.6745f, -0.2128f, 0.2123f, -0.6246f, -0.1991f, -0.3315f, 0.5538f, -0.1854f, 0.4397f,
            -0.4645f, -0.1716f, -0.5331f, 0.3598f, -0.1579f, 0.6087f, -0.243f, -0.1442f, -0.6641f,
            0.1181f, -0.1304f, 0.6972f, 0.0108f, -0.1167f, -0.707f, -0.1393f, -0.103f, 0.6933f,
            -0.1316f, -0.0892f, 0.3282f, 0f, -0.0755f, 0f, 0.2403f, -0.0618f, -0.2593f,
            -0.5669f, -0.0481f, 0.4226f, 0.6344f, -0.0343f, -0.3123f, -0.6806f, -0.0206f, 0.1917f,
            0.7041f, -0.0069f, -0.0646f, -0.7041f, 0.0069f, -0.0646f, 0.6806f, 0.0206f, 0.1917f,
            -0.6344f, 0.0343f, -0.3123f, 0.5669f, 0.0481f, 0.4226f, -0.4806f, 0.0618f, -0.5187f,
            -0.1891f, 0.0755f, -0.2987f, 0f, 0.0892f, 0f, 0.0696f, 0.103f, 0.3466f,
            -0.0108f, 0.1167f, -0.707f, -0.1181f, 0.1304f, 0.6972f, 0.243f, 0.1442f, -0.6641f,
            -0.3598f, 0.1579f, 0.6087f, 0.4645f, 0.1716f, -0.5331f, -0.5538f, 0.1854f, 0.4397f,
            0.6246f, 0.1991f, -0.3315f, -0.6745f, 0.2128f, 0.2123f, 0.7019f, 0.2265f, -0.0861f,
            0.3529f, 0.2403f, 0.0216f, 0f, 0.254f, 0f, -0.3218f, 0.2677f, -0.1464f,
            0.5796f, 0.2815f, 0.4051f, -0.4962f, 0.2952f, -0.5038f, 0.3962f, 0.3089f, 0.5857f,
            -0.283f, 0.3227f, -0.648f, 0.1603f, 0.3364f, 0.6887f, -0.0323f, 0.3501f, -0.7064f,
            -0.0967f, 0.3639f, 0.7005f, 0.2226f, 0.3776f, -0.6712f, -0.341f, 0.3913f, 0.6194f,
            -0.224f, 0.405f, 0.2735f, 0f, 0.4188f, 0f, 0.3071f, 0.4325f, -0.1752f,
            -0.6677f, 0.4462f, 0.2328f, 0.6989f, 0.46f, -0.1074f, -0.7068f, 0.4737f, -0.0216f,
            0.6911f, 0.4874f, 0.1498f, -0.6522f, 0.5012f, -0.2731f, 0.5917f, 0.5149f, 0.3872f,
            -0.5113f, 0.5286f, -0.4884f, 0.4139f, 0.5423f, 0.5733f, -0.3026f, 0.5561f, -0.6391f,
            -0.0906f, 0.5698f, -0.3417f, 0f, 0.5835f, 0f, -0.0377f, 0.5973f, 0.3515f,
            0.202f, 0.611f, -0.6776f, -0.322f, 0.6247f, 0.6295f, 0.4312f, 0.6385f, -0.5604f,
            -0.526f, 0.6522f, 0.4726f, 0.6032f, 0.6659f, -0.369f, -0.6603f, 0.6796f, 0.2531f,
            0.6953f, 0.6934f, -0.1287f, -0.7071f, 0.7071f, 0f
    };

    private ItemStack held = ItemStack.EMPTY;
    /** 当前锁定的储罐；装满或失效后由献祭逻辑重新随机挑选。 */
    private BlockPos targetTank;

    public VoidSacrificeAltarBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(), pos, state);
    }

    /** 客户端每刻生成球壳粒子，与 BER 渲染和光影阴影 Pass 隔离。 */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide || altar.held.isEmpty()) {
            return;
        }
        final double time = level.getGameTime() / 20.0d;
        final double ox = pos.getX() + 0.5d;
        final double oy = pos.getY() + HOVER_Y + PARTICLE_Y_OFFSET;
        final double oz = pos.getZ() + 0.5d;

        final double spinAngle = time * SPIN_TURNS_PER_SECOND * Math.PI * 2.0d;
        final double cosSpin = Math.cos(spinAngle);
        final double sinSpin = Math.sin(spinAngle);
        final double pulse = 1.0d + PULSE * Math.sin(time / PULSE_PERIOD * Math.PI * 2.0d);
        final double scale = RADIUS * pulse;

        for (int n = 0; n < SPAWN_COUNT; n++) {
            final int i = (int) ((long) n * COUNT / SPAWN_COUNT);
            final double t = i / (double) COUNT;
            final int o = i * 3;
            final double ux = SHAPE[o];
            final double uy = SHAPE[o + 1];
            final double uz = SHAPE[o + 2];

            final double k = scale * (1.0d + EXPAND * SPEED * LIFETIME * t);
            final double x = ux * k;
            final double z = uz * k;
            final double y = uy * k + RISE * SPEED * LIFETIME * t;
            final double rx = x * cosSpin - z * sinSpin;
            final double rz = x * sinSpin + z * cosSpin;

            final double vx = ux * scale * EXPAND * SPEED / 20.0d;
            final double vy = RISE * SPEED / 20.0d;
            final double vz = uz * scale * EXPAND * SPEED / 20.0d;

            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    ox + rx, oy + y, oz + rz, vx, vy, vz);
        }
    }

    public BlockPos getTargetTank() {
        return targetTank;
    }

    public void setTargetTank(final BlockPos pos) {
        this.targetTank = pos == null ? null : pos.immutable();
        setChanged();
    }

    public ItemStack getHeld() {
        return held;
    }

    public void setHeld(final ItemStack stack) {
        this.held = stack;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public boolean hasCore() {
        return held.is(TheKerllos.VOID_REACTION_CORE.get());
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_HELD, held.save(new CompoundTag()));
        if (targetTank != null) {
            tag.putLong(TAG_TARGET, targetTank.asLong());
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
        targetTank = tag.contains(TAG_TARGET, Tag.TAG_LONG) ? BlockPos.of(tag.getLong(TAG_TARGET)) : null;
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        // 始终写入，空台面也能把「已取走」同步给客户端。
        tag.put(TAG_HELD, held.save(new CompoundTag()));
        return tag;
    }

    @Override
    public void handleUpdateTag(final CompoundTag tag) {
        load(tag);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(final Connection connection, final ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) {
            load(packet.getTag());
        }
    }
}
