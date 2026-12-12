// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents;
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
    /** 发射起点相对献祭台方块的 Y 偏移（与台面悬浮物品中心齐平）。 */
    public static final double LAUNCH_Y_OFFSET = 1.37d;
    /** 储罐盖子顶部表面 Y 偏移（模型顶盖宝石顶面 15/16）。 */
    public static final double TANK_LID_TOP_Y_OFFSET = 15.0d / 16.0d;
    /** 目标点相对储罐方块的 Y 偏移：紧贴储罐盖子顶面内侧（14.9/16），保证视觉落点在盖子正中且稳定命中碰撞箱。 */
    public static final double TANK_TARGET_Y_OFFSET = 14.9d / 16.0d;
    /** 线性轨迹粒子放大倍率。 */
    public static final float LINE_PARTICLE_SCALE = 1.45f;
    /** 脉冲前端核心放大倍率。 */
    private static final float HEAD_PARTICLE_SCALE = 1.65f;
    /** 最长存活刻数，防止目标被破坏后脉冲无限飞行。 */
    private static final int MAX_LIFETIME_TICKS = 80;
    /** 最远飞行距离（格），足以覆盖 9×9×9 对角线并留有余量。 */
    private static final double MAX_TRAVEL_DISTANCE = 14.0d;
    /** 每刻在客户端插值的线型轨迹步数。 */
    private static final int TRAIL_SUBSTEPS = 6;

    private static final String TAG_MANA = "Mana";
    private static final String TAG_SOURCE_ALTAR = "SourceAltar";
    private static final String TAG_TARGET_TANK = "TargetTank";
    private static final String TAG_IGNORED_TANK = "IgnoredTank";
    private static final String TAG_AGE = "Age";
    private static final String TAG_TRAVELED = "Traveled";

    private int manaAmount;
    @Nullable
    private BlockPos sourceAltarPos;
    @Nullable
    private BlockPos targetTankPos;
    @Nullable
    private BlockPos ignoredTankPos;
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
        return hasClearPathFrom(level, launchOrigin(altarPos), tankPos, altarPos, null);
    }

    /**
     * 校验从任意起点 {@code origin} 到指定储罐之间是否存在无阻挡直线路径（可忽略发射源献祭台与刚命中的满储罐）。
     */
    public static boolean hasClearPathFrom(final ServerLevel level, final Vec3 origin, final BlockPos tankPos,
                                           @Nullable final BlockPos ignoredAltarPos,
                                           @Nullable final BlockPos ignoredTankPos) {
        final StepResult result = traceSegment(level, origin, tankTarget(tankPos), ignoredAltarPos, ignoredTankPos);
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
            if (!level.isLoaded(pos)) {
                return from;
            }
            final Vec3 hit = pos.equals(ignoredAltarPos) ? null
                    : hitBlock(level, level.getBlockState(pos), pos, from, to);
            final BlockPos below = pos.below();
            final Vec3 overhang = hitOverhang(level, level.getBlockState(below), below, from, to, ignoredAltarPos, null);
            return isEarlier(from, overhang, hit) ? overhang : hit;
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
        final StepResult result = traceSegment(serverLevel, from, to, sourceAltarPos, ignoredTankPos);
        switch (result.kind) {
            case TANK -> {
                if (result.tank != null) {
                    final int filled = result.tank.fill(new FluidStack(ManaFluids.VOID.source.get(), manaAmount),
                            IFluidHandler.FluidAction.EXECUTE);
                    final BlockPos hitTankPos = result.tank.getBlockPos();
                    final double lidX = hitTankPos.getX() + 0.5d;
                    final double lidY = hitTankPos.getY() + TANK_LID_TOP_Y_OFFSET;
                    final double lidZ = hitTankPos.getZ() + 0.5d;
                    if (filled > 0) {
                        manaAmount -= filled;
                        // 仅在实际吸收到魔力时在储罐盖子上方播放汇聚粒子。
                        serverLevel.sendParticles(new VoidAbsorptionOptions(lidX, lidY, lidZ),
                                lidX, lidY + 0.42d, lidZ, 12, 0.32d, 0.16d, 0.32d, 0.0d);
                    }
                    if (manaAmount > 0) {
                        final Vec3 redirectOrigin = new Vec3(lidX, lidY + 0.05d, lidZ);
                        final VoidManaTankBlockEntity nextTank = AltarSacrificeEvents.resolveRedirectTarget(
                                serverLevel, sourceAltarPos, hitTankPos, redirectOrigin);
                        if (nextTank != null) {
                            this.ignoredTankPos = hitTankPos.immutable();
                            this.targetTankPos = nextTank.getBlockPos().immutable();
                            setPos(redirectOrigin.x, redirectOrigin.y, redirectOrigin.z);
                            final Vec3 delta = tankTarget(this.targetTankPos).subtract(redirectOrigin);
                            final Vec3 dir = delta.lengthSqr() > 1.0E-6d ? delta.normalize() : new Vec3(0.0d, 1.0d, 0.0d);
                            setDeltaMovement(dir.scale(SPEED));
                            this.hurtMarked = true;
                            return;
                        }
                        final Vec3 hit = result.hitPos != null ? result.hitPos : new Vec3(lidX, lidY, lidZ);
                        setPos(hit.x, hit.y, hit.z);
                        spawnDissipateParticles(serverLevel, hit, 8, 0.25d);
                        discard();
                        return;
                    }
                    setPos(lidX, lidY, lidZ);
                }
                discard();
            }
            case BLOCKED -> {
                final Vec3 hit = result.hitPos != null ? result.hitPos : to;
                setPos(hit.x, hit.y, hit.z);
                spawnDissipateParticles(serverLevel, hit, 10, 0.28d);
                discard();
            }
            case UNLOADED -> {
                // 目标区块暂未加载时原地暂停等待恢复，避免跨区块边界瞬时吞魔（仍受 MAX_LIFETIME_TICKS 兜底）。
            }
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
     * 沿本刻位移段生成献祭台同款 {@code thekerllos:void_absorption} 放大线型轨迹粒子：
     * 所有轨迹微粒严格落在献祭台物品到储罐盖子的直线上并沿飞行方向顺滑推进，形成清晰饱满的线型魔力流束。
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

            // 严格贴合轴线的放大线型轨迹：目标点位于轴线前方 0.50 格，粒子沿直线滑行约 8 刻后消散。
            final VoidAbsorptionOptions lineTarget = new VoidAbsorptionOptions(
                    px + dir.x * 0.50d, py + dir.y * 0.50d, pz + dir.z * 0.50d, LINE_PARTICLE_SCALE);
            level().addParticle(lineTarget, px, py, pz, 0.0d, 0.0d, 0.0d);
        }

        // 前端脉冲光头：位于直线当前头部，略大于轨迹粒子以突出物理脉冲弹头。
        final VoidAbsorptionOptions headTarget = new VoidAbsorptionOptions(
                end.x + dir.x * 0.28d, end.y + dir.y * 0.28d, end.z + dir.z * 0.28d, HEAD_PARTICLE_SCALE);
        level().addParticle(headTarget, end.x, end.y, end.z, 0.0d, 0.0d, 0.0d);
    }

    private static void spawnDissipateParticles(final ServerLevel level, final Vec3 pos,
                                                final int count, final double spread) {
        level.sendParticles(new VoidAbsorptionOptions(pos.x, pos.y, pos.z),
                pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0d);
    }

    /**
     * 沿 {@code from -> to} 逐格遍历体素碰撞箱：
     * 跳过发射源献祭台自身及改道前的刚命中储罐；命中虚无魔力储罐返回 {@link StepKind#TANK}；
     * 命中其余实体方块碰撞箱返回 {@link StepKind#BLOCKED}。
     */
    private static StepResult traceSegment(final ServerLevel level, final Vec3 from, final Vec3 to,
                                           @Nullable final BlockPos ignoredAltarPos,
                                           @Nullable final BlockPos ignoredTankPos) {
        return BlockGetter.traverseBlocks(from, to, null, (unused, pos) -> {
            final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                return StepResult.UNLOADED;
            }
            final Vec3 hit = pos.equals(ignoredAltarPos) || pos.equals(ignoredTankPos) ? null
                    : hitBlock(level, chunk.getBlockState(pos), pos, from, to);
            final BlockPos below = pos.below();
            final Vec3 overhang = hitOverhang(level, chunk.getBlockState(below), below, from, to,
                    ignoredAltarPos, ignoredTankPos);
            if (isEarlier(from, overhang, hit)) {
                return StepResult.blocked(overhang);
            }
            if (hit == null) {
                return null;
            }
            final BlockEntity be = chunk.getBlockEntities().get(pos);
            return be instanceof VoidManaTankBlockEntity tank ? StepResult.tank(tank, hit) : StepResult.blocked(hit);
        }, unused -> StepResult.CLEAR);
    }

    @Nullable
    private static Vec3 hitBlock(final Level level, final BlockState state, final BlockPos pos,
                                 final Vec3 from, final Vec3 to) {
        return state.isAir() ? null : intersectShape(state.getCollisionShape(level, pos), pos, from, to);
    }

    /** 栅栏与墙的碰撞箱可延伸到正上方的方格。只检查延伸部分，避免重复命中下格。 */
    @Nullable
    private static Vec3 hitOverhang(final Level level, final BlockState state, final BlockPos pos,
                                    final Vec3 from, final Vec3 to, @Nullable final BlockPos ignoredAltarPos,
                                    @Nullable final BlockPos ignoredTankPos) {
        if (!state.hasLargeCollisionShape() || pos.equals(ignoredAltarPos) || pos.equals(ignoredTankPos)) {
            return null;
        }
        final VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) <= 1.0d) {
            return null;
        }
        final VoxelShape extension = net.minecraft.world.phys.shapes.Shapes.join(
                shape, net.minecraft.world.phys.shapes.Shapes.box(0.0d, 1.0d, 0.0d, 1.0d, 2.0d, 1.0d),
                net.minecraft.world.phys.shapes.BooleanOp.AND);
        return intersectShape(extension, pos, from, to);
    }

    private static boolean isEarlier(final Vec3 origin, @Nullable final Vec3 candidate, @Nullable final Vec3 hit) {
        return candidate != null && (hit == null || origin.distanceToSqr(candidate) < origin.distanceToSqr(hit));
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
        this.ignoredTankPos = tag.contains(TAG_IGNORED_TANK, Tag.TAG_LONG)
                ? BlockPos.of(tag.getLong(TAG_IGNORED_TANK)) : null;
        this.ageTicks = Math.max(0, tag.getInt(TAG_AGE));
        this.traveledDistance = Math.max(0.0d, tag.getDouble(TAG_TRAVELED));
        // 防御性兜底：常规存档已由 Entity.load 恢复 Motion；若通过 /summon 等缺省速度加载则按目标重算速度。
        if (getDeltaMovement().lengthSqr() < 1.0E-8d && targetTankPos != null) {
            final Vec3 delta = tankTarget(targetTankPos).subtract(position());
            if (delta.lengthSqr() > 1.0E-6d) {
                setDeltaMovement(delta.normalize().scale(SPEED));
            }
        }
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
        if (ignoredTankPos != null) {
            tag.putLong(TAG_IGNORED_TANK, ignoredTankPos.asLong());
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
