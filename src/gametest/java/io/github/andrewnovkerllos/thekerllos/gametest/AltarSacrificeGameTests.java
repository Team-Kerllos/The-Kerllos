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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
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

    /**
     * 碰撞箱必须贴合模型：底座 12×12（y0..4）、颈部 10×10（y4..5）→ 8×8（y5..10）、
     * 十字臂在 y10..16。断言：整体 X/Z 被十字臂撑到 0..1（底座段收进 2/16），
     * 且不存在全高 12×12 或 10×10 的整柱——那是旧版颈部隐形墙的几何来源。
     */
    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void altarCollisionFollowsTheModel(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(9, 3, 6));
        helper.setBlock(new BlockPos(9, 3, 6), TheKerllos.VOID_SACRIFICE_ALTAR.get());
        final VoxelShape shape = helper.getBlockState(new BlockPos(9, 3, 6))
                .getShape(helper.getLevel(), pos);

        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.Y) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.Y) == 1.0d,
                "Collision must span the full block height");
        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.X) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.X) == 1.0d,
                "The cross arms must reach the full block width");
        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.Z) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.Z) == 1.0d,
                "The arm slab must reach the full block depth");
        helper.assertTrue(!shape.isEmpty(), "The altar must have a non-empty collision shape");

        for (final AABB box : shape.toAabbs()) {
            final boolean fullHeight = box.minY == 0.0d && box.maxY == 1.0d;
            final boolean twelveWide = box.minX == 2.0d / 16.0d && box.maxX == 14.0d / 16.0d
                    && box.minZ == 2.0d / 16.0d && box.maxZ == 14.0d / 16.0d;
            final boolean tenWide = box.minX == 3.0d / 16.0d && box.maxX == 13.0d / 16.0d
                    && box.minZ == 3.0d / 16.0d && box.maxZ == 13.0d / 16.0d;
            helper.assertFalse(fullHeight && (twelveWide || tenWide),
                    "No full-height 12x12 or 10x10 pillar may exist: the neck narrows like the model");
        }
        helper.succeed();
    }
}
