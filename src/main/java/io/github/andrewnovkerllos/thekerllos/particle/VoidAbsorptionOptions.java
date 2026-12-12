// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 虚无吸收粒子的参数：携带"汇聚目标点"与可选尺寸倍率，供虚无献祭台、储罐与物理魔力脉冲复用。
 */
public class VoidAbsorptionOptions implements ParticleOptions {
    public static final float DEFAULT_SCALE = 1.0f;
    private static final float MIN_SCALE = 0.25f;
    private static final float MAX_SCALE = 4.0f;
    private static final String SCALE_PREFIX = " scale=";

    public static final Codec<VoidAbsorptionOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("tx").forGetter(VoidAbsorptionOptions::targetX),
            Codec.DOUBLE.fieldOf("ty").forGetter(VoidAbsorptionOptions::targetY),
            Codec.DOUBLE.fieldOf("tz").forGetter(VoidAbsorptionOptions::targetZ),
            Codec.FLOAT.optionalFieldOf("scale", DEFAULT_SCALE).forGetter(VoidAbsorptionOptions::scale)
    ).apply(instance, VoidAbsorptionOptions::new));

    private final double targetX;
    private final double targetY;
    private final double targetZ;
    private final float scale;

    public VoidAbsorptionOptions(final double targetX, final double targetY, final double targetZ) {
        this(targetX, targetY, targetZ, DEFAULT_SCALE);
    }

    public VoidAbsorptionOptions(final double targetX, final double targetY, final double targetZ,
                                 final float scale) {
        this.targetX = Double.isFinite(targetX) ? targetX : 0.0d;
        this.targetY = Double.isFinite(targetY) ? targetY : 0.0d;
        this.targetZ = Double.isFinite(targetZ) ? targetZ : 0.0d;
        this.scale = Float.isFinite(scale)
                ? Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale))
                : DEFAULT_SCALE;
    }

    public double targetX() {
        return targetX;
    }

    public double targetY() {
        return targetY;
    }

    public double targetZ() {
        return targetZ;
    }

    public float scale() {
        return scale;
    }

    @Override
    public ParticleType<?> getType() {
        return TheKerllos.VOID_ABSORPTION.get();
    }

    @Override
    public void writeToNetwork(final FriendlyByteBuf buffer) {
        buffer.writeDouble(targetX);
        buffer.writeDouble(targetY);
        buffer.writeDouble(targetZ);
        buffer.writeFloat(scale);
    }

    @Override
    public String writeToString() {
        if (Math.abs(scale - DEFAULT_SCALE) < 1.0E-4f) {
            return String.format(java.util.Locale.ROOT, "thekerllos:void_absorption %.4f %.4f %.4f",
                    targetX, targetY, targetZ);
        }
        return String.format(java.util.Locale.ROOT, "thekerllos:void_absorption %.4f %.4f %.4f" + SCALE_PREFIX + "%.3f",
                targetX, targetY, targetZ, scale);
    }

    /** 1.20.1 的网络/命令反序列化器。 */
    public static final class Deserializer implements ParticleOptions.Deserializer<VoidAbsorptionOptions> {
        public static final Deserializer INSTANCE = new Deserializer();

        @Override
        public VoidAbsorptionOptions fromCommand(final ParticleType<VoidAbsorptionOptions> type,
                                                 final StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            final double x = reader.readDouble();
            reader.expect(' ');
            final double y = reader.readDouble();
            reader.expect(' ');
            final double z = reader.readDouble();
            float scale = DEFAULT_SCALE;
            final String rest = reader.getRemaining();
            if (rest.startsWith(SCALE_PREFIX)) {
                reader.setCursor(reader.getCursor() + SCALE_PREFIX.length());
                scale = reader.readFloat();
            } else if (rest.matches(" -?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")) {
                // 兼容旧的单独粒子参数串。完整指令中的坐标留给原版解析。
                reader.skip();
                scale = reader.readFloat();
            }
            return new VoidAbsorptionOptions(x, y, z, scale);
        }

        @Override
        public VoidAbsorptionOptions fromNetwork(final ParticleType<VoidAbsorptionOptions> type,
                                                 final FriendlyByteBuf buffer) {
            final double x = buffer.readDouble();
            final double y = buffer.readDouble();
            final double z = buffer.readDouble();
            final float scale = buffer.readableBytes() >= Float.BYTES ? buffer.readFloat() : DEFAULT_SCALE;
            return new VoidAbsorptionOptions(x, y, z, scale);
        }
    }
}
