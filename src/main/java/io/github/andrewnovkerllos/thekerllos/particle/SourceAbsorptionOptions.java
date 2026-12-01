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
 * 本源吸收粒子的参数：只带一个"汇聚目标点"。
 * 由服务端发包、客户端按目标点生成粒子，避免在方块实体渲染器（阴影 pass 也会被调用）里生成粒子。
 */
public class SourceAbsorptionOptions implements ParticleOptions {
    /** Forge 1.20.1 的 ParticleType.codec() 需要一个序列化器（数据包/命令用不到，简单实现即可）。 */
    public static final Codec<SourceAbsorptionOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("tx").forGetter(SourceAbsorptionOptions::targetX),
            Codec.DOUBLE.fieldOf("ty").forGetter(SourceAbsorptionOptions::targetY),
            Codec.DOUBLE.fieldOf("tz").forGetter(SourceAbsorptionOptions::targetZ)
    ).apply(instance, SourceAbsorptionOptions::new));

    private final double targetX;
    private final double targetY;
    private final double targetZ;

    public SourceAbsorptionOptions(final double targetX, final double targetY, final double targetZ) {
        this.targetX = Double.isFinite(targetX) ? targetX : 0.0d;
        this.targetY = Double.isFinite(targetY) ? targetY : 0.0d;
        this.targetZ = Double.isFinite(targetZ) ? targetZ : 0.0d;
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

    @Override
    public ParticleType<?> getType() {
        return TheKerllos.SOURCE_ABSORPTION.get();
    }

    @Override
    public void writeToNetwork(final FriendlyByteBuf buffer) {
        buffer.writeDouble(targetX);
        buffer.writeDouble(targetY);
        buffer.writeDouble(targetZ);
    }

    @Override
    public String writeToString() {
        return String.format(java.util.Locale.ROOT, "thekerllos:source_absorption %.4f %.4f %.4f",
                targetX, targetY, targetZ);
    }

    /** 1.20.1 的网络/命令反序列化器。 */
    public static final class Deserializer implements ParticleOptions.Deserializer<SourceAbsorptionOptions> {
        public static final Deserializer INSTANCE = new Deserializer();

        @Override
        public SourceAbsorptionOptions fromCommand(final ParticleType<SourceAbsorptionOptions> type,
                                                   final StringReader reader) throws CommandSyntaxException {
            // Mirror writeToString: three space-separated doubles for the convergence target.
            // Like vanilla DustParticleOptions, every readDouble must be preceded by expect(' ')
            // because brigadier does not skip whitespace itself (and the id is followed by one).
            reader.expect(' ');
            final double x = reader.readDouble();
            reader.expect(' ');
            final double y = reader.readDouble();
            reader.expect(' ');
            final double z = reader.readDouble();
            return new SourceAbsorptionOptions(x, y, z);
        }

        @Override
        public SourceAbsorptionOptions fromNetwork(final ParticleType<SourceAbsorptionOptions> type,
                                                   final FriendlyByteBuf buffer) {
            return new SourceAbsorptionOptions(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        }
    }
}
