// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.ConstructionTransfer;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Natural recovery and capacity clamping. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ManaRecoveryGameTests {
    private ManaRecoveryGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void manaRecoverySuite(final GameTestHelper helper) {
        checkRecoveryGainsOnePerAttributeUpToCapacity(helper);
        checkLoweringCapacityTrimsCurrentMana(helper);
        checkRecoveryRateDefaultsToTwentyTicks(helper);
        checkEdibleTripleRecoveryAndSourceFruitJuice(helper);
        helper.succeed();
    }

    private static void checkRecoveryGainsOnePerAttributeUpToCapacity(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "recovery");
        final CompoundTag current = ManaStorage.playerTag(player);
        final CompoundTag capacity = ManaStorage.playerMaxTag(player);
        ManaStorage.set(capacity, ManaAttribute.MANA1, 2000);
        ManaStorage.set(capacity, ManaAttribute.MANA2, 1);
        ManaStorage.set(capacity, ManaAttribute.MANA3, 0);
        ManaStorage.set(capacity, ManaAttribute.MANA4, 800);

        helper.assertTrue(ManaRecovery.restoreOne(player), "Recovery must report a change");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 6,
                "mana1 (cap 2000) gains base 1 + 0.25% (5) = 6");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1,
                "mana2 (cap 1) must clamp to its capacity");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA3) == 0,
                "mana3 is capped at 0 and must not grow");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA4) == 3,
                "mana4 (cap 800) gains base 1 + 0.25% (2) = 3");

        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 12,
                "Second recovery must add another 6 points to mana1");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1,
                "mana2 must stop at its capacity");

        player.discard();
    }

    private static void checkLoweringCapacityTrimsCurrentMana(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "clamp");
        final CompoundTag current = ManaStorage.playerTag(player);
        final CompoundTag capacity = ManaStorage.playerMaxTag(player);
        ManaStorage.set(capacity, ManaAttribute.MANA1, 500);
        ManaStorage.set(current, ManaAttribute.MANA1, 400);

        ManaStorage.set(capacity, ManaAttribute.MANA1, 120);
        ManaStorage.clampToCapacity(player);

        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 120,
                "Current mana must be trimmed to the lowered capacity");

        player.discard();
    }

    private static void checkRecoveryRateDefaultsToTwentyTicks(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "rate");
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "A fresh player recovers one point per 20 ticks");
        ManaRecovery.setRate(player, 5);
        helper.assertTrue(ManaRecovery.getRate(player) == 5, "The rate must be settable per player");

        // Wrong-typed or zero rate must fall back to DEFAULT_RATE instead of recovering every tick.
        player.getPersistentData().putString(ManaRecovery.RATE_KEY, "invalid");
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "Non-numeric rate NBT must fall back to DEFAULT_RATE");
        player.getPersistentData().putInt(ManaRecovery.RATE_KEY, 0);
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "Zero rate NBT must fall back to DEFAULT_RATE");

        // Restoring on a player with no capacity must not dirty persistent mana NBT.
        final FakePlayer emptyPlayer = newPlayer(helper, "empty-recovery");
        helper.assertFalse(ManaRecovery.restoreOne(emptyPlayer), "No capacity means no restore");
        helper.assertFalse(emptyPlayer.getPersistentData().contains(ManaStorage.TAG_KEY),
                "restoreOne must not create an empty mana tag on untouched players");
        emptyPlayer.discard();
        player.discard();
    }

    private static void checkEdibleTripleRecoveryAndSourceFruitJuice(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final FakePlayer player = newPlayer(helper, "edible-mana-boost");
        try {
            // 1. 源质果：可食用，10 秒本源恢复速率翻三倍。
            final ItemStack fruit = new ItemStack(TheKerllos.SOURCE_FRUIT.get(), 2);
            helper.assertTrue(fruit.isEdible() && fruit.getFoodProperties(player) != null
                    && fruit.getFoodProperties(player).canAlwaysEat(), "源质果应可随时食用");
            ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 2000);
            ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA3, 2000);
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 0);
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA3, 0);

            final ItemStack fruitAfter = fruit.finishUsingItem(level, player);
            helper.assertTrue(fruitAfter.getCount() == 1 && ManaRecovery.hasTripleRecovery(player, ManaAttribute.MANA1),
                    "食用源质果应消耗 1 个并激活本源三倍恢复");
            ManaRecovery.restoreOne(player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 18
                            && ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA3) == 6,
                    "源质果应仅将本源恢复速率翻三倍（6->18），衍构仍为 6");

            // 2. 衍构魔力单元：空魔力不可食用；含魔力时每次食用衰减 100 且保留单元，开启 10 秒衍构三倍恢复。
            final ItemStack emptyCell = new ItemStack(TheKerllos.CONSTRUCTION_CELL.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, emptyCell);
            helper.assertTrue(emptyCell.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult()
                    == InteractionResult.PASS, "空衍构魔力单元不可食用");

            final ItemStack chargedCell = new ItemStack(TheKerllos.CONSTRUCTION_CELL.get());
            ManaStorage.set(ManaStorage.itemTag(chargedCell), ManaAttribute.MANA3, 160);
            player.setItemInHand(InteractionHand.MAIN_HAND, chargedCell);
            helper.assertTrue(chargedCell.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult()
                    == InteractionResult.CONSUME, "含衍构魔力的单元应可开始食用");
            final ItemStack afterFirstCellEat = chargedCell.finishUsingItem(level, player);
            helper.assertTrue(afterFirstCellEat.is(TheKerllos.CONSTRUCTION_CELL.get()) && afterFirstCellEat.getCount() == 1
                            && ConstructionTransfer.Cell.storedConstructMana(afterFirstCellEat) == 60,
                    "衍构魔力单元首次食用应衰减 100 剩 60 并保留物品本体");
            helper.assertTrue(ManaRecovery.hasTripleRecovery(player, ManaAttribute.MANA3),
                    "食用衍构魔力单元应激活衍构三倍恢复");
            ManaRecovery.restoreOne(player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA3) == 24,
                    "衍构三倍恢复应使该次恢复 +18（6 -> 24）");

            final ItemStack afterSecondCellEat = afterFirstCellEat.finishUsingItem(level, player);
            helper.assertTrue(afterSecondCellEat.is(TheKerllos.CONSTRUCTION_CELL.get())
                            && ConstructionTransfer.Cell.storedConstructMana(afterSecondCellEat) == 0
                            && ManaStorage.peekItemTag(afterSecondCellEat).isEmpty(),
                    "余量不足 100 时食用应归零并清理冗余魔力 NBT，仍保留空单元");
            player.setItemInHand(InteractionHand.MAIN_HAND, afterSecondCellEat);
            helper.assertTrue(afterSecondCellEat.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult()
                    == InteractionResult.PASS, "耗空后的衍构魔力单元不可再食用");

            // 3. 跨维克隆保留加速，死亡克隆清空加速。
            final FakePlayer dimClone = newPlayer(helper, "boost-dim-clone");
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(dimClone, player, false));
            helper.assertTrue(ManaRecovery.hasTripleRecovery(dimClone, ManaAttribute.MANA1)
                    && ManaRecovery.hasTripleRecovery(dimClone, ManaAttribute.MANA3), "跨维克隆应保留三倍恢复加速");
            final FakePlayer deathClone = newPlayer(helper, "boost-death-clone");
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(deathClone, player, true));
            helper.assertFalse(ManaRecovery.hasTripleRecovery(deathClone, ManaAttribute.MANA1)
                    || ManaRecovery.hasTripleRecovery(deathClone, ManaAttribute.MANA3), "死亡克隆应清空三倍恢复加速");
            dimClone.discard();
            deathClone.discard();

            // 4. 瓶装源质果汁：饮用动画，立即恢复当前本源上限 10% 并返还玻璃瓶。
            final ItemStack singleJuice = new ItemStack(TheKerllos.SOURCE_FRUIT_JUICE.get());
            helper.assertTrue(singleJuice.getUseAnimation() == UseAnim.DRINK, "瓶装源质果汁应使用饮用动画");
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 100);
            final ItemStack afterSingleDrink = singleJuice.finishUsingItem(level, player);
            helper.assertTrue(afterSingleDrink.is(Items.GLASS_BOTTLE) && afterSingleDrink.getCount() == 1,
                    "单瓶源质果汁饮用后应原位返还 1 个玻璃瓶");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 300,
                    "上限 2000 饮用源质果汁应立即恢复 10%（+200）至 300");

            final ItemStack stackedJuice = new ItemStack(TheKerllos.SOURCE_FRUIT_JUICE.get(), 2);
            player.getInventory().clearContent();
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 1950);
            final ItemStack afterStackedDrink = stackedJuice.finishUsingItem(level, player);
            helper.assertTrue(afterStackedDrink.is(TheKerllos.SOURCE_FRUIT_JUICE.get()) && afterStackedDrink.getCount() == 1
                            && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1,
                    "堆叠源质果汁饮用应减 1 并将玻璃瓶放入背包");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 2000,
                    "源质果汁饮用恢复不得超过当前本源上限");
        } finally {
            player.discard();
        }
    }
}
