// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * 虚无仪式台无条件注册（标签/战利品表引用它，条件注册会刷缺失引用错误）；
 * 未装 ldlib2 时右键不打开 GUI、桥接类不加载。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class DemoRegistryGameTests {
    private DemoRegistryGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void ritualTableIsRegisteredWithoutLdlib2(final GameTestHelper helper) {
        helper.assertTrue(!ModList.get().isLoaded("ldlib2"),
                "The gametest environment must have ldlib2 stripped from the classpath");
        helper.assertTrue(ForgeRegistries.BLOCKS.containsKey(
                        new ResourceLocation(TheKerllos.MODID, "void_ritual_table")),
                "The ritual table must be registered even without ldlib2");
        helper.assertTrue(ForgeRegistries.ITEMS.containsKey(
                        new ResourceLocation(TheKerllos.MODID, "void_ritual_table")),
                "The ritual table item must be registered even without ldlib2");

        // Without ldlib2, right-clicking must be a harmless no-op (no GUI, no crash).
        final BlockPos pos = helper.absolutePos(new BlockPos(9, 3, 4));
        helper.setBlock(new BlockPos(9, 3, 4), DemoRegistry.DEMO_BLOCK.get());
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "demo-registry-test"));
        final InteractionResult result = DemoRegistry.DEMO_BLOCK.get().use(
                helper.getBlockState(new BlockPos(9, 3, 4)), helper.getLevel(), pos, player,
                InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(pos.getX() + 0.5d,
                        pos.getY() + 0.5d, pos.getZ() + 0.5d),
                        net.minecraft.core.Direction.UP, pos, false));
        helper.assertTrue(result != InteractionResult.SUCCESS,
                "Without ldlib2 the ritual table must not open a GUI");
        player.discard();
        helper.succeed();
    }
}
