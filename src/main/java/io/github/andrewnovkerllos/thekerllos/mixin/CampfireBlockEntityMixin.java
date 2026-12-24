// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mixin;

import io.github.andrewnovkerllos.thekerllos.recipe.SoulCampfireCooking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在灵魂营火服务端烘烤刻开头抢先接管临近完成的铁锭摄魂，沿用原版单次计时并防止原版回退吐出原始铁锭。 */
@Mixin(CampfireBlockEntity.class)
abstract class CampfireBlockEntityMixin {
    // Forge 1.20.1 开发环境使用官方映射，发布环境使用 SRG 名称。
    @Inject(
            method = {
                    "cookTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;)V",
                    "m_155306_(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;)V"
            },
            at = @At("HEAD"),
            remap = false
    )
    private static void thekerllos$tickSoulCampfireCooking(final Level level, final BlockPos pos,
                                                           final BlockState state,
                                                           final CampfireBlockEntity campfire,
                                                           final CallbackInfo ci) {
        SoulCampfireCooking.beforeCookTick(level, pos, state, campfire);
    }
}
