// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Config cross-field audit and the /mana transfer command path.
 * Kept separate from ManaGameTests so concurrent edits to that class stay independent.
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ConfigAndTransferGameTests {
    private ConfigAndTransferGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void configAndTransferSuite(final GameTestHelper helper) throws Exception {
        checkBoundsAuditFlagsMinAboveMax(helper);
        checkTransferMovesManaBetweenPlayerAndItem(helper);
        helper.succeed();
    }

    private static void checkBoundsAuditFlagsMinAboveMax(final GameTestHelper helper) {
        helper.assertTrue(TheKerllosConfig.auditBounds(5, 4, 0, -1).size() == 1,
                "playerMin above playerMax must be flagged");
        helper.assertTrue(TheKerllosConfig.auditBounds(0, 1000, 10, 5).size() == 1,
                "itemMin above a capped itemMax must be flagged");
        helper.assertTrue(TheKerllosConfig.auditBounds(0, 1000, 0, -1).isEmpty(),
                "Default uncapped-item bounds must be consistent");
        helper.assertTrue(TheKerllosConfig.auditBounds(0, 1000, 1, 4).isEmpty(),
                "4 * min == max is a legal, if degenerate, range");
        helper.assertTrue(TheKerllosConfig.auditBounds(250, 1000, 0, 100).isEmpty(),
                "4 * playerMin == playerMax is legal for the audit");
        helper.assertTrue(TheKerllosConfig.auditBounds(300, 1000, 0, 100).size() == 1,
                "4 * playerMin > playerMax must be flagged");
        helper.assertTrue(TheKerllosConfig.auditBounds(0, 1000, 30, 100).size() == 1,
                "4 * itemMin > itemMax must be flagged");
    }

    private static void checkTransferMovesManaBetweenPlayerAndItem(final GameTestHelper helper) throws Exception {
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "transfer-test"));
        final CommandSourceStack source = player.createCommandSourceStack().withPermission(4);

        final CompoundTag playerTag = ManaStorage.playerTag(player);
        // Current mana is capped by the capacity pool, so give this player room first.
        ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 100);
        ManaStorage.set(playerTag, ManaAttribute.MANA1, 10);
        final ItemStack stack = new ItemStack(TheKerllos.ICE_SHARD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);

        final var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        // Player -> item: the player's floor must be respected by the source-side calculation.
        helper.assertTrue(dispatcher.execute("mana transfer to_item mana1 10 mainhand", source) >= 1,
                "Transferring player mana to an item must succeed");
        helper.assertTrue(ManaStorage.get(playerTag, ManaAttribute.MANA1) == 0,
                "The player source must be drained by the transferred amount");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA1) == 10,
                "The item must receive the transferred mana");

        // Item -> player: the item's own floor governs the source side.
        helper.assertTrue(dispatcher.execute("mana transfer to_player mana1 5 mainhand", source) >= 1,
                "Transferring item mana back to the player must succeed");
        helper.assertTrue(ManaStorage.get(playerTag, ManaAttribute.MANA1) == 5,
                "The player must receive the transferred mana");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA1) == 5,
                "The item must keep its remainder above its floor");

        // Over-request must clamp to what the source actually has, never go negative.
        helper.assertTrue(dispatcher.execute("mana transfer to_player mana1 999 mainhand", source) >= 1,
                "An over-request transfer must still complete");
        helper.assertTrue(ManaStorage.get(playerTag, ManaAttribute.MANA1) == 10,
                "The source floor must cap an over-request at what remains");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(stack), ManaAttribute.MANA1) == 0,
                "The item must be left exactly at its configured floor");

        // Failed item write / zero-transfer must not attach an empty mana tag to a clean stack.
        final ItemStack clean = new ItemStack(TheKerllos.ICE_SHARD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, clean);
        helper.assertTrue(dispatcher.execute("mana transfer to_player mana1 10 mainhand", source) == 0,
                "Zero-mana item transfer must fail");
        helper.assertTrue(clean.getTag() == null,
                "A rejected transfer must leave a clean item without NBT");

        final ItemStack pair = new ItemStack(net.minecraft.world.item.Items.PAPER, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, pair);
        ManaStorage.set(playerTag, ManaAttribute.MANA1, 20);
        helper.assertTrue(dispatcher.execute("mana transfer to_item mana1 11 mainhand", source) == 1
                        && ManaStorage.get(playerTag, ManaAttribute.MANA1) == 10
                        && ManaStorage.get(ManaStorage.peekItemTag(pair), ManaAttribute.MANA1) == 5,
                "Player must spend exactly the combined mana written to the two items");
        helper.assertTrue(dispatcher.execute("mana transfer to_player mana1 5 mainhand", source) == 1
                        && ManaStorage.get(playerTag, ManaAttribute.MANA1) == 14
                        && ManaStorage.get(ManaStorage.peekItemTag(pair), ManaAttribute.MANA1) == 3,
                "Player gain plus mana remaining across both items must still total 20");
        helper.assertTrue(dispatcher.execute("mana transfer to_player mana1 1 mainhand", source) == 0,
                "A request below the stack count must be rejected");
        helper.assertTrue(dispatcher.execute("mana item set mana1 -5 mainhand", source) == 0,
                "Invalid negative item set must be rejected");
        helper.assertTrue(clean.getTag() == null,
                "A rejected item set must leave a clean item without NBT");

        player.discard();
    }
}
