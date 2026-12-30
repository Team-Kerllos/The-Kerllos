// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * 猪咪方块实体：维护原地旋转状态与自定义名称，并在客户端平滑插值旋转角度。
 */
public class PigmeeFumoBlockEntity extends BlockEntity implements Nameable {
    public static final float SPIN_DEGREES_PER_TICK = 6.0f;

    private static final String TAG_SPINNING = "Spinning";
    private static final String TAG_CUSTOM_NAME = "CustomName";

    public static final ModelProperty<Boolean> ANIMATED = new ModelProperty<>();
    private static final ModelData ANIMATED_DATA = ModelData.builder().with(ANIMATED, true).build();
    private static final ModelData STATIC_DATA = ModelData.builder().with(ANIMATED, false).build();

    @Nullable
    private Component customName;
    private boolean spinning;
    private float yRot;
    private float prevYRot;

    public PigmeeFumoBlockEntity(final BlockPos pos, final BlockState state) {
        super(PigmeeRegistry.PIGMEE_FUMO_BE.get(), pos, state);
    }

    @Override
    public Component getName() {
        return this.customName != null ? this.customName : this.getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public Component getCustomName() {
        return this.customName;
    }

    public void setCustomName(@Nullable final Component name) {
        this.customName = name;
        this.setChanged();
        syncToClients();
    }

    public boolean isSpinning() {
        return this.spinning;
    }

    public void setSpinning(final boolean spinning) {
        if (this.spinning == spinning) {
            return;
        }
        this.spinning = spinning;
        this.setChanged();
        syncToClients();
    }

    public void toggleSpinning() {
        setSpinning(!this.spinning);
    }

    public boolean isAnimated() {
        return this.spinning;
    }

    @Override
    public ModelData getModelData() {
        return isAnimated() ? ANIMATED_DATA : STATIC_DATA;
    }

    @Override
    public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket pkt) {
        final boolean wasAnimated = isAnimated();
        super.onDataPacket(net, pkt);
        if (this.level != null && wasAnimated != isAnimated()) {
            this.requestModelDataUpdate();
            final BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_IMMEDIATE);
        }
    }

    public float getRenderYRot(final float partialTick) {
        return this.prevYRot + (this.yRot - this.prevYRot) * partialTick;
    }

    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final PigmeeFumoBlockEntity be) {
        be.prevYRot = be.yRot;
        if (be.spinning) {
            be.yRot += SPIN_DEGREES_PER_TICK;
        }
    }

    private void syncToClients() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        final BlockState state = this.getBlockState();
        this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (this.level instanceof ServerLevel serverLevel) {
            final ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
            final double cx = this.worldPosition.getX() + 0.5d;
            final double cy = this.worldPosition.getY() + 0.5d;
            final double cz = this.worldPosition.getZ() + 0.5d;
            for (final ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(cx, cy, cz) <= 64.0d * 64.0d) {
                    player.connection.send(packet);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean(TAG_SPINNING, this.spinning);
        if (this.customName != null) {
            tag.putString(TAG_CUSTOM_NAME, Component.Serializer.toJson(this.customName));
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        this.spinning = tag.getBoolean(TAG_SPINNING);
        if (tag.contains(TAG_CUSTOM_NAME, CompoundTag.TAG_STRING)) {
            final String raw = tag.getString(TAG_CUSTOM_NAME);
            this.customName = raw.isEmpty() ? null : Component.Serializer.fromJson(raw);
        } else {
            this.customName = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        tag.putBoolean(TAG_SPINNING, this.spinning);
        tag.putString(TAG_CUSTOM_NAME, this.customName != null ? Component.Serializer.toJson(this.customName) : "");
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
