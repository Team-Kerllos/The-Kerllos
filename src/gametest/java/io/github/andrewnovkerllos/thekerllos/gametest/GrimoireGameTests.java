// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.KerllosGrimoire;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class GrimoireGameTests {
    private GrimoireGameTests() {
    }

    @GameTest(batch = "grimoire", template = "tiny", timeoutTicks = 20)
    public static void grimoireRegistration(final GameTestHelper helper) throws ReflectiveOperationException {
        final var item = ForgeRegistries.ITEMS.getValue(KerllosGrimoire.ID);
        helper.assertTrue(item instanceof KerllosGrimoire, "魔导典未注册");
        helper.assertTrue(item.getDefaultInstance().getMaxStackSize() == 1, "魔导典应不可堆叠");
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
        helper.succeed();
    }
}
