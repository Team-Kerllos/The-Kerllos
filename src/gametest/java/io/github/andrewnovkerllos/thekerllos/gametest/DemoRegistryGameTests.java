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

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void ritualTableDropsContainedItemsWhenBroken(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(10, 3, 4));
        helper.setBlock(new BlockPos(10, 3, 4), DemoRegistry.DEMO_BLOCK.get());
        final var be = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), pos);
        helper.assertTrue(be != null, "Ritual table must expose its block entity");
        be.getItems().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        be.getItems().setStackInSlot(16, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 2));

        helper.getLevel().removeBlock(pos, false);

        final var drops = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0d));
        helper.assertTrue(drops.stream().anyMatch(e ->
                        e.getItem().is(net.minecraft.world.item.Items.DIAMOND) && e.getItem().getCount() == 3),
                "Breaking the ritual table must drop slot 0 items");
        helper.assertTrue(drops.stream().anyMatch(e ->
                        e.getItem().is(net.minecraft.world.item.Items.EMERALD) && e.getItem().getCount() == 2),
                "Breaking the ritual table must drop slot 16 items");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void ritualTableLoadClampsSizeAndSupportsReviveCaps(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(11, 3, 4));
        helper.setBlock(new BlockPos(11, 3, 4), DemoRegistry.DEMO_BLOCK.get());
        final var be = io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity.at(
                helper.getLevel(), pos);
        helper.assertTrue(be != null, "Ritual table must expose its block entity");

        final net.minecraft.nbt.CompoundTag forged = new net.minecraft.nbt.CompoundTag();
        final net.minecraft.nbt.CompoundTag itemsTag = new net.minecraft.nbt.CompoundTag();
        itemsTag.putInt("Size", 2);
        forged.put("items", itemsTag);
        be.load(forged);
        helper.assertTrue(be.getItems().getSlots() == 17,
                "Forged Size must never shrink the 17-slot ritual table inventory");

        be.invalidateCaps();
        be.reviveCaps();
        helper.assertTrue(be.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER)
                .isPresent(), "reviveCaps must restore item handler capability");
        helper.succeed();
    }
}
