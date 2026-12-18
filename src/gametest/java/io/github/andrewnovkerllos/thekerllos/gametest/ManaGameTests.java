// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaSpectrum;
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
    @GameTest(template = "tiny", timeoutTicks = 20)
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
                        && lines.get(0).getStyle().getColor().getValue() == 0x22E2A2,
                "mana1 must use the jade green colour");
        helper.assertTrue(lines.get(1).getStyle().getColor().getValue() == 0x000080,
                "mana2 must use navy blue");
        helper.assertTrue(lines.get(2).getStyle().getColor().getValue() == 0xE33D3D,
                "mana3 must use red");
        helper.assertTrue(lines.get(3).getStyle().getColor().getValue() == 0xFFFFFF,
                "mana4 must use white");
        // Verify TextColor survives JSON serialization/deserialization over the network.
        helper.assertTrue(net.minecraft.network.chat.TextColor.parseColor(
                lines.get(0).getStyle().getColor().serialize()) != null,
                "24-bit RGB colour must survive TextColor.parseColor");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        ManaStorage.peekItemTag(stack), false).size() == 3,
                "Hidden fourth-state view must omit mana4");

        // Ensure large mana sums (> Integer.MAX_VALUE) do not overflow total() and hide tooltips.
        final ItemStack huge = new ItemStack(TheKerllos.ICE_SHARD.get());
        final CompoundTag hugeTag = ManaStorage.itemTag(huge);
        ManaStorage.set(hugeTag, ManaAttribute.MANA1, 1_500_000_000);
        ManaStorage.set(hugeTag, ManaAttribute.MANA2, 1_500_000_000);
        helper.assertTrue(ManaStorage.total(hugeTag) == 3_000_000_000L,
                "ManaStorage.total must not overflow 32-bit int");
        var equal = ManaSpectrum.from(hugeTag, false);
        helper.assertTrue(equal.colorAt(0.25) == 0xFF22E2A2 && equal.colorAt(0.75) == 0xFF000080,
                "超过整数上限的总量仍应平分边框");
        var mixed = new CompoundTag();
        ManaStorage.set(mixed, ManaAttribute.MANA4, 100);
        helper.assertTrue(ManaSpectrum.from(mixed, false).isEmpty(), "只有隐藏属性时不得出现边框");
        ManaStorage.set(mixed, ManaAttribute.MANA1, 75);
        ManaStorage.set(mixed, ManaAttribute.MANA3, 25);
        var ring = ManaSpectrum.from(mixed, false);
        helper.assertTrue(ring.colorAt(0.68) == 0xFF22E2A2 && ring.colorAt(0.82) == 0xFFE33D3D
                && ring.colorAt(0.75) != ring.colorAt(0.68) && ring.colorAt(0.75) != ring.colorAt(0.82)
                && ring.colorAt(-0.25) == ring.colorAt(0.75) && ring.colorAt(1) == ring.colorAt(0),
                "可见魔力按三比一分配周长，交界渐变且首尾循环");
        helper.assertTrue(ManaSpectrum.from(mixed, true).colorAt(0.75) == 0xFFFFFFFF,
                "解锁第四态后白色应占一半周长");
        helper.assertTrue(ManaStorage.reject(hugeTag, ManaAttribute.MANA3, 1, 0, 2_000_000_000, true) != null,
                "ManaStorage.reject must not overflow others + value");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(hugeTag).size() == 2,
                "Huge non-overflowing mana totals must keep showing tooltip lines");

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        new CompoundTag()).isEmpty(),
                "Items without mana must not gain tooltip lines");

        final ItemStack withoutFourth = new ItemStack(TheKerllos.ICE_SHARD.get());
        final CompoundTag withoutFourthTag = ManaStorage.itemTag(withoutFourth);
        ManaStorage.set(withoutFourthTag, ManaAttribute.MANA1, 10);
        final java.util.List<net.minecraft.network.chat.Component> withoutFourthLines =
                io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.buildLines(
                        ManaStorage.peekItemTag(withoutFourth));
        helper.assertTrue(withoutFourthLines.size() == 1
                        && withoutFourthLines.get(0).getString().equals("本源之力:10"),
                "Only attributes the item actually carries must get a line");
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void reforgeRollsAreDistinctAndSumToTwoHundred(final GameTestHelper helper) {
        final net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(777L);
        for (int i = 0; i < 500; i++) {
            final int[] rolled = io.github.andrewnovkerllos.thekerllos.mana.ManaReforge
                    .rollDistinct(random, 200);
            helper.assertTrue(rolled[0] + rolled[1] + rolled[2] == 200,
                    "A reforge roll must always total exactly 200");
            helper.assertTrue(rolled[0] != rolled[1] && rolled[1] != rolled[2] && rolled[0] != rolled[2],
                    "The three reforged values must be pairwise different");
            helper.assertTrue(rolled[0] >= 0 && rolled[1] >= 0 && rolled[2] >= 0,
                    "Reforged values must never be negative");
        }
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void talentIdsMapToTheThreeNatures(final GameTestHelper helper) {
        final var talent = io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.class;
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.byId(1)
                == io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.SOURCE, "talent 1 is 本源");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.byId(2)
                == io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.VOID, "talent 2 is 虚无");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.byId(3)
                == io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.CONSTRUCT, "talent 3 is 衍构");
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.byId(0)
                == io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.NONE, "talent 0 means unset");
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void talentPersistsPerPlayer(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-test"));
        final var reforge = io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.class;
        final var talent = io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.class;

        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.getTalent(player) == 0,
                "A fresh player must start with no talent");
        io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.setTalent(player,
                io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.SOURCE);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.getTalent(player) == 1,
                "Talent must survive a write/read round trip in persistent data");
        io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.setTalent(player,
                io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.NONE);
        helper.assertTrue(io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.getTalent(player) == 0,
                "Resetting the talent must allow another badge use");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void poweredDustGlintsWithoutEnchantments(final GameTestHelper helper) {
        final ItemStack plain = new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get());
        final ItemStack powered = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
        helper.assertTrue(!plain.hasFoil(), "The plain dust must not glint");
        helper.assertTrue(powered.hasFoil(), "The powered dust must always show the glint");
        helper.assertTrue(!powered.isEnchanted(), "The glint must be cosmetic, not a real enchantment");
        helper.assertTrue(powered.getEnchantmentTags().isEmpty(), "No enchantment data may be written");
        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void reforgeOverwritesInsteadOfAdding(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(TheKerllos.ICE_SHARD.get());
        final CompoundTag tag = ManaStorage.itemTag(stack);
        // Deliberately high starting values: an additive implementation would blow past the roll.
        ManaStorage.set(tag, ManaAttribute.MANA1, 900);
        ManaStorage.set(tag, ManaAttribute.MANA2, 800);
        ManaStorage.set(tag, ManaAttribute.MANA3, 700);
        ManaStorage.set(tag, ManaAttribute.MANA4, 55);

        final int[] rolled = {50, 120, 30};
        final var talent = io.github.andrewnovkerllos.thekerllos.mana.ManaReforge.applyRoll(tag, rolled, 0);

        helper.assertTrue(ManaStorage.get(tag, ManaAttribute.MANA1) == 50,
                "Reforge must overwrite mana1, not add to the old value");
        helper.assertTrue(ManaStorage.get(tag, ManaAttribute.MANA2) == 120,
                "Reforge must overwrite mana2");
        helper.assertTrue(ManaStorage.get(tag, ManaAttribute.MANA3) == 30,
                "Reforge must overwrite mana3");
        helper.assertTrue(ManaStorage.get(tag, ManaAttribute.MANA4) == 55,
                "Reforge must never touch mana4");
        helper.assertTrue(ManaStorage.total(tag) == 255, "Total is the roll plus the untouched mana4");
        helper.assertTrue(talent == io.github.andrewnovkerllos.thekerllos.mana.ManaTalent.VOID,
                "The highest value (mana2 = 120) must decide the talent");
        helper.succeed();
    }

    private ManaGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void playerPoolEnforcesTotalCap(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "mana-test"));
        final Vec3 origin = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.setPos(origin.x, origin.y, origin.z);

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

    @GameTest(template = "tiny", timeoutTicks = 20)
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

    @GameTest(template = "tiny", timeoutTicks = 20)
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
