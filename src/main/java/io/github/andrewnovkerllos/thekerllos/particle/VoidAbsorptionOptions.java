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
 * 虚无吸收粒子的参数：携带"汇聚目标点"，与本源吸收粒子同构，供虚无献祭台使用。
 */
public class VoidAbsorptionOptions implements ParticleOptions {
    public static final Codec<VoidAbsorptionOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("tx").forGetter(VoidAbsorptionOptions::targetX),
            Codec.DOUBLE.fieldOf("ty").forGetter(VoidAbsorptionOptions::targetY),
            Codec.DOUBLE.fieldOf("tz").forGetter(VoidAbsorptionOptions::targetZ)
    ).apply(instance, VoidAbsorptionOptions::new));

    private final double targetX;
    private final double targetY;
    private final double targetZ;

    public VoidAbsorptionOptions(final double targetX, final double targetY, final double targetZ) {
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
        return TheKerllos.VOID_ABSORPTION.get();
    }

    @Override
    public void writeToNetwork(final FriendlyByteBuf buffer) {
        buffer.writeDouble(targetX);
        buffer.writeDouble(targetY);
        buffer.writeDouble(targetZ);
    }

    @Override
    public String writeToString() {
        return String.format(java.util.Locale.ROOT, "thekerllos:void_absorption %.4f %.4f %.4f",
                targetX, targetY, targetZ);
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
            return new VoidAbsorptionOptions(x, y, z);
        }

        @Override
        public VoidAbsorptionOptions fromNetwork(final ParticleType<VoidAbsorptionOptions> type,
                                                 final FriendlyByteBuf buffer) {
            return new VoidAbsorptionOptions(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        }
    }
}
