// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.compat.CuriosCompat;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Equipment-facing regression tests. Curios is not a development dependency, so these cover the
 * optional-mod fallback: a right click without Curios must never consume the lens or throw.
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class EquipmentGameTests {
    private EquipmentGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void equipmentWithoutCuriosSuite(final GameTestHelper helper) {
        checkLensRightClickWithoutCuriosKeepsStack(helper);
        checkEquipWithoutCuriosReportsUnavailable(helper);
        helper.succeed();
    }

    private static void checkLensRightClickWithoutCuriosKeepsStack(final GameTestHelper helper) {
        if (ModList.get().isLoaded("curios")) {
            // The equip path itself is only reachable with Curios installed; covered in game.
            return;
        }
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "lens-use-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.SOURCE_MANA_LENS.get()));

        TheKerllos.SOURCE_MANA_LENS.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);

        final ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        helper.assertTrue(held.is(TheKerllos.SOURCE_MANA_LENS.get()),
                "Without Curios the lens must stay in hand");
        helper.assertTrue(held.getCount() == 1, "A failed equip must not consume the lens");
        player.discard();
    }

    private static void checkEquipWithoutCuriosReportsUnavailable(final GameTestHelper helper) {
        if (ModList.get().isLoaded("curios")) {
            return;
        }
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "lens-equip-test"));
        final CuriosCompat.EquipResult result =
                CuriosCompat.equipInKerllosSlot(player, new ItemStack(TheKerllos.SOURCE_MANA_LENS.get()));
        helper.assertTrue(result == CuriosCompat.EquipResult.NO_CURIOS,
                "Without Curios the equip attempt must report NO_CURIOS");
        player.discard();
    }
}
