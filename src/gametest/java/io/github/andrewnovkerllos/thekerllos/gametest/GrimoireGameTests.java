// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.KerllosGrimoire;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class GrimoireGameTests {
    private GrimoireGameTests() {
    }

    private static CraftingContainer grid() {
        return new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(final Player player, final int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final Player player) {
                return true;
            }
        }, 3, 3);
    }

    @GameTest(batch = "grimoire", template = "tiny", timeoutTicks = 20)
    public static void grimoireRegistration(final GameTestHelper helper) throws ReflectiveOperationException {
        final Item item = ForgeRegistries.ITEMS.getValue(KerllosGrimoire.ID);
        helper.assertTrue(item instanceof KerllosGrimoire, "魔导典未注册");
        helper.assertTrue(item.getDefaultInstance().getMaxStackSize() == 1, "魔导典应不可堆叠");
        helper.assertFalse(ForgeRegistries.ITEMS.containsKey(new ResourceLocation(TheKerllos.MODID, "mana_deducter")),
                "魔力扣除器应已从物品注册表彻底删除");
        helper.assertFalse(SourceEnrichmentBasinBlockEntity.acceptsInput(new ItemStack(item)),
                "魔导典应在富集黑名单中，不能被富集池吸收");
        final List<Component> tooltip = new ArrayList<>();
        item.appendHoverText(new ItemStack(item), helper.getLevel(), tooltip, TooltipFlag.Default.NORMAL);
        helper.assertTrue(tooltip.stream().anyMatch(line ->
                        line.getContents() instanceof TranslatableContents tc
                                && "tooltip.thekerllos.kerllos_grimoire.author".equals(tc.getKey())),
                "魔导典悬浮窗应显示作者署名键 tooltip.thekerllos.kerllos_grimoire.author");
        if (ModList.get().isLoaded("patchouli")) {
            final var get = Class.forName("vazkii.patchouli.api.PatchouliAPI").getMethod("get");
            // getBookStack 返回带书籍 ID 的通用手册，需再从书籍定义解析自定义物品。
            final ItemStack guide = (ItemStack) get.getReturnType().getMethod("getBookStack", ResourceLocation.class)
                    .invoke(get.invoke(null), KerllosGrimoire.ID);
            final Object definition = Class.forName("vazkii.patchouli.common.item.ItemModBook")
                    .getMethod("getBook", ItemStack.class).invoke(null, guide);
            helper.assertTrue(definition != null, "帕秋莉手册未加载魔导典定义");
            final ItemStack book = (ItemStack) definition.getClass().getMethod("getBookItem").invoke(definition);
            helper.assertTrue(book.is(item), "帕秋莉手册未绑定到魔导典物品");
        }
        checkFirstLoginGrant(helper, item);
        checkCraftingFromSingleSourceCrystal(helper, item);
        helper.succeed();
    }

    private static void checkFirstLoginGrant(final GameTestHelper helper, final Item grimoire) {
        final var profile = new GameProfile(UUID.randomUUID(), "grimoire-first");
        final var first = new FakePlayer(helper.getLevel(), profile);
        KerllosGrimoire.grantOnFirstLogin(first);
        helper.assertTrue(first.getInventory().countItem(grimoire) == 1, "首次进档应发放一本魔导典");
        first.getInventory().clearContent();

        final var returning = new FakePlayer(helper.getLevel(), profile);
        returning.load(first.saveWithoutId(new CompoundTag()));
        KerllosGrimoire.grantOnFirstLogin(returning);
        helper.assertTrue(returning.getInventory().countItem(grimoire) == 0, "丢失魔导典后重登不应补发");

        final var playerList = helper.getLevel().getServer().getPlayerList();
        final ServerPlayer reborn = playerList.respawn(first, false);
        KerllosGrimoire.grantOnFirstLogin(reborn);
        helper.assertTrue(reborn.getInventory().countItem(grimoire) == 0, "死亡重生后再登录不应补发魔导典");
        playerList.remove(reborn);

        final var existing = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "grimoire-old"));
        existing.getStats().setValue(existing, Stats.CUSTOM.get(Stats.PLAY_TIME), 100);
        KerllosGrimoire.grantOnFirstLogin(existing);
        helper.assertTrue(existing.getInventory().countItem(grimoire) == 0, "已有游玩记录的旧档不应补发魔导典");

        first.discard();
        returning.discard();
        existing.discard();
    }

    private static void checkCraftingFromSingleSourceCrystal(final GameTestHelper helper, final Item grimoire) {
        final var level = helper.getLevel();
        final CraftingContainer input = grid();
        input.setItem(0, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        final var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow(
                () -> new AssertionError("单个本源结晶应可无序合成凯尔洛斯魔导典"));
        final ItemStack standard = recipe.assemble(input, level.registryAccess());
        helper.assertTrue(standard.is(grimoire) && standard.getCount() == 1, "合成产物应为 1 本凯尔洛斯魔导典");
        helper.assertTrue(SourceCarrier.available(standard) == SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB,
                "标准本源结晶合成魔导典应守恒继承 25 点本源");

        final ItemStack partialCrystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        ManaStorage.set(ManaStorage.itemTag(partialCrystal), ManaAttribute.MANA1, 9);
        input.setItem(0, partialCrystal);
        final ItemStack partial = recipe.assemble(input, level.registryAccess());
        helper.assertTrue(partial.is(grimoire) && ManaStorage.get(ManaStorage.peekItemTag(partial), ManaAttribute.MANA1) == 9,
                "余晶合成魔导典应继承实际余额");
    }
}
