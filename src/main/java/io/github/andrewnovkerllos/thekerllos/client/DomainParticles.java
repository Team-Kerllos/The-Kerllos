// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.logging.LogUtils;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import io.github.andrewnovkerllos.thekerllos.network.DomainSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded client-only simulation; absolute world time prevents resync from restarting a domain. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class DomainParticles {
    private static final int MAX_DOMAINS = 32;
    private static final double DOMAIN_VIEW_DISTANCE_SQUARED = 96.0d * 96.0d;
    private static final double PARTICLE_VIEW_DISTANCE_SQUARED = 64.0d * 64.0d;
    private static final double ROTATION_PER_TICK = 0.016d;
    /** 侧壁微粒沿圆柱切线的缓慢旋绕速度（格/刻），与地面符文旋转方向协调。 */
    private static final double TANGENTIAL_DRIFT_SPEED = 0.016d;
    /** 侧壁换色富集池粒子向上悬浮速度区间（格/刻）。 */
    private static final double FLOAT_UP_MIN_SPEED = 0.065d;
    private static final double FLOAT_UP_EXTRA_SPEED = 0.085d;
    /**
     * 叠乘在植物绿富集池贴图上的多层次绿调染色，保证侧壁呈自然植翠层次且每组 dot(rgb,rgb) > 1.0
     * （避免 Oculus/Complementary 将半透明粒子误判为营火烟雾折减透明度）。
     */
    private static final float[][] FOLIAGE_TINTS = {
            {0.70f, 1.00f, 0.72f},
            {0.82f, 1.00f, 0.78f},
            {0.92f, 1.00f, 0.85f},
            {1.00f, 1.00f, 0.94f},
    };
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean warnedAboutSprite;
    private static final Map<UUID, DomainSyncPacket> DOMAINS = new LinkedHashMap<>();
    private static final List<DomainSyncPacket> VISIBLE = new ArrayList<>(MAX_DOMAINS);
    private static ClientLevel currentLevel;
    /** 客户端主线程同步传递扩散上下文，使扩散期边界粒子紧随地面法阵外环自中心同步向外推进。 */
    @Nullable
    private static DomainSyncPacket spawningDomain;
    private static double spawningAngle;
    private static double spawningRadialJitter;

    private DomainParticles() {
    }

    /** 由 {@code TheKerllos.ClientModEvents} 统一调用，注册古植之心侧壁换色富集池粒子。 */
    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.DOMAIN_WALL.get(),
                sprites -> (type, level, x, y, z, vx, vy, vz) -> {
                    final DomainWallParticle particle = new DomainWallParticle(
                            level, x, y, z, vx, vy, vz, sprites,
                            spawningDomain, spawningAngle, spawningRadialJitter);
                    if (!particle.hasSprite()) {
                        if (!warnedAboutSprite) {
                            warnedAboutSprite = true;
                            LOGGER.warn("domain_wall particle has no sprite; "
                                    + "check assets/thekerllos/particles/domain_wall.json");
                        }
                        return null;
                    }
                    return particle;
                });
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        private ClientSetup() {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event) {
            event.enqueueWork(() -> DomainNetwork.setClientReceiver(packet -> {
                DomainParticles.accept(packet);
                DomainSigilRenderer.accept(packet);
            }));
        }
    }

    public static void accept(final DomainSyncPacket packet) {
        final ClientLevel level = Minecraft.getInstance().level;
        ensureLevel(level);
        if (level == null || !level.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (packet.duration() == 0) {
            DOMAINS.remove(packet.id());
            return;
        }
        if (!valid(packet) || level.getGameTime() - packet.startTime() >= packet.duration()
                || packet.startTime() - level.getGameTime() > 300) {
            return;
        }
        if (!DOMAINS.containsKey(packet.id()) && DOMAINS.size() >= MAX_DOMAINS) {
            DOMAINS.remove(DOMAINS.keySet().iterator().next());
        }
        DOMAINS.put(packet.id(), packet);
    }

    private static boolean valid(final DomainSyncPacket packet) {
        return Double.isFinite(packet.center().x) && Double.isFinite(packet.center().y)
                && Double.isFinite(packet.center().z)
                && Math.abs(packet.center().x) <= 30_000_000 && Math.abs(packet.center().z) <= 30_000_000
                && Math.abs(packet.center().y) <= 30_000_000
                && packet.duration() > 0 && packet.duration() <= 6000
                && Float.isFinite(packet.radius()) && packet.radius() > 0 && packet.radius() <= 128
                && Float.isFinite(packet.height()) && packet.height() > 0 && packet.height() <= 50
                && packet.expandTicks() > 0 && packet.expandTicks() <= packet.duration();
    }

    @SubscribeEvent
    public static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        ensureLevel(level);
        if (level == null || minecraft.isPaused()) {
            return;
        }
        final long now = level.getGameTime();
        DOMAINS.values().removeIf(domain -> now - domain.startTime() >= domain.duration());
        final Entity camera = minecraft.getCameraEntity();
        if (camera == null || DOMAINS.isEmpty()) {
            return;
        }
        VISIBLE.clear();
        for (final DomainSyncPacket domain : DOMAINS.values()) {
            if (camera.distanceToSqr(domain.center().x, domain.center().y + domain.height() * 0.5d,
                    domain.center().z) <= DOMAIN_VIEW_DISTANCE_SQUARED) {
                VISIBLE.add(domain);
            }
        }
        if (VISIBLE.isEmpty()) {
            return;
        }
        final ParticleStatus setting = minecraft.options.particles().get();
        // 控量防挤占原版 16384 全局半透明粒子上限与光影掉帧，同时配合稍大微粒维持植翠幕墙观感。
        final int budget = setting == ParticleStatus.ALL ? 180 : setting == ParticleStatus.DECREASED ? 80 : 16;
        final int maxPerDomain = setting == ParticleStatus.ALL ? 56 : setting == ParticleStatus.DECREASED ? 32 : 4;
        final int perDomain = Math.min(maxPerDomain, Math.max(1, budget / VISIBLE.size()));
        int remaining = budget;
        // Rotate priority when many domains compete for the minimal particle budget.
        final int first = (int) Math.floorMod(now, (long) VISIBLE.size());
        for (int index = 0; index < VISIBLE.size() && remaining > 0; index++) {
            final DomainSyncPacket domain = VISIBLE.get((first + index) % VISIBLE.size());
            final int count = Math.min(perDomain, remaining);
            render(level, camera, domain, now, count);
            remaining -= count;
        }
        VISIBLE.clear();
    }

    private static void render(final ClientLevel level, final Entity camera, final DomainSyncPacket domain,
                               final long now, final int count) {
        final long age = Math.max(0L, now - domain.startTime());
        final int expandTicks = Math.max(1, domain.expandTicks());
        final boolean expanding = age < expandTicks;
        final double progress = Math.min(1.0d, age / (double) expandTicks);
        final double radius = domain.radius() * progress;
        final double rotation = age * ROTATION_PER_TICK;
        final double angleStep = Math.PI * 2.0d / count;
        // 扩散期从施法者身周逐步升展至完整幕墙高度，视觉上与地面法阵自中心向外扩张融为一体。
        final double activeHeight = expanding
                ? domain.height() * (0.28d + 0.72d * progress)
                : domain.height();
        for (int i = 0; i < count; i++) {
            final double angle = rotation + i * angleStep + (level.random.nextDouble() - 0.5d) * angleStep * 0.75d;
            final double radialJitter = (level.random.nextDouble() - 0.5d) * 0.35d;
            final double r = Math.max(0.15d, radius + radialJitter);
            final double x = domain.center().x + Math.cos(angle) * r;
            final double yOffset;
            if (expanding && (i & 1) == 0) {
                // 扩散期半数粒子贴近地面与视线层（0~10 格），确保法阵外沿推进幕墙清晰可见。
                yOffset = level.random.nextDouble() * Math.min(10.0d, activeHeight);
            } else {
                yOffset = level.random.nextDouble() * activeHeight;
            }
            final double y = domain.center().y + yOffset;
            final double z = domain.center().z + Math.sin(angle) * r;
            if (camera.distanceToSqr(x, y, z) > PARTICLE_VIEW_DISTANCE_SQUARED) {
                continue;
            }
            final double vx = -Math.sin(angle) * TANGENTIAL_DRIFT_SPEED;
            final double vy = FLOAT_UP_MIN_SPEED + level.random.nextDouble() * FLOAT_UP_EXTRA_SPEED;
            final double vz = Math.cos(angle) * TANGENTIAL_DRIFT_SPEED;
            if (expanding) {
                spawningDomain = domain;
                spawningAngle = angle;
                spawningRadialJitter = radialJitter;
            }
            try {
                level.addParticle(TheKerllos.DOMAIN_WALL.get(), true, x, y, z, vx, vy, vz);
            } finally {
                spawningDomain = null;
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() == currentLevel) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void ensureLevel(final ClientLevel level) {
        if (level != currentLevel) {
            clear();
            currentLevel = level;
        }
    }

    private static void clear() {
        DOMAINS.clear();
        VISIBLE.clear();
        currentLevel = null;
    }

    /**
     * 古植之心侧壁向上悬浮微粒：沿用富集池粒子造型并换色为植翠绿；
     * 扩散期内紧随地面法阵外环自施法者中心同步向外推移，抵达最终半径后无缝转为平稳旋升幕墙。
     */
    private static final class DomainWallParticle extends TextureSheetParticle {
        private final float baseQuadSize;
        private final float swayPhase;
        private final float swaySpeed;
        private final double domainCenterX;
        private final double domainCenterZ;
        private final long domainStartTime;
        private final int domainExpandTicks;
        private final double domainRadius;
        private final double radialJitter;
        private double orbitAngle;
        private boolean expanding;
        private boolean spriteReady;

        private DomainWallParticle(final ClientLevel level, final double x, final double y, final double z,
                                   final double vx, final double vy, final double vz, final SpriteSet sprites,
                                   @Nullable final DomainSyncPacket domain,
                                   final double initialAngle, final double radialJitter) {
            // 使用 4 参构造避免原版 Particle 构造器把传入速度随机打散向下。
            super(level, x, y, z);
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.gravity = 0.0f;
            this.friction = 0.992f;
            this.hasPhysics = false;
            this.lifetime = 30 + this.random.nextInt(19);
            this.baseQuadSize = 0.21f + this.random.nextFloat() * 0.13f;
            this.quadSize = this.baseQuadSize * 0.6f;
            this.swayPhase = this.random.nextFloat() * Mth.TWO_PI;
            this.swaySpeed = 0.16f + this.random.nextFloat() * 0.10f;
            if (domain != null) {
                this.domainCenterX = domain.center().x;
                this.domainCenterZ = domain.center().z;
                this.domainStartTime = domain.startTime();
                this.domainExpandTicks = Math.max(1, domain.expandTicks());
                this.domainRadius = domain.radius();
                this.radialJitter = radialJitter;
                this.orbitAngle = initialAngle;
                this.expanding = level.getGameTime() - this.domainStartTime < this.domainExpandTicks;
            } else {
                this.domainCenterX = 0.0d;
                this.domainCenterZ = 0.0d;
                this.domainStartTime = 0L;
                this.domainExpandTicks = 1;
                this.domainRadius = 0.0d;
                this.radialJitter = 0.0d;
                this.orbitAngle = 0.0d;
                this.expanding = false;
            }
            final float[] tint = FOLIAGE_TINTS[this.random.nextInt(FOLIAGE_TINTS.length)];
            this.setColor(tint[0], tint[1], tint[2]);
            this.setAlpha(0.15f);
            try {
                this.pickSprite(sprites);
                this.spriteReady = this.sprite != null;
            } catch (final RuntimeException e) {
                this.spriteReady = false;
            }
        }

        boolean hasSprite() {
            return this.spriteReady;
        }

        @Override
        public void tick() {
            if (!this.spriteReady) {
                remove();
                return;
            }
            if (this.expanding) {
                final long nextAge = (this.level.getGameTime() - this.domainStartTime) + 1L;
                final double nextProgress = Math.min(1.0d, Math.max(0.0d, nextAge / (double) this.domainExpandTicks));
                final double targetR = Math.max(0.15d, this.domainRadius * nextProgress + this.radialJitter);
                this.orbitAngle += ROTATION_PER_TICK;
                final double nextX = this.domainCenterX + Math.cos(this.orbitAngle) * targetR;
                final double nextZ = this.domainCenterZ + Math.sin(this.orbitAngle) * targetR;
                // 在 super.tick() 之前设定本刻目标位移，使帧间 partialTick 插值与地面法阵扩张半径逐帧精确对齐。
                this.xd = nextX - this.x;
                this.zd = nextZ - this.z;
                super.tick();
                if (nextAge >= this.domainExpandTicks) {
                    this.expanding = false;
                    this.xd = -Math.sin(this.orbitAngle) * TANGENTIAL_DRIFT_SPEED;
                    this.zd = Math.cos(this.orbitAngle) * TANGENTIAL_DRIFT_SPEED;
                }
            } else {
                super.tick();
                // 柔和的悬浮摆动，让垂直上升的微粒呈现自然灵动感。
                final float phase = this.swayPhase + this.age * this.swaySpeed;
                this.xd += Mth.cos(phase) * 0.0018d;
                this.zd += Mth.sin(phase) * 0.0018d;
            }

            final float lifeRatio = (float) this.age / (float) Math.max(1, this.lifetime);
            final float fadeIn = Mth.clamp(this.age / 6.0f, 0.0f, 1.0f);
            final float fadeOut = Mth.clamp((this.lifetime - this.age) / 10.0f, 0.0f, 1.0f);
            this.setAlpha(0.92f * fadeIn * fadeOut);
            this.quadSize = this.baseQuadSize * (0.75f + 0.35f * Mth.sin(lifeRatio * Mth.PI));
        }

        @Override
        protected int getLightColor(final float partialTick) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
