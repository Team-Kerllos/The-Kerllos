// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Reads the actual shipped language JSON; never relies on the server's current locale. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class LanguageResourceGameTests {
    private LanguageResourceGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void everyRegisteredItemHasChineseAndEnglishNames(final GameTestHelper helper) {
        final JsonObject chinese = language(helper, "zh_cn");
        final JsonObject english = language(helper, "en_us");
        helper.assertFalse(TheKerllos.ITEMS.getEntries().isEmpty(), "Item registration must be populated");
        for (final RegistryObject<Item> registration : TheKerllos.ITEMS.getEntries()) {
            final String actualKey = registration.get().getDescriptionId();
            assertTranslation(helper, chinese, actualKey, "zh_cn");
            assertTranslation(helper, english, actualKey, "en_us");
        }
        for (var language : new JsonObject[]{chinese, english}) {
            final String locale = language == chinese ? "zh_cn" : "en_us";
            var tank = language.get("tooltip.thekerllos.void_mana_tank.stored").getAsString();
            helper.assertTrue(tank.contains("%s / %s") && !tank.contains("mB"), "储罐物品魔力只显示数值");
            for (String key : new String[]{"source", "void", "unordered", "source_cost",
                    "void_cost"}) {
                assertTranslation(helper, language, "jei.thekerllos.ritual." + key, locale);
            }
            for (String key : new String[]{"busy", "need_source_staff", "need_void_staff", "pedestals_not_ready",
                    "insufficient_source", "insufficient_void", "output_mana_overflow", "no_remainder_space",
                    "invalid_recipe"}) {
                assertTranslation(helper, language, "message.thekerllos.ritual." + key, locale);
            }
            for (String key : new String[]{"mana.thekerllos.mana1", "mana.thekerllos.mana2",
                    "mana.thekerllos.mana3", "mana.thekerllos.mana4",
                    "message.thekerllos.mana.insufficient", "message.thekerllos.mana.insufficient_hidden",
                    "message.thekerllos.void_blade.no_target",
                    "tooltip.thekerllos.mana_cost", "tooltip.thekerllos.mana_cost_hidden",
                    "tooltip.thekerllos.equip_max_mana", "tooltip.thekerllos.heart_of_ancient_plants.effect",
                    "death.attack.thekerllos.dissociator", "death.attack.thekerllos.dissociator.player",
                    "config.jade.plugin_thekerllos.construct_pedestal_held_item"}) {
                assertTranslation(helper, language, key, locale);
            }
        }
        final String dissociatorDeath = "%1$s被衍构解离机绞碎吞噬并转化为衍构魔力了，然而用生命换取的衍构魔力并不受世界所认可。";
        helper.assertTrue(dissociatorDeath.equals(chinese.get("death.attack.thekerllos.dissociator").getAsString())
                        && dissociatorDeath.equals(chinese.get("death.attack.thekerllos.dissociator.player").getAsString()),
                "衍构解离机死亡提示中文文案须与约定一致");
        helper.assertTrue("本源仪式".equals(chinese.get("jei.thekerllos.ritual.source").getAsString())
                        && "虚无仪式".equals(chinese.get("jei.thekerllos.ritual.void").getAsString()),
                "JEI 仪式配方组名称应为本源仪式与虚无仪式");
        helper.assertTrue("魔力消耗：%s".equals(chinese.get("jei.thekerllos.ritual.source_cost").getAsString()),
                "JEI 本源仪式应显示魔力消耗文案");
        helper.assertTrue("魔力消耗：%s".equals(chinese.get("jei.thekerllos.ritual.void_cost").getAsString())
                        && "Mana Cost: %s".equals(english.get("jei.thekerllos.ritual.void_cost").getAsString()),
                "JEI 虚无仪式应统一显示魔力消耗且不带 mB 单位");
        helper.assertTrue("魔力消耗：%s".equals(chinese.get("jei.thekerllos.construct_assembly.cost").getAsString())
                        && "Mana Cost: %s".equals(english.get("jei.thekerllos.construct_assembly.cost").getAsString()),
                "JEI 衍构装配应统一显示魔力消耗");
        final String bladeKey = TheKerllos.KERLLOS_BLADE.get().getDescriptionId();
        helper.assertTrue("item.thekerllos.ice_blade".equals(bladeKey), "Ice blade translation must follow its registered ID");
        helper.assertTrue("冰之刃".equals(chinese.get(bladeKey).getAsString()), "Chinese ice blade name must be 冰之刃");
        helper.assertTrue(chinese.get("tooltip.thekerllos.ice_blade.shift").getAsString().contains("Shift")
                && "基础本源武器，长按释放连发冰弹攻击你的敌人".equals(
                        chinese.get("tooltip.thekerllos.ice_blade.effect").getAsString()),
                "冰之刃应提供 Shift 提示与展开说明");
        helper.assertFalse(chinese.has("item.thekerllos.kerllos_blade"), "Chinese language file must not retain the old blade ID");
        helper.assertFalse(english.has("item.thekerllos.kerllos_blade"), "English language file must not retain the old blade ID");
        helper.succeed();
    }

    private static JsonObject language(final GameTestHelper helper, final String locale) {
        final String path = "/assets/" + TheKerllos.MODID + "/lang/" + locale + ".json";
        try (InputStream stream = LanguageResourceGameTests.class.getResourceAsStream(path)) {
            helper.assertTrue(stream != null, "Missing actual language resource " + path);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (final IOException exception) {
            helper.fail("Cannot read language resource " + path + ": " + exception.getMessage());
            throw new IllegalStateException(exception);
        }
    }

    private static void assertTranslation(final GameTestHelper helper, final JsonObject language,
                                          final String key, final String locale) {
        final JsonElement value = language.get(key);
        helper.assertTrue(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                        && !value.getAsString().isBlank(),
                locale + " must contain a nonblank translation for registered item " + key);
    }
}
