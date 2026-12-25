// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.etching.EtchingRuntimeEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 在物品真实发生耐久损耗时应用蚀刻通用刻印的耐久概率减免/追加损耗，
 * 避免在伤害事件中误修武器或被 0 耗耐久技能/横扫副目标瞬间打爆武器。
 */
@Mixin(ItemStack.class)
abstract class ItemStackEtchingDurabilityMixin {
    @ModifyVariable(
            method = {
                    "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z",
                    "m_220157_(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z"
            },
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            remap = false
    )
    private int thekerllos$adjustEtchingDurability(final int amount) {
        if (amount <= 0) {
            return amount;
        }
        return EtchingRuntimeEvents.adjustDurabilityDamage(
                (ItemStack) (Object) this, amount, RandomSource.createThreadSafe());
    }
}
