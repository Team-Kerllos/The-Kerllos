// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import team.lodestar.lodestone.systems.particle.SimpleParticleOptions;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;
import team.lodestar.lodestone.systems.particle.world.behaviors.LodestoneParticleBehavior;
import team.lodestar.lodestone.systems.particle.world.behaviors.components.LodestoneBehaviorComponent;

import java.util.HashMap;

/** 一个阵共用一个 Lodestone 粒子实例，在同一粒子批次绘制完整光场。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class AssemblyEffects implements LodestoneBehaviorComponent, LodestoneParticleBehavior {
    private static final HashMap<BlockPos, AssemblyEffects> FIELDS = new HashMap<>();
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID,
            "textures/particle/assembly_field.png");
    private static LodestoneWorldParticleType.Factory factory;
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
    private final AssemblyEntity tile;
    private final Vec3 center;
    private VertexConsumer buffer;
    private double x, y, z;
    private float u, v;
    private float time;
    private final org.joml.Vector3f right = new org.joml.Vector3f();
    private final org.joml.Vector3f up = new org.joml.Vector3f();

    private AssemblyEffects(AssemblyEntity tile) {
        this.tile = tile;
        center = Vec3.atBottomCenterOf(tile.getBlockPos());
    }

    public static LodestoneWorldParticleType.Factory provider(SpriteSet sprites) {
        factory = new LodestoneWorldParticleType.Factory(sprites);
        return factory;
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) FIELDS.clear();
    }

    public static void tick(AssemblyEntity tile) {
        var mc = Minecraft.getInstance();
        if (factory == null || mc.player == null || tile.getLevel() != mc.level
                || !tile.getBlockPos().closerToCenterThan(mc.player.position(), 64)) return;
        var effect = FIELDS.get(tile.getBlockPos());
        if (effect == null || effect.tile != tile) {
            effect = new AssemblyEffects(tile);
            FIELDS.put(tile.getBlockPos(), effect);
        }
        // 独立推进 Lodestone 粒子，过期在本刻补齐，不等原版粒子队列下一次入队。
        if (effect.particle != null) effect.particle.tick();
        if (effect.particle != null && effect.particle.isAlive()) return;
        var options = WorldParticleBuilder.create(TheKerllos.ASSEMBLY_FIELD, effect)
                .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                .setLifetime(200).setFullBrightLighting().enableNoClip().disableCull().getParticleOptions();
        var p = effect.center;
        effect.particle = (LodestoneWorldParticle) factory.createParticle(options, mc.level, p.x, p.y, p.z, 0, 0, 0);
    }

    // 和本源仪式阵同一渲染阶段，保留场景遮挡，光场内部不争写深度。
    @SubscribeEvent
    public static void drawFields(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || FIELDS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        FIELDS.values().removeIf(field -> field.tile.isRemoved() || !field.tile.formed()
                || field.tile.getLevel() != mc.level || mc.player == null
                || !field.tile.getBlockPos().closerToCenterThan(mc.player.position(), 64));
        if (FIELDS.isEmpty()) return;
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
                if (field.particle == null) continue;
                field.pose = event.getPoseStack().last().pose();
                field.particle.render(builder, event.getCamera(), event.getPartialTick());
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
        if (!tile.formed() || tile.isRemoved()) particle.remove();
    }

    @Override public void render(LodestoneWorldParticle particle, VertexConsumer out, Camera camera, float partial) {
        var level = tile.getLevel();
        if (level == null || tile.isRemoved() || !tile.formed() || camera.getPosition().distanceToSqr(center) > 4096) return;
        buffer = out;
        x = center.x - camera.getPosition().x;
        y = center.y - camera.getPosition().y;
        z = center.z - camera.getPosition().z;
        u = v = .5F;
        time = level.getGameTime()%1200 + partial;
        double angle = time * Math.PI / 300;
        seal(11.35, 4.1, angle);
        seal(11.43, 2.46, -angle*1.5);
        for (int i = 0; i < 4; i++) {
            int[] a = TOP[i], b = TOP[(i+1)%4];
            wave(a[0], a[1], b[0], b[1]);
        }
        if (tile.running()) {
            float age = Math.max(0, level.getGameTime() - tile.startTime() + partial);
            boolean colored = tile.recipe()==AssemblyRecipe.THREE_PHASE;
            int ring = colored ? ringColor(age) : -1;
            for (int i = 0; i < CORES.length; i++) {
                int[] a = CORES[i], b = CORES[(i+1)%8];
                arc(a[0], a[1], b[0], b[1], 1.04, i,ring);
                int channel = AssemblyRecipe.inwardChannel(i,tile.emptyCorner());
                if (!colored || channel>=0)
                    arc(a[0], a[1], 0, 0, 1.04, 8+i,colored ? COLORS[channel] : -1);
            }
            final int layers = 18;
            for (int i = 0; i < layers; i++) {
                double phase = (age / 48.0 + (double)i / layers) % 1.0;
                square(camera, 1.5, 4.0 - phase*(4.0 - .94), 48, .037, (int)(30+220*phase), 0xff432a);
            }
            AssemblyPrint.draw(this,camera,Math.min(1,age/(tile.recipe().duration-10)),tile.recipe().product);
        }
        if (tile.completionTime() >= 0) {
            float elapsed = level.getGameTime() - tile.completionTime() + partial;
            if (elapsed >= 0 && elapsed < 34) ripple(camera, elapsed);
        }
        buffer = null;
    }

    private void ripple(Camera camera, float elapsed) {
        // 同一条 3×3 边沿依次激起三道波峰，前沿急速推出，随后减速、回落和消散。
        for (int i = 0; i < 3; i++) {
            double t = (elapsed - 5*i)/24.0;
            if (t < 0 || t >= 1) continue;
            double fade = 1-t;
            double radius = 1.5 + (5.5-i*.65)*(1-fade*fade);
            double height = 1.09 + (.48-i*.1)*Math.sin(Math.PI*t)*fade;
            square(camera, radius, height, 128, (.082-i*.012)*(1-.45*t),
                    (int)((255-40*i)*fade), i == 0 && t < .13 ? 0xffd6a0 : 0xff3828);
        }
    }

    private void square(Camera camera, double radius, double height, int samples, double size, int alpha, int color) {
        right.set((float)size,0,0).rotate(camera.rotation());
        up.set(0,(float)size,0).rotate(camera.rotation());
        for (int edge = 0; edge < 4; edge++) {
            var a = TOP[edge];
            var b = TOP[(edge+1)%4];
            double ax = a[0]*radius/6, az = a[1]*radius/6;
            double bx = b[0]*radius/6, bz = b[1]*radius/6;
            line(ax, height, az, bx, height, bz, size*.85, 0xff1018, alpha/2);
            // 每个拐角只采样一次。固定点数使波向外传播时自然疏开。
            for (int j = 0; j < samples; j++) {
                double t = (double)j/samples;
                double px = ax+(bx-ax)*t, pz = az+(bz-az)*t;
                int rgb = j%8 == 0 ? 0xffb697 : color;
                point(px-right.x-up.x,height-right.y-up.y,pz-right.z-up.z,rgb,alpha);
                point(px+right.x-up.x,height+right.y-up.y,pz+right.z-up.z,rgb,alpha);
                point(px+right.x+up.x,height+right.y+up.y,pz+right.z+up.z,rgb,alpha);
                point(px-right.x+up.x,height-right.y+up.y,pz-right.z+up.z,rgb,alpha);
            }
        }
    }

    private void seal(double height, double radius, double angle) {
        double c = Math.cos(angle)*radius, s = Math.sin(angle)*radius;
        // 已关闭背面剔除，每个法阵只画一次。
        for (int i = 0; i < 4; i++) {
            int dx = i==0 || i==3 ? -1 : 1, dz = i<2 ? -1 : 1;
            vertex(dx*c-dz*s, height, dx*s+dz*c, dx<0 ? 0 : 1, dz<0 ? 0 : 1, 0xffffff, 235);
        }
    }

    private void wave(int ax, int az, int bx, int bz) {
        // 每条边三个完整波长，端点平滑收束到錾制砖中心。40 刻前进一个波长。
        int n = heights.length - 1;
        double phase = time * Math.PI / 20;
        heights[0] = heights[n] = 9.55;
        for (int i = 1; i < n; i++) {
            double t = (double)i/n;
            double envelope = Math.min(1, 12 * Math.min(t, 1-t));
            heights[i] = 9.55 + .32 * envelope * Math.sin(6*Math.PI*t - phase);
        }
        // 相邻线段共享截面，外晕、红带和亮芯自外向内绘制。
        double dx = (bx-ax)/(double)n, dz = (bz-az)/(double)n;
        double nx = -dz*(y+9.55), ny = dz*(x+ax)-dx*(z+az), nz = dx*(y+9.55);
        double length = Math.sqrt(nx*nx+ny*ny+nz*nz);
        if (length < .00001) { ny = 1; length = 1; }
        for (int layer = 0; layer < 3; layer++) {
            double width = (layer == 0 ? .115 : layer == 1 ? .047 : .017)/length;
            double rx = nx*width, ry = ny*width, rz = nz*width;
            int color = layer == 0 ? 0xff1018 : layer == 1 ? 0xff2331 : 0xffb9a0;
            int opacity = layer == 0 ? 65 : 235;
            for (int i = 0; i < n; i++) {
                double px = ax+i*dx, pz = az+i*dz;
                point(px-rx,heights[i]-ry,pz-rz,color,opacity);
                point(px+dx-rx,heights[i+1]-ry,pz+dz-rz,color,opacity);
                point(px+dx+rx,heights[i+1]+ry,pz+dz+rz,color,opacity);
                point(px+rx,heights[i]+ry,pz+rz,color,opacity);
            }
        }
    }

    private void arc(double ax, double az, double bx, double bz, double height, int seed, int color) {
        int n = Math.max(5, (int)(Math.hypot(ax-bx, az-bz)*3));
        line(ax, height, az, bx, height, bz, .076, color<0 ? 0xff0811 : color, 80);
        line(ax, height, az, bx, height, bz, .028, color<0 ? 0xff1925 : color, 226);
        double last = 0;
        for (int i = 1; i <= n; i++) {
            double delta = i == n ? 0 : Math.sin(time*Math.PI/5 + i*42.23 + seed*5.3)*.048;
            double a = (i-1.0)/n, b = (double)i/n;
            line(ax+(bx-ax)*a, height+last, az+(bz-az)*a,
                    ax+(bx-ax)*b, height+delta, az+(bz-az)*b, .012, color<0 ? 0xffb697 : mix(color,0xffffff,.42f), 245);
            last = delta;
        }
    }

    private void line(double ax, double ay, double az, double bx, double by, double bz,
                      double width, int color, int alpha) {
        double dx = bx-ax, dy = by-ay, dz = bz-az;
        double nx = dy*(z+az)-dz*(y+ay), ny = dz*(x+ax)-dx*(z+az), nz = dx*(y+ay)-dy*(x+ax);
        double scale = width/Math.max(.0001, Math.sqrt(nx*nx+ny*ny+nz*nz));
        nx *= scale;
        ny *= scale;
        nz *= scale;
        point(ax-nx,ay-ny,az-nz,color,alpha);
        point(bx-nx,by-ny,bz-nz,color,alpha);
        point(bx+nx,by+ny,bz+nz,color,alpha);
        point(ax+nx,ay+ny,az+nz,color,alpha);
    }

    void point(double dx, double dy, double dz, int rgb, int alpha) {
        vertex(dx,dy,dz,u,v,rgb,alpha);
    }

    private void vertex(double dx, double dy, double dz, float tu, float tv, int rgb, int alpha) {
        buffer.vertex(pose, (float)(x+dx), (float)(y+dy), (float)(z+dz))
                .color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).uv(tu,tv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
    }
}
