// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import net.minecraft.client.Camera;
import net.minecraft.world.level.block.Block;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 从实际烘焙模型的每个面采样坐标、UV 与颜色，资源刷新后按模型身份重建。 */
final class AssemblyPrint {
    private record Dot(float x, float y, float z, int color) {}
    private record PrintModel(BakedModel model, List<Dot> dots) {}
    private static final IdentityHashMap<Block,PrintModel> CACHE = new IdentityHashMap<>();

    private static float component(int[] data, int index, int field) {
        return Float.intBitsToFloat(data[index*(data.length/4)+field]);
    }

    private static float sample(int[] data, int field, float u, float v) {
        return Mth.lerp(v, Mth.lerp(u, component(data,0,field), component(data,1,field)),
                Mth.lerp(u, component(data,3,field), component(data,2,field)));
    }

    private static int steps(int[] data, int index) {
        float sum = 0;
        for (int i = 0; i < 3; i++) sum += Math.abs(component(data,0,i)-component(data,index,i));
        return Mth.clamp(Math.round(sum*32), 1, 48);
    }

    private static void sampleFace(BakedQuad quad, List<Dot> dots) {
        int[] data = quad.getVertices();
        var sprite = quad.getSprite();
        int w = sprite.contents().width(), h = sprite.contents().height();
        int rows = steps(data,3), cols = steps(data,1);
        for (int row = 0; row < rows; row++) for (int col = 0; col < cols; col++) {
            float u = (col+.5F)/cols, v = (row+.5F)/rows;
            int px = (int)(w*(sample(data,4,u,v)-sprite.getU0())/(sprite.getU1()-sprite.getU0()));
            int py = (int)(h*(sample(data,5,u,v)-sprite.getV0())/(sprite.getV1()-sprite.getV0()));
            int rgba = sprite.getPixelRGBA(0, Mth.clamp(px,0,w-1), Mth.clamp(py,0,h-1));
            if ((rgba>>>24) < 64) continue;
            int rgb = (rgba&255)<<16 | (rgba&0xff00) | (rgba>>16&255);
            dots.add(new Dot((sample(data,0,u,v)-.5F)*3.04F, sample(data,1,u,v)*3.04F,
                    (sample(data,2,u,v)-.5F)*3.04F, rgb));
        }
    }

    static void draw(AssemblyEffects field, Camera camera, float progress, Block product) {
        var state = product.defaultBlockState();
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        var cached = CACHE.get(product);
        if (cached==null || cached.model()!=model) {
            var samples = new ArrayList<Dot>();
            var random = RandomSource.create(42);
            for (int side = -1; side < 6; side++) {
                var face = side < 0 ? null : net.minecraft.core.Direction.from3DDataValue(side);
                for (var quad : model.getQuads(state, face, random)) sampleFace(quad,samples);
            }
            samples.sort(Comparator.comparingDouble(Dot::y));
            cached = new PrintModel(model,samples);
            CACHE.put(product,cached);
        }
        var dots = cached.dots();
        if (dots.isEmpty()) return;
        float limit = progress * dots.get(dots.size()-1).y;
        var right = new Vector3f(.039F,0,0).rotate(camera.rotation());
        var up = new Vector3f(0,.039F,0).rotate(camera.rotation());
        for (var dot : dots) {
            if (dot.y > limit) break;
            int color = progress < 1 && limit-dot.y < .065F ? 0xffcc68 : dot.color;
            double x = dot.x, y = 1.04+dot.y, z = dot.z;
            field.point(x-right.x-up.x,y-right.y-up.y,z-right.z-up.z,color,240);
            field.point(x+right.x-up.x,y+right.y-up.y,z+right.z-up.z,color,240);
            field.point(x+right.x+up.x,y+right.y+up.y,z+right.z+up.z,color,240);
            field.point(x-right.x+up.x,y-right.y+up.y,z-right.z+up.z,color,240);
        }
    }
}
