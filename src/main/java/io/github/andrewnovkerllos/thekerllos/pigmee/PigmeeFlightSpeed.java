// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import net.minecraft.world.entity.player.Player;

/**
 * 飞天猪咪飞行速度缩放：非创造/旁观玩家佩戴飞天猪咪飞行时，水平与垂直速度均为正常创造飞行的 1/4。
 */
public final class PigmeeFlightSpeed {
    public static final float SPEED_MULTIPLIER = 0.25f;

    private PigmeeFlightSpeed() {
    }

    public static float scale(final Player player, final float speed) {
        if (player.getAbilities().flying
                && !player.getAbilities().instabuild
                && !player.isCreative()
                && !player.isSpectator()
                && PigmeeEquipment.isWearingFlyingPigmee(player)) {
            return speed * SPEED_MULTIPLIER;
        }
        return speed;
    }
}
