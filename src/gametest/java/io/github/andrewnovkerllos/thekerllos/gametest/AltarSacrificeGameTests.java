// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** 献祭台第一条件：范围内生物死亡 + 台面有虚无反应核心 → 给储罐注入虚无魔力。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class AltarSacrificeGameTests {
    private AltarSacrificeGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void deathNearAltarWithCoreFeedsTheTank(final GameTestHelper helper) {
        final BlockPos altarPos = helper.absolutePos(new BlockPos(6, 3, 6));
        helper.setBlock(new BlockPos(6, 3, 6), TheKerllos.VOID_SACRIFICE_ALTAR.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        final BlockPos tankPos = altarPos.offset(1, 0, 0);
        helper.setBlock(new BlockPos(7, 3, 6), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankPos);
        helper.assertTrue(tank.getFluid().isEmpty(), "The tank starts empty");

        final Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.moveTo(altarPos.getX() + 0.5d, altarPos.getY() + 1.0d, altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(pig);
        pig.kill();

        helper.assertTrue(tank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                "Killing a mob next to an altar holding a void core must fill the tank");
        helper.assertTrue(tank.getFluid().getFluid().isSame(ManaFluids.VOID.source.get()),
                "The tank must receive void mana");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void deathWithoutCoreDoesNotFeedTheTank(final GameTestHelper helper) {
        final BlockPos altarPos = helper.absolutePos(new BlockPos(11, 3, 6));
        helper.setBlock(new BlockPos(11, 3, 6), TheKerllos.VOID_SACRIFICE_ALTAR.get());

        final BlockPos tankPos = altarPos.offset(1, 0, 0);
        helper.setBlock(new BlockPos(12, 3, 6), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankPos);

        final Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.moveTo(altarPos.getX() + 0.5d, altarPos.getY() + 1.0d, altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(pig);
        pig.kill();

        helper.assertTrue(tank.getFluid().isEmpty(),
                "Without a void core on the altar nothing may be drawn into the tank");
        helper.succeed();
    }
}
