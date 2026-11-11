// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

/**
 * 第四态物品的 JEI 可见性：未标记玩家看不到它们，配方页里若出现也只留乱码简介。
 * 独立成一个 JEI 插件，避免改动魔力吸收页所在的 {@link TheKerllosJeiPlugin}。
 */
@JeiPlugin
public final class FourthStateJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID =
            new ResourceLocation(TheKerllos.MODID, "fourth_state_visibility");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void onRuntimeAvailable(final IJeiRuntime runtime) {
        FourthStateJeiHider.attach(runtime);
    }

    @Override
    public void onRuntimeUnavailable() {
        FourthStateJeiHider.detach();
    }
}
