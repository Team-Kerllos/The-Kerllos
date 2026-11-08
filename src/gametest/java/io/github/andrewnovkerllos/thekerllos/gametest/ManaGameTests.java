// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Server-side checks for the mana pool rules; the command layer is a thin wrapper over these. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ManaGameTests {
    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void tooltipLinesUseTheFourColours(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(TheKerllos.ICE_SHARD.get());
        final CompoundTag tag = ManaStorage.itemTag(stack);
        ManaStorage.set(tag, ManaAttribute.MANA1, 225);
        ManaStorage.set(tag, ManaAttribute.MANA2, 11);
        ManaStorage.set(tag, ManaAttribute.MANA3, 40);
        ManaStorage.set(tag, ManaAttribute.MANA4, 7);

        final java.util.List<net.minecraft.network.chat.Component> lines =
                io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        ManaStorage.peekItemTag(stack));
        helper.assertTrue(lines.size() == 4, "Every non-empty mana pool must produce four lines");
        helper.assertTrue(lines.get(0).getString().equals("本源之力:225"),
                "mana1 line text must be 本源之力:225");
        helper.assertTrue(lines.get(1).getString().equals("虚无之力:11"), "mana2 line text");
        helper.assertTrue(lines.get(2).getString().equals("衍构之力:40"), "mana3 line text");
        helper.assertTrue(lines.get(3).getString().equals("第四态之力:7"), "mana4 line text");
        helper.assertTrue(lines.get(0).getStyle().isBold(), "mana lines must be bold");
        helper.assertTrue(lines.get(0).getStyle().getColor() != null
                        && lines.get(0).getStyle().getColor().getValue() == 0xFFD700,
                "mana1 must use the gold colour");
        helper.assertTrue(lines.get(1).getStyle().getColor().getValue() == 0xAAAAAA,
                "mana2 must use grey");
        helper.assertTrue(lines.get(2).getStyle().getColor().getValue() == 0xFF8C00,
                "mana3 must use orange");
        helper.assertTrue(lines.get(3).getStyle().getColor().getValue() == 0xFFFFFF,
                "mana4 must use white");

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        new CompoundTag()).isEmpty(),
                "Items without mana must not gain tooltip lines");
        helper.succeed();
    }

    private ManaGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void playerPoolEnforcesTotalCap(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "mana-test"));
        player.setPos(helper.absoluteVec(new Vec3(8.5, 3, 8.5)).x,
                helper.absoluteVec(new Vec3(8.5, 3, 8.5)).y,
                helper.absoluteVec(new Vec3(8.5, 3, 8.5)).z);

        final CompoundTag tag = ManaStorage.playerTag(player);
        ManaStorage.set(tag, ManaAttribute.MANA1, 600);
        helper.assertTrue(ManaStorage.total(tag) == 600, "Writing mana1 must update the total");

        final int min = ManaStorage.playerMin();
        final int max = ManaStorage.playerMax();
        helper.assertTrue(ManaStorage.reject(tag, ManaAttribute.MANA2, max - 600 + 1, min, max, true) != null,
                "A write that pushes the sum past the cap must be rejected");
        helper.assertTrue(ManaStorage.reject(tag, ManaAttribute.MANA2, max - 600, min, max, true) == null,
                "A write that lands exactly on the cap must be allowed");
        helper.assertTrue(ManaStorage.reject(tag, ManaAttribute.MANA3, min - 1, min, max, true) != null,
                "A value below the configured minimum must be rejected");

        ManaStorage.set(tag, ManaAttribute.MANA2, 400);
        helper.assertTrue(ManaStorage.total(tag) == 1000, "600 + 400 must total 1000");
        helper.assertTrue(ManaStorage.totalExcept(tag, ManaAttribute.MANA1) == 400,
                "totalExcept must ignore the excluded attribute");

        player.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void itemPoolIsUncappedByDefault(final GameTestHelper helper) {
        helper.assertTrue(!ManaStorage.itemCapped(), "Item mana must be uncapped by default");
        final ItemStack stack = new ItemStack(TheKerllos.ICE_SHARD.get());
        final CompoundTag tag = ManaStorage.itemTag(stack);
        ManaStorage.set(tag, ManaAttribute.MANA4, 12345);
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA4) == 12345,
                "Item mana must survive a read through the stored tag");
        helper.assertTrue(ManaStorage.total(ManaStorage.peekItemTag(stack)) == 12345,
                "Item total must include uncapped values");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void configProvidesSaneBounds(final GameTestHelper helper) {
        helper.assertTrue(ManaStorage.playerMin() >= 0, "Player minimum must not be negative");
        helper.assertTrue(ManaStorage.playerMax() > ManaStorage.playerMin(),
                "Player maximum must exceed the minimum");
        helper.assertTrue(TheKerllosConfig.MODIFY_PERMISSION.get() >= 0
                        && TheKerllosConfig.MODIFY_PERMISSION.get() <= 4,
                "Modify permission level must be a valid 0-4 value");
        helper.succeed();
    }
}
