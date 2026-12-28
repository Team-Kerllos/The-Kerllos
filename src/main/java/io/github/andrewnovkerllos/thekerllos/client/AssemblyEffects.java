// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import team.lodestar.lodestone.systems.particle.SimpleParticleOptions;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;
import team.lodestar.lodestone.systems.particle.world.behaviors.LodestoneParticleBehavior;
import team.lodestar.lodestone.systems.particle.world.behaviors.components.LodestoneBehaviorComponent;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** 一个阵共用一个 Lodestone 粒子实例，在同一粒子批次绘制完整光场。 */
public final class AssemblyEffects implements LodestoneBehaviorComponent, LodestoneParticleBehavior {
    private static final WeakHashMap<AssemblyEntity, WeakReference<Particle>> FIELDS = new WeakHashMap<>();
    private static final int[][] TOP = {{-6,-6},{6,-6},{6,6},{-6,6}};
    private static final int[][] CORES = {{-4,-3},{-3,-4},{3,-4},{4,-3},{4,3},{3,4},{-3,4},{-4,3}};
    private final AssemblyEntity tile;
    private final Vec3 center;
    private VertexConsumer buffer;
    private double x, y, z;
    private float u, v;
    private float time;

    private AssemblyEffects(AssemblyEntity tile) {
        this.tile = tile;
        center = Vec3.atBottomCenterOf(tile.getBlockPos());
    }

    public static void tick(AssemblyEntity tile) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !tile.getBlockPos().closerToCenterThan(mc.player.position(), 64)) return;
        var ref = FIELDS.get(tile);
        if (ref != null && ref.get() instanceof LodestoneWorldParticle current && current.isAlive()) return;
        var effect = new AssemblyEffects(tile);
        var options = WorldParticleBuilder.create(TheKerllos.ASSEMBLY_FIELD, effect)
                .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                .setLifetime(200).setFullBrightLighting().enableNoClip().disableCull().getParticleOptions();
        var p = effect.center;
        var field = mc.particleEngine.createParticle(options, p.x, p.y, p.z, 0, 0, 0);
        if (field != null) FIELDS.put(tile, new WeakReference<>(field));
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
        u = (particle.getU0()+particle.getU1())*.5F;
        v = (particle.getV0()+particle.getV1())*.5F;
        time = level.getGameTime()%1200 + partial;
        double angle = time * Math.PI / 300;
        seal(particle, 11.35, 4.1, angle);
        seal(particle, 11.43, 2.46, -angle*1.5);
        for (int i = 0; i < 4; i++) {
            int[] a = TOP[i], b = TOP[(i+1)%4];
            arc(a[0], a[1], b[0], b[1], 9.55, i);
        }
        if (tile.running()) {
            float age = Math.max(0, level.getGameTime() - tile.startTime() + partial);
            for (int i = 0; i < CORES.length; i++) {
                int[] a = CORES[i], b = CORES[(i+1)%8];
                arc(a[0], a[1], b[0], b[1], 1.04, i);
                arc(a[0], a[1], 0, 0, 1.04, 8+i);
            }
            for (int i = 0; i < 3; i++) {
                double phase = ((age + 16*i) % 48)/48;
                double height = 7.99 - phase*7.05;
                int alpha = (int)(30+220*phase);
                for (int j = 0; j < 4; j++) {
                    var a = TOP[j];
                    var b = TOP[(j+1)%4];
                    line(a[0]*.25, height, a[1]*.25, b[0]*.25, height, b[1]*.25, .022, 0xff432a, alpha);
                }
            }
            AssemblyPrint.draw(this, camera, Math.min(1, age/(AssemblyEntity.DURATION-10)));
        }
        buffer = null;
    }

    private void seal(LodestoneWorldParticle p, double height, double radius, double angle) {
        double c = Math.cos(angle)*radius, s = Math.sin(angle)*radius;
        for (int side = 1; side >= -1; side -= 2) {
            for (int j = 0; j < 4; j++) {
                int i = (4+j*side)%4;
                int dx = i==0 || i==3 ? -1 : 1, dz = i<2 ? -1 : 1;
                vertex(dx*c-dz*s, height, dx*s+dz*c, dx<0 ? p.getU0() : p.getU1(),
                        dz<0 ? p.getV0() : p.getV1(), 0xffffff, 235);
            }
        }
    }

    private void arc(double ax, double az, double bx, double bz, double height, int seed) {
        int n = Math.max(5, (int)(Math.hypot(ax-bx, az-bz)*3));
        line(ax, height, az, bx, height, bz, .076, 0xff0811, 80);
        line(ax, height, az, bx, height, bz, .028, 0xff1925, 226);
        double last = 0;
        for (int i = 1; i <= n; i++) {
            double delta = i == n ? 0 : Math.sin((int)(time/2)*13.7 + i*42.23 + seed*5.3)*.048;
            double a = (i-1.0)/n, b = (double)i/n;
            line(ax+(bx-ax)*a, height+last, az+(bz-az)*a,
                    ax+(bx-ax)*b, height+delta, az+(bz-az)*b, .012, 0xffb697, 245);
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
        buffer.vertex(x+dx,y+dy,z+dz).uv(tu,tv).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha)
                .uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
}
