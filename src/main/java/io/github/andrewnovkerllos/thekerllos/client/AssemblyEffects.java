// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import team.lodestar.lodestone.systems.particle.SimpleParticleOptions;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;
import team.lodestar.lodestone.systems.particle.world.behaviors.LodestoneParticleBehavior;
import team.lodestar.lodestone.systems.particle.world.behaviors.components.LodestoneBehaviorComponent;
import team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType;

import java.util.LinkedHashMap;

/**
 * 衍构装配阵客户端光场渲染：一个阵共用一个 Lodestone 粒子实例，在同一粒子批次绘制完整光场。
 * 常驻光场（双层反向方形法阵与顶部四边正弦波）与本源/虚无仪式阵保持完全一致的平滑淡入淡出节奏
 * （成型后 20 刻平滑淡入并伴随 0.88→1.0 舒展缩放，失成型或拆台后 16 刻平滑淡出，中途补齐可无缝淡回）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class AssemblyEffects implements LodestoneBehaviorComponent, LodestoneParticleBehavior {
    private static final LinkedHashMap<BlockPos, AssemblyEffects> FIELDS = new LinkedHashMap<>();
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID,
            "textures/particle/assembly_field.png");
    /** 与本源/虚无仪式阵对齐：客户端每 5 刻复检一次结构完整度，拆块后无需等待服务端 20 刻轮询即可立即转入平滑淡出。 */
    private static final long STRUCTURE_CHECK_INTERVAL_TICKS = 5L;
    /** 与本源/虚无仪式阵对齐：成型后平滑淡入时长（1.0 秒 = 20 刻）。 */
    private static final float FADE_IN_TICKS = 20.0f;
    /** 与本源/虚无仪式阵对齐：失成型或拆台后平滑淡出时长（0.8 秒 = 16 刻）。 */
    private static final float FADE_OUT_TICKS = 16.0f;
    /** 超过该刻数未收到 clientTick 刷新即视为失成型或中心台被破坏，转入平滑淡出。 */
    private static final long STALE_TIMEOUT_TICKS = 2L;
    private static final int MAX_ACTIVE_FIELDS = 64;

    private static LodestoneWorldParticleType.Factory factory;
    private static ClientLevel activeLevel;

    private LodestoneWorldParticle particle;
    private Matrix4f pose;
    private final double[] heights = new double[97];
    private static final int[][] TOP = {{-6,-6},{6,-6},{6,6},{-6,6}};
    private static final int[] COLORS = {0x22e2a2,0x000080,0xe33d3d};

    private static int mix(int a, int b, float t) {
        int r = Math.round((a>>16)*(1-t)+(b>>16)*t);
        int g = Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int blue = Math.round((a&255)*(1-t)+(b&255)*t);
        return r<<16 | g<<8 | blue;
    }

    private static int ringColor(float age) {
        int index = (int)(age/20)%3;
        float t = Math.max(0,(age%20-14)/6);
        return mix(COLORS[index],COLORS[(index+1)%3],t*t*(3-2*t));
    }

    private static final int[][] CORES = {{-4,-3},{-3,-4},{3,-4},{4,-3},{4,3},{3,4},{-3,4},{-4,3}};
    private AssemblyEntity tile;
    private final BlockPos pos;
    private final Vec3 center;
    private long lastTickTime;
    private long lastStepTime;
    private long lastStructureCheckTime = Long.MIN_VALUE;
    private boolean clientStructureFormed = true;
    private float prevFade;
    private float fade;
    private boolean targetFormed;

    private VertexConsumer buffer;
    private double x, y, z;
    private float u, v;
    private float time;
    private final org.joml.Vector3f right = new org.joml.Vector3f();
    private final org.joml.Vector3f up = new org.joml.Vector3f();

    private AssemblyEffects(AssemblyEntity tile, long now) {
        this.tile = tile;
        this.pos = tile.getBlockPos().immutable();
        this.center = Vec3.atBottomCenterOf(this.pos);
        this.lastTickTime = now;
        this.lastStepTime = now;
        this.prevFade = 0.0f;
        this.fade = 0.0f;
        this.targetFormed = true;
    }

    private void stepTo(long now) {
        if (now == this.lastStepTime) {
            return;
        }
        if (now < this.lastStepTime) {
            this.lastStepTime = now;
            this.prevFade = this.fade;
            return;
        }
        final long delta = Math.min(now - this.lastStepTime, 20L);
        final float stepPerTick = this.targetFormed ? (1.0f / FADE_IN_TICKS) : (-1.0f / FADE_OUT_TICKS);
        final float beforeLastTick = Mth.clamp(this.fade + stepPerTick * (delta - 1L), 0.0f, 1.0f);
        this.prevFade = beforeLastTick;
        this.fade = Mth.clamp(beforeLastTick + stepPerTick, 0.0f, 1.0f);
        this.lastStepTime = now;
    }

    private float easedFade(float partialTick) {
        final float linear = Mth.lerp(Mth.clamp(partialTick, 0.0f, 1.0f), this.prevFade, this.fade);
        return linear * linear * (3.0f - 2.0f * linear);
    }

    private boolean isFinishedFadingOut() {
        return !this.targetFormed && this.fade <= 0.0f && this.prevFade <= 0.0f;
    }

    private static void ensureLevel(ClientLevel level) {
        if (activeLevel != level) {
            activeLevel = level;
            FIELDS.clear();
        }
    }

    public static LodestoneWorldParticleType.Factory provider(SpriteSet sprites) {
        factory = new LodestoneWorldParticleType.Factory(sprites);
        return factory;
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == activeLevel) {
            FIELDS.clear();
            activeLevel = null;
        }
    }

    @SubscribeEvent
    public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        FIELDS.clear();
        activeLevel = null;
    }

    private void ensureParticle(ClientLevel level) {
        if (factory == null) return;
        if (this.particle != null && this.particle.isAlive()) return;
        var options = WorldParticleBuilder.create(TheKerllos.ASSEMBLY_FIELD, this)
                .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                .setLifetime(200).setFullBrightLighting().enableNoClip().disableCull().getParticleOptions();
        this.particle = (LodestoneWorldParticle) factory.createParticle(options, level, center.x, center.y, center.z, 0, 0, 0);
    }

    public static void tick(AssemblyEntity tile) {
        var mc = Minecraft.getInstance();
        if (factory == null || mc.player == null || !(tile.getLevel() instanceof ClientLevel clientLevel)
                || clientLevel != mc.level) return;
        ensureLevel(clientLevel);
        final long now = clientLevel.getGameTime();
        final BlockPos immutablePos = tile.getBlockPos().immutable();
        var effect = FIELDS.get(immutablePos);
        if (!immutablePos.closerToCenterThan(mc.player.position(), 64)) {
            if (effect != null) {
                effect.targetFormed = false;
                effect.lastTickTime = now;
            }
            return;
        }
        if (effect == null) {
            if (FIELDS.size() >= MAX_ACTIVE_FIELDS) {
                FIELDS.remove(FIELDS.keySet().iterator().next());
            }
            effect = new AssemblyEffects(tile, now);
            FIELDS.put(immutablePos, effect);
        } else if (effect.tile != tile) {
            // 淡出中途原位重建主方块时保留当前 fade 值，无缝平滑淡回。
            effect.tile = tile;
            effect.lastStructureCheckTime = Long.MIN_VALUE;
        }
        if (effect.lastStructureCheckTime == Long.MIN_VALUE
                || now < effect.lastStructureCheckTime
                || now - effect.lastStructureCheckTime >= STRUCTURE_CHECK_INTERVAL_TICKS) {
            effect.lastStructureCheckTime = now;
            if (clientLevel.hasChunksAt(immutablePos.offset(-7, -2, -7), immutablePos.offset(7, 10, 7))) {
                effect.clientStructureFormed = ConstructAssemblyArray.formed(clientLevel, immutablePos);
            } else {
                effect.clientStructureFormed = tile.formed();
            }
        }
        effect.targetFormed = tile.formed() && !tile.isRemoved() && effect.clientStructureFormed;
        effect.lastTickTime = now;
        effect.stepTo(now);
        // 独立推进 Lodestone 粒子，过期在本刻补齐，不等原版粒子队列下一次入队。
        if (effect.particle != null) effect.particle.tick();
        effect.ensureParticle(clientLevel);
    }

    // 和本源/虚无仪式阵同一渲染阶段，保留场景遮挡，光场内部不争写深度。
    @SubscribeEvent
    public static void drawFields(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || FIELDS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        ensureLevel(level);
        if (level == null || mc.player == null || mc.options.particles().get() == ParticleStatus.MINIMAL) return;

        final long now = level.getGameTime();
        FIELDS.values().removeIf(field -> {
            if (!level.hasChunkAt(field.pos)) {
                if (field.particle != null) field.particle.remove();
                return true;
            }
            if (field.tile.isRemoved() || !field.tile.formed()
                    || !field.pos.closerToCenterThan(mc.player.position(), 64)
                    || now < field.lastTickTime || now - field.lastTickTime > STALE_TIMEOUT_TICKS) {
                field.targetFormed = false;
            }
            field.stepTo(now);
            if (field.isFinishedFadingOut()) {
                if (field.particle != null) field.particle.remove();
                return true;
            }
            field.ensureParticle(level);
            return false;
        });
        if (FIELDS.isEmpty()) return;

        final float partialTick = event.getPartialTick();
        boolean anyVisible = false;
        for (var field : FIELDS.values()) {
            if (field.particle != null && field.easedFade(partialTick) > 0.001f) {
                anyVisible = true;
                break;
            }
        }
        if (!anyVisible) return;

        var tess = Tesselator.getInstance();
        var builder = tess.getBuilder();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getRendertypeEyesShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        try {
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (var field : FIELDS.values()) {
                if (field.particle == null || field.easedFade(partialTick) <= 0.001f) continue;
                field.pose = event.getPoseStack().last().pose();
                field.particle.render(builder, event.getCamera(), partialTick);
            }
            tess.end();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    @Override public LodestoneParticleBehavior getBehaviorType() { return this; }
    @Override public LodestoneBehaviorComponent getComponent(LodestoneBehaviorComponent component) { return this; }

    @Override public void tick(LodestoneWorldParticle particle) {
        if (isFinishedFadingOut()) particle.remove();
    }

    @Override public void render(LodestoneWorldParticle particle, VertexConsumer out, Camera camera, float partial) {
        var level = Minecraft.getInstance().level;
        if (level == null || camera.getPosition().distanceToSqr(center) > 4096) return;
        final float fadeFactor = easedFade(partial);
        if (fadeFactor <= 0.001f) return;

        buffer = out;
        x = center.x - camera.getPosition().x;
        y = center.y - camera.getPosition().y;
        z = center.z - camera.getPosition().z;
        u = v = .5F;
        time = level.getGameTime() % 1200 + partial;
        final float scaleEase = Mth.lerp(fadeFactor, 0.88f, 1.0f);
        double angle = time * Math.PI / 300;
        seal(11.35, 4.1 * scaleEase, angle, fadeFactor);
        seal(11.43, 2.46 * scaleEase, -angle * 1.5, fadeFactor);
        for (int i = 0; i < 4; i++) {
            int[] a = TOP[i], b = TOP[(i + 1) % 4];
            wave(a[0], a[1], b[0], b[1], fadeFactor);
        }
        if (!tile.isRemoved() && tile.formed()) {
            if (tile.running()) {
                float age = Math.max(0, level.getGameTime() - tile.startTime() + partial);
                boolean colored = tile.recipe() == AssemblyRecipe.THREE_PHASE;
                int ring = colored ? ringColor(age) : -1;
                for (int i = 0; i < CORES.length; i++) {
                    int[] a = CORES[i], b = CORES[(i + 1) % 8];
                    arc(a[0], a[1], b[0], b[1], 1.04, i, ring, fadeFactor);
                    int channel = AssemblyRecipe.inwardChannel(i, tile.emptyCorner());
                    if (!colored || channel >= 0)
                        arc(a[0], a[1], 0, 0, 1.04, 8 + i, colored ? COLORS[channel] : -1, fadeFactor);
                }
                final int layers = 18;
                for (int i = 0; i < layers; i++) {
                    double phase = (age / 48.0 + (double) i / layers) % 1.0;
                    square(camera, 1.5, 4.0 - phase * (4.0 - .94), 48, .037,
                            Math.round((30 + 220 * (float) phase) * fadeFactor), 0xff432a);
                }
                AssemblyPrint.draw(this, camera, Math.min(1, age / (tile.recipe().duration - 10)), tile.recipe().product);
            }
            if (tile.completionTime() >= 0) {
                float elapsed = level.getGameTime() - tile.completionTime() + partial;
                if (elapsed >= 0 && elapsed < 34) ripple(camera, elapsed);
            }
        }
        buffer = null;
    }

    private void ripple(Camera camera, float elapsed) {
        // 同一条 3×3 边沿依次激起三道波峰，前沿急速推出，随后减速、回落和消散。
        for (int i = 0; i < 3; i++) {
            double t = (elapsed - 5 * i) / 24.0;
            if (t < 0 || t >= 1) continue;
            double fade = 1 - t;
            double radius = 1.5 + (5.5 - i * .65) * (1 - fade * fade);
            double height = 1.09 + (.48 - i * .1) * Math.sin(Math.PI * t) * fade;
            square(camera, radius, height, 128, (.082 - i * .012) * (1 - .45 * t),
                    (int) ((255 - 40 * i) * fade), i == 0 && t < .13 ? 0xffd6a0 : 0xff3828);
        }
    }

    private void square(Camera camera, double radius, double height, int samples, double size, int alpha, int color) {
        if (alpha <= 0) return;
        right.set((float) size, 0, 0).rotate(camera.rotation());
        up.set(0, (float) size, 0).rotate(camera.rotation());
        for (int edge = 0; edge < 4; edge++) {
            var a = TOP[edge];
            var b = TOP[(edge + 1) % 4];
            double ax = a[0] * radius / 6, az = a[1] * radius / 6;
            double bx = b[0] * radius / 6, bz = b[1] * radius / 6;
            line(ax, height, az, bx, height, bz, size * .85, 0xff1018, alpha / 2);
            // 每个拐角只采样一次。固定点数使波向外传播时自然疏开。
            for (int j = 0; j < samples; j++) {
                double t = (double) j / samples;
                double px = ax + (bx - ax) * t, pz = az + (bz - az) * t;
                int rgb = j % 8 == 0 ? 0xffb697 : color;
                point(px - right.x - up.x, height - right.y - up.y, pz - right.z - up.z, rgb, alpha);
                point(px + right.x - up.x, height + right.y - up.y, pz + right.z - up.z, rgb, alpha);
                point(px + right.x + up.x, height + right.y + up.y, pz + right.z + up.z, rgb, alpha);
                point(px - right.x + up.x, height - right.y + up.y, pz - right.z + up.z, rgb, alpha);
            }
        }
    }

    private void seal(double height, double radius, double angle, float fadeFactor) {
        int alpha = Math.round(235 * fadeFactor);
        if (alpha <= 0) return;
        double c = Math.cos(angle) * radius, s = Math.sin(angle) * radius;
        // 已关闭背面剔除，每个法阵只画一次。
        for (int i = 0; i < 4; i++) {
            int dx = i == 0 || i == 3 ? -1 : 1, dz = i < 2 ? -1 : 1;
            vertex(dx * c - dz * s, height, dx * s + dz * c, dx < 0 ? 0 : 1, dz < 0 ? 0 : 1, 0xffffff, alpha);
        }
    }

    private void wave(int ax, int az, int bx, int bz, float fadeFactor) {
        // 每条边三个完整波长，端点平滑收束到錾制砖中心。40 刻前进一个波长。
        int n = heights.length - 1;
        double phase = time * Math.PI / 20;
        double amp = .32 * fadeFactor;
        heights[0] = heights[n] = 9.55;
        for (int i = 1; i < n; i++) {
            double t = (double) i / n;
            double envelope = Math.min(1, 12 * Math.min(t, 1 - t));
            heights[i] = 9.55 + amp * envelope * Math.sin(6 * Math.PI * t - phase);
        }
        // 相邻线段共享截面，外晕、红带和亮芯自外向内绘制。
        double dx = (bx - ax) / (double) n, dz = (bz - az) / (double) n;
        double nx = -dz * (y + 9.55), ny = dz * (x + ax) - dx * (z + az), nz = dx * (y + 9.55);
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < .00001) { ny = 1; length = 1; }
        for (int layer = 0; layer < 3; layer++) {
            int opacity = Math.round((layer == 0 ? 65 : 235) * fadeFactor);
            if (opacity <= 0) continue;
            double width = (layer == 0 ? .115 : layer == 1 ? .047 : .017) / length;
            double rx = nx * width, ry = ny * width, rz = nz * width;
            int color = layer == 0 ? 0xff1018 : layer == 1 ? 0xff2331 : 0xffb9a0;
            for (int i = 0; i < n; i++) {
                double px = ax + i * dx, pz = az + i * dz;
                point(px - rx, heights[i] - ry, pz - rz, color, opacity);
                point(px + dx - rx, heights[i + 1] - ry, pz + dz - rz, color, opacity);
                point(px + dx + rx, heights[i + 1] + ry, pz + dz + rz, color, opacity);
                point(px + rx, heights[i] + ry, pz + rz, color, opacity);
            }
        }
    }

    private void arc(double ax, double az, double bx, double bz, double height, int seed, int color, float fadeFactor) {
        int n = Math.max(5, (int) (Math.hypot(ax - bx, az - bz) * 3));
        line(ax, height, az, bx, height, bz, .076, color < 0 ? 0xff0811 : color, Math.round(80 * fadeFactor));
        line(ax, height, az, bx, height, bz, .028, color < 0 ? 0xff1925 : color, Math.round(226 * fadeFactor));
        double last = 0;
        for (int i = 1; i <= n; i++) {
            double delta = i == n ? 0 : Math.sin(time * Math.PI / 5 + i * 42.23 + seed * 5.3) * .048;
            double a = (i - 1.0) / n, b = (double) i / n;
            line(ax + (bx - ax) * a, height + last, az + (bz - az) * a,
                    ax + (bx - ax) * b, height + delta, az + (bz - az) * b, .012,
                    color < 0 ? 0xffb697 : mix(color, 0xffffff, .42f), Math.round(245 * fadeFactor));
            last = delta;
        }
    }

    private void line(double ax, double ay, double az, double bx, double by, double bz,
                      double width, int color, int alpha) {
        if (alpha <= 0) return;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double nx = dy * (z + az) - dz * (y + ay), ny = dz * (x + ax) - dx * (z + az), nz = dx * (y + ay) - dy * (x + ax);
        double scale = width / Math.max(.0001, Math.sqrt(nx * nx + ny * ny + nz * nz));
        nx *= scale;
        ny *= scale;
        nz *= scale;
        point(ax - nx, ay - ny, az - nz, color, alpha);
        point(bx - nx, by - ny, bz - nz, color, alpha);
        point(bx + nx, by + ny, bz + nz, color, alpha);
        point(ax + nx, ay + ny, az + nz, color, alpha);
    }

    void point(double dx, double dy, double dz, int rgb, int alpha) {
        vertex(dx, dy, dz, u, v, rgb, alpha);
    }

    private void vertex(double dx, double dy, double dz, float tu, float tv, int rgb, int alpha) {
        buffer.vertex(pose, (float) (x + dx), (float) (y + dy), (float) (z + dz))
                .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha).uv(tu, tv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
}
