// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.particle;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.ParticleType;

/** ParticleType 是抽象类，这里提供本源吸收粒子的具体实现。 */
public class SourceAbsorptionParticleType extends ParticleType<SourceAbsorptionOptions> {
    public SourceAbsorptionParticleType() {
        super(false, SourceAbsorptionOptions.Deserializer.INSTANCE);
    }

    @Override
    public Codec<SourceAbsorptionOptions> codec() {
        return SourceAbsorptionOptions.CODEC;
    }
}
