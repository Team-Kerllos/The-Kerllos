// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.particle;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.ParticleType;

/** ParticleType 是抽象类，这里提供虚无吸收粒子的具体实现。 */
public class VoidAbsorptionParticleType extends ParticleType<VoidAbsorptionOptions> {
    public VoidAbsorptionParticleType() {
        super(false, VoidAbsorptionOptions.Deserializer.INSTANCE);
    }

    @Override
    public Codec<VoidAbsorptionOptions> codec() {
        return VoidAbsorptionOptions.CODEC;
    }
}
