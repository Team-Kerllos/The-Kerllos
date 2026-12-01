// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Ice bolt damage must not be eaten by vanilla hit i-frames: the charged volley fires every
 * 2 ticks, so two bolts landing in the same tick have to deal two separate points.
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class IceBoltDamageGameTests {
    private IceBoltDamageGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void twoBoltsInSameTickBothDamage(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ice-bolt-damage-test"));
        final Vec3 playerPos = helper.absoluteVec(new Vec3(8.5, 2, 8.5));
        player.setPos(playerPos.x, playerPos.y, playerPos.z);
        player.setNoGravity(true);
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 8.5));
        pig.setNoGravity(true);
        final float before = pig.getHealth();

        for (int i = 0; i < 2; i++) {
            final IceBolt bolt = new IceBolt(helper.getLevel(), player);
            // Separate heights keep the two projectiles from colliding with each other first.
            bolt.setPos(player.getX(), player.getY() + 0.3 + i * 0.4, player.getZ());
            bolt.setNoGravity(true);
            bolt.launch(new Vec3(1, 0, 0));
            helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "Ice bolt must spawn");
        }

        helper.runAfterDelay(5, () -> {
            final float after = pig.getHealth();
            helper.assertTrue(Math.abs(after - (before - 2.0f)) < 0.01f,
                    "Two bolts must deal two points (before=" + before + ", after=" + after + ")");
            player.discard();
            pig.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "ability_arena", timeoutTicks = 30)
    public static void blockedOrInvulnerableHitDoesNotFreeze(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ice-bolt-invuln-test"));
        final Vec3 playerPos = helper.absoluteVec(new Vec3(8.5, 2, 12.5));
        player.setPos(playerPos.x, playerPos.y, playerPos.z);
        player.setNoGravity(true);
        final Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 12.5));
        pig.setNoGravity(true);
        pig.setInvulnerable(true);

        final IceBolt bolt = new IceBolt(helper.getLevel(), player);
        bolt.setPos(player.getX(), player.getY() + 0.4, player.getZ());
        bolt.setNoGravity(true);
        bolt.launch(new Vec3(1, 0, 0));
        helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "Ice bolt must spawn");

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(pig.getTicksFrozen() == 0,
                    "A target that did not take damage (hurt() == false) must not be frozen");
            player.discard();
            pig.discard();
            helper.succeed();
        });
    }
}
