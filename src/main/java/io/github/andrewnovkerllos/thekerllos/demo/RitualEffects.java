// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

final class RitualEffects {
    private RitualEffects() {}

    static void start(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.55F, 0.78F);
    }

    static void pulse(Level level, BlockPos pos, int elapsed) {
        float pitch = switch (elapsed) {
            case 16 -> 0.75F;
            case 36 -> 0.89F;
            case 54 -> 1.0F;
            case 69 -> 1.12F;
            case 81 -> 1.34F;
            case 90 -> 1.5F;
            case 96 -> 1.78F;
            default -> 0;
        };
        if (pitch > 0) level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, pitch);
    }

    static void complete(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.BLOCKS, 0.6F, 1.35F);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.9F, 1.5F);
    }
}
