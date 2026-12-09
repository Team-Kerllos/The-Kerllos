// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * 虚无魔力脉冲：植物魔法风格的物理化魔力传输实体。
 *
 * <p>由虚无献祭台在台面悬浮核心处发射，沿直线飞向目标虚无魔力储罐：
 * <ul>
 *   <li>客户端每刻沿位移段生成献祭台同款 {@code thekerllos:void_absorption} 粒子核心与拖尾；</li>
 *   <li>服务端逐段做方块碰撞箱射线检测：撞上任意虚无魔力储罐时注入携带魔力并消散；</li>
 *   <li>路径被实体方块阻挡时在碰撞点炸散粒子并中止传输，不穿墙。</li>
 * </ul>
 */
public class VoidManaBurstEntity extends Entity implements IEntityAdditionalSpawnData {
    /** 脉冲飞行速度（格/刻），约 6 格/秒，在 9×9 范围内清晰流畅。 */
    public static final double SPEED = 0.30d;
    /** 发射起点相对献祭台方块的 Y 偏移（与悬浮核心齐平）。 */
    public static final double LAUNCH_Y_OFFSET = 1.37d;
    /** 目标点相对储罐方块的 Y 偏移（罐体中心）。 */
    public static final double TANK_TARGET_Y_OFFSET = 0.5d;
    /** 最长存活刻数，防止目标被破坏后脉冲无限飞行。 */
    private static final int MAX_LIFETIME_TICKS = 80;
    /** 最远飞行距离（格），足以覆盖 9×9×9 对角线并留有余量。 */
    private static final double MAX_TRAVEL_DISTANCE = 14.0d;
    /** 每刻在客户端插值的线型轨迹步数。 */
    private static final int TRAIL_SUBSTEPS = 6;

    private static final String TAG_MANA = "Mana";
    private static final String TAG_SOURCE_ALTAR = "SourceAltar";
    private static final String TAG_TARGET_TANK = "TargetTank";
    private static final String TAG_AGE = "Age";
    private static final String TAG_TRAVELED = "Traveled";

    private int manaAmount;
    @Nullable
    private BlockPos sourceAltarPos;
    @Nullable
    private BlockPos targetTankPos;
    private int ageTicks;
    private double traveledDistance;
    /** 客户端上一次渲染拖尾的位置，保证微调同步时粒子流不断裂。 */
    @Nullable
    private Vec3 lastTrailPos;

    public VoidManaBurstEntity(final EntityType<? extends VoidManaBurstEntity> type, final Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public VoidManaBurstEntity(final Level level, final BlockPos sourceAltarPos, final BlockPos targetTankPos,
                               final int manaAmount) {
        this(TheKerllos.VOID_MANA_BURST_ENTITY.get(), level);
        this.sourceAltarPos = sourceAltarPos.immutable();
        this.targetTankPos = targetTankPos.immutable();
        this.manaAmount = Math.max(0, manaAmount);

        final Vec3 origin = launchOrigin(sourceAltarPos);
        final Vec3 target = tankTarget(targetTankPos);
        final Vec3 delta = target.subtract(origin);
        final Vec3 direction = delta.lengthSqr() > 1.0E-6d ? delta.normalize() : new Vec3(0.0d, 1.0d, 0.0d);

        this.setPos(origin.x, origin.y, origin.z);
        this.xo = origin.x;
        this.yo = origin.y;
        this.zo = origin.z;
        this.setDeltaMovement(direction.scale(SPEED));
    }

    public static Vec3 launchOrigin(final BlockPos altarPos) {
        return new Vec3(altarPos.getX() + 0.5d, altarPos.getY() + LAUNCH_Y_OFFSET, altarPos.getZ() + 0.5d);
    }

    public static Vec3 tankTarget(final BlockPos tankPos) {
        return new Vec3(tankPos.getX() + 0.5d, tankPos.getY() + TANK_TARGET_Y_OFFSET, tankPos.getZ() + 0.5d);
    }

    public int getManaAmount() {
        return manaAmount;
    }

    @Nullable
    public BlockPos getSourceAltarPos() {
        return sourceAltarPos;
    }

    @Nullable
    public BlockPos getTargetTankPos() {
        return targetTankPos;
    }

    /**
     * 校验从献祭台发射点到指定储罐中心之间是否存在无阻挡直线路径。
     * 只读取已加载区块，不强制加载区块。
     */
    public static boolean hasClearPath(final ServerLevel level, final BlockPos altarPos, final BlockPos tankPos) {
        final StepResult result = traceSegment(level, launchOrigin(altarPos), tankTarget(tankPos), altarPos);
        return result.kind == StepKind.TANK
                && result.tank != null
                && result.tank.getBlockPos().equals(tankPos);
    }

    /**
     * 追踪点对点线型轨迹的实际终点（双端安全、仅读已加载区块）：
     * 命中储罐或实体方块时截断在准确碰撞点，否则返回 {@code to}。
     */
    public static Vec3 traceVisualEnd(final Level level, final Vec3 from, final Vec3 to,
                                      @Nullable final BlockPos ignoredAltarPos) {
        return BlockGetter.traverseBlocks(from, to, null, (unused, pos) -> {
            if (ignoredAltarPos != null && pos.equals(ignoredAltarPos)) {
                return null;
            }
            if (!level.isLoaded(pos)) {
                return from;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                return null;
            }
            final VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return null;
            }
            final Vec3 hitPos = intersectShape(shape, pos, from, to);
            if (hitPos != null) {
                return hitPos;
            }
            return null;
        }, unused -> to);
    }

    @Override
    protected void defineSynchedData() {
        // 速度通过 IEntityAdditionalSpawnData 精确同步，无需额外 SynchedEntityData。
    }

    @Override
    public void tick() {
        super.tick();
        final Vec3 velocity = getDeltaMovement();
        if (level().isClientSide) {
            tickClient(velocity);
            return;
        }
        tickServer((ServerLevel) level(), velocity);
    }

    private void tickServer(final ServerLevel serverLevel, final Vec3 velocity) {
        final Vec3 from = position();
        if (manaAmount <= 0 || velocity.lengthSqr() < 1.0E-8d
                || ++ageTicks > MAX_LIFETIME_TICKS || traveledDistance > MAX_TRAVEL_DISTANCE) {
            spawnDissipateParticles(serverLevel, from, 6, 0.22d);
            discard();
            return;
        }

        final Vec3 to = from.add(velocity);
        final StepResult result = traceSegment(serverLevel, from, to, sourceAltarPos);
        switch (result.kind) {
            case TANK -> {
                if (result.tank != null) {
                    result.tank.fill(new FluidStack(ManaFluids.VOID.source.get(), manaAmount),
                            IFluidHandler.FluidAction.EXECUTE);
                    final Vec3 center = tankTarget(result.tank.getBlockPos());
                    setPos(center.x, center.y, center.z);
                    serverLevel.sendParticles(new VoidAbsorptionOptions(center.x, center.y, center.z),
                            center.x, center.y, center.z, 14, 0.38d, 0.32d, 0.38d, 0.0d);
                }
                discard();
            }
            case BLOCKED -> {
                final Vec3 hit = result.hitPos != null ? result.hitPos : to;
                setPos(hit.x, hit.y, hit.z);
                spawnDissipateParticles(serverLevel, hit, 10, 0.28d);
                discard();
            }
            case UNLOADED -> discard();
            case CLEAR -> {
                setPos(to.x, to.y, to.z);
                traveledDistance += velocity.length();
            }
        }
    }

    private void tickClient(final Vec3 velocity) {
        if (++ageTicks > MAX_LIFETIME_TICKS + 10) {
            discard();
            return;
        }
        final Vec3 start = lastTrailPos != null ? lastTrailPos : position();
        final Vec3 next = position().add(velocity);
        setPos(next.x, next.y, next.z);
        spawnTrailParticles(start, next, velocity);
        lastTrailPos = next;
    }

    /**
     * 沿本刻位移段生成献祭台同款 {@code thekerllos:void_absorption} 线型轨迹粒子：
     * 所有轨迹微粒严格落在点对点直线上并沿飞行方向顺滑推进，形成锐利连贯的魔力脉冲线束。
     */
    private void spawnTrailParticles(final Vec3 start, final Vec3 end, final Vec3 velocity) {
        final double segLen = start.distanceTo(end);
        if (!Double.isFinite(segLen) || segLen > 2.0d) {
            return;
        }
        final Vec3 dir = velocity.lengthSqr() > 1.0E-8d ? velocity.normalize() : new Vec3(0.0d, 1.0d, 0.0d);

        for (int i = 0; i < TRAIL_SUBSTEPS; i++) {
            final double t = (i + 1) / (double) TRAIL_SUBSTEPS;
            final double px = Mth.lerp(t, start.x, end.x);
            final double py = Mth.lerp(t, start.y, end.y);
            final double pz = Mth.lerp(t, start.z, end.z);

            // 严格贴合轴线的线型流束：目标点位于轴线前方 0.50 格，粒子沿直线滑行约 8 刻后消散。
            final VoidAbsorptionOptions lineTarget = new VoidAbsorptionOptions(
                    px + dir.x * 0.50d, py + dir.y * 0.50d, pz + dir.z * 0.50d);
            level().addParticle(lineTarget, px, py, pz, 0.0d, 0.0d, 0.0d);
        }

        // 前端高密度脉冲光头：轻微贴轴偏移并沿方向收束，突出物理魔力弹头位置。
        final VoidAbsorptionOptions headTarget = new VoidAbsorptionOptions(
                end.x + dir.x * 0.24d, end.y + dir.y * 0.24d, end.z + dir.z * 0.24d);
        for (int i = 0; i < 2; i++) {
            final Vec3 offset = randomShellOffset(0.02d, 0.05d);
            level().addParticle(headTarget,
                    end.x + offset.x, end.y + offset.y, end.z + offset.z, 0.0d, 0.0d, 0.0d);
        }
    }

    private Vec3 randomShellOffset(final double minRadius, final double maxRadius) {
        double dx = random.nextGaussian();
        double dy = random.nextGaussian();
        double dz = random.nextGaussian();
        final double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        final double radius = minRadius + random.nextDouble() * (maxRadius - minRadius);
        if (len <= 1.0E-4d) {
            return new Vec3(radius, 0.0d, 0.0d);
        }
        final double scale = radius / len;
        return new Vec3(dx * scale, dy * scale, dz * scale);
    }

    private static void spawnDissipateParticles(final ServerLevel level, final Vec3 pos,
                                                final int count, final double spread) {
        level.sendParticles(new VoidAbsorptionOptions(pos.x, pos.y, pos.z),
                pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0d);
    }

    /**
     * 沿 {@code from -> to} 逐格遍历体素碰撞箱：
     * 跳过发射源献祭台自身；命中虚无魔力储罐返回 {@link StepKind#TANK}；
     * 命中其余实体方块碰撞箱返回 {@link StepKind#BLOCKED}。
     */
    private static StepResult traceSegment(final ServerLevel level, final Vec3 from, final Vec3 to,
                                           @Nullable final BlockPos ignoredAltarPos) {
        return BlockGetter.traverseBlocks(from, to, null, (unused, pos) -> {
            if (ignoredAltarPos != null && pos.equals(ignoredAltarPos)) {
                return null;
            }
            final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                return StepResult.UNLOADED;
            }
            final BlockState state = chunk.getBlockState(pos);
            final BlockEntity be = chunk.getBlockEntities().get(pos);
            if (be instanceof VoidManaTankBlockEntity tank) {
                final VoxelShape shape = state.getCollisionShape(level, pos);
                final Vec3 hitPos = intersectShape(shape, pos, from, to);
                if (hitPos != null) {
                    return StepResult.tank(tank, hitPos);
                }
                return null;
            }
            if (state.isAir()) {
                return null;
            }
            final VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return null;
            }
            final Vec3 hitPos = intersectShape(shape, pos, from, to);
            if (hitPos != null) {
                return StepResult.blocked(hitPos);
            }
            return null;
        }, unused -> StepResult.CLEAR);
    }

    /** 同时处理「起点已在碰撞箱内」与「线段穿过碰撞箱表面」两种情形。 */
    @Nullable
    private static Vec3 intersectShape(final VoxelShape shape, final BlockPos pos,
                                       final Vec3 from, final Vec3 to) {
        if (shape.isEmpty()) {
            return null;
        }
        final double lx = from.x - pos.getX();
        final double ly = from.y - pos.getY();
        final double lz = from.z - pos.getZ();
        for (final AABB box : shape.toAabbs()) {
            if (lx >= box.minX && lx <= box.maxX
                    && ly >= box.minY && ly <= box.maxY
                    && lz >= box.minZ && lz <= box.maxZ) {
                return from;
            }
        }
        final BlockHitResult hit = shape.clip(from, to, pos);
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation();
        }
        return null;
    }

    @Override
    public void lerpTo(final double x, final double y, final double z, final float yRot, final float xRot,
                       final int lerpSteps, final boolean teleport) {
        // 仅在网络偏差较大时纠偏，避免服务端回包造成匀速粒子流抖动。
        if (teleport || position().distanceToSqr(x, y, z) > 0.35d * 0.35d) {
            setPos(x, y, z);
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(final double distance) {
        return distance < 64.0d * 64.0d;
    }

    @Override
    protected void readAdditionalSaveData(final CompoundTag tag) {
        this.manaAmount = Math.max(0, tag.getInt(TAG_MANA));
        this.sourceAltarPos = tag.contains(TAG_SOURCE_ALTAR, Tag.TAG_LONG)
                ? BlockPos.of(tag.getLong(TAG_SOURCE_ALTAR)) : null;
        this.targetTankPos = tag.contains(TAG_TARGET_TANK, Tag.TAG_LONG)
                ? BlockPos.of(tag.getLong(TAG_TARGET_TANK)) : null;
        this.ageTicks = Math.max(0, tag.getInt(TAG_AGE));
        this.traveledDistance = Math.max(0.0d, tag.getDouble(TAG_TRAVELED));
    }

    @Override
    protected void addAdditionalSaveData(final CompoundTag tag) {
        tag.putInt(TAG_MANA, manaAmount);
        if (sourceAltarPos != null) {
            tag.putLong(TAG_SOURCE_ALTAR, sourceAltarPos.asLong());
        }
        if (targetTankPos != null) {
            tag.putLong(TAG_TARGET_TANK, targetTankPos.asLong());
        }
        tag.putInt(TAG_AGE, ageTicks);
        tag.putDouble(TAG_TRAVELED, traveledDistance);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(final FriendlyByteBuf buffer) {
        final Vec3 velocity = getDeltaMovement();
        buffer.writeDouble(velocity.x);
        buffer.writeDouble(velocity.y);
        buffer.writeDouble(velocity.z);
    }

    @Override
    public void readSpawnData(final FriendlyByteBuf buffer) {
        final double vx = buffer.readDouble();
        final double vy = buffer.readDouble();
        final double vz = buffer.readDouble();
        setDeltaMovement(vx, vy, vz);
        this.lastTrailPos = position();
    }

    private enum StepKind {
        CLEAR,
        TANK,
        BLOCKED,
        UNLOADED
    }

    private static final class StepResult {
        static final StepResult CLEAR = new StepResult(StepKind.CLEAR, null, null);
        static final StepResult UNLOADED = new StepResult(StepKind.UNLOADED, null, null);

        final StepKind kind;
        @Nullable
        final VoidManaTankBlockEntity tank;
        @Nullable
        final Vec3 hitPos;

        private StepResult(final StepKind kind, @Nullable final VoidManaTankBlockEntity tank,
                           @Nullable final Vec3 hitPos) {
            this.kind = kind;
            this.tank = tank;
            this.hitPos = hitPos;
        }

        static StepResult tank(final VoidManaTankBlockEntity tank, final Vec3 hitPos) {
            return new StepResult(StepKind.TANK, tank, hitPos);
        }

        static StepResult blocked(final Vec3 hitPos) {
            return new StepResult(StepKind.BLOCKED, null, hitPos);
        }
    }
}
