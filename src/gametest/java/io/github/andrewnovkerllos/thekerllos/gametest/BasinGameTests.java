// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Placement, waterlogging and shelf-storage checks for the enrichment basin. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class BasinGameTests {
    private BasinGameTests() {
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinHasFullBlockCollisionAndWaterloggedState(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(8, 3, 8);
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState()
                .setValue(SourceEnrichmentBasinBlock.FACING, Direction.EAST)
                .setValue(SourceEnrichmentBasinBlock.WATERLOGGED, Boolean.TRUE);
        helper.setBlock(pos, state);

        final VoxelShape shape = helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos));
        helper.assertTrue(shape.min(Direction.Axis.X) == 2.0d / 16.0d && shape.max(Direction.Axis.X) == 14.0d / 16.0d,
                "Collision must hug the model by being inset 2px on X");
        helper.assertTrue(shape.min(Direction.Axis.Y) == 0.0d && shape.max(Direction.Axis.Y) == 1.0d,
                "Collision must keep the full height on Y");
        helper.assertTrue(shape.min(Direction.Axis.Z) == 2.0d / 16.0d && shape.max(Direction.Axis.Z) == 14.0d / 16.0d,
                "Collision must hug the model by being inset 2px on Z");

        final BlockState read = helper.getBlockState(pos);
        helper.assertTrue(read.getValue(SourceEnrichmentBasinBlock.FACING) == Direction.EAST,
                "Facing must survive placement");
        helper.assertTrue(read.getValue(SourceEnrichmentBasinBlock.WATERLOGGED),
                "The basin must be waterloggable");
        helper.assertTrue(read.getFluidState().isSource() && read.getFluidState().isEmpty() == false,
                "A waterlogged basin must report a water source fluid state");
        helper.assertTrue(shape.toAabbs().size() > 1,
                "The bowl opening must be carved out of the collision, leaving a rim");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinShelfStoresAndPersistsOneItem(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(10, 3, 8));
        helper.setBlock(new BlockPos(10, 3, 8), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());

        final var blockEntity = helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(blockEntity instanceof SourceEnrichmentBasinBlockEntity,
                "The basin must expose its block entity");
        final SourceEnrichmentBasinBlockEntity basin = (SourceEnrichmentBasinBlockEntity) blockEntity;
        helper.assertTrue(basin.getHeld().isEmpty(), "A new basin starts empty");

        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get(), 1));
        helper.assertTrue(basin.getHeld().is(TheKerllos.ICE_SHARD.get()),
                "The shelf must keep the item that was placed on it");

        final CompoundTag saved = basin.saveWithoutMetadata();
        helper.assertTrue(saved.contains("Held"), "The held item must be written to NBT");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinTankHoldsFiveHundredMillibucketsOfMana(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(7, 3, 12));
        helper.setBlock(new BlockPos(7, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        helper.assertTrue(basin.getTankCapacity(0) == SourceEnrichmentBasinBlockEntity.CAPACITY,
                "The pool must hold exactly 500 mB");
        helper.assertTrue(basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 600),
                IFluidHandler.FluidAction.EXECUTE) == 500,
                "Overfilling must clamp to the 500 mB capacity");
        helper.assertTrue(basin.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE) == 0,
                "Only the four mana fluids may enter the pool");

        helper.assertTrue(basin.fillRatio() == 1.0f, "A full pool reports a fill ratio of 1");
        final float fullSurface = basin.fluidSurfaceY();
        helper.assertTrue(fullSurface > SourceEnrichmentBasinBlockEntity.POOL_FLOOR
                        && fullSurface <= SourceEnrichmentBasinBlockEntity.POOL_TOP,
                "The fluid surface must sit between the pool floor and the rim");

        basin.drain(250, IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(basin.fillRatio() == 0.5f, "Half the fluid gives a fill ratio of 0.5");
        final float halfSurface = basin.fluidSurfaceY();
        helper.assertTrue(halfSurface < fullSurface && halfSurface > SourceEnrichmentBasinBlockEntity.POOL_FLOOR,
                "Less fluid must map to a lower surface inside the pool");

        final CompoundTag saved = basin.saveWithoutMetadata();
        helper.assertTrue(saved.contains("Tank", Tag.TAG_COMPOUND), "The tank must be written to NBT");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void dropWithMatchingManaBecomesFluid(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(9, 3, 12));
        helper.setBlock(new BlockPos(9, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        // A drop carrying 120 source mana: the source basin converts it completely.
        final ItemStack charged = new ItemStack(TheKerllos.ICE_SHARD.get());
        ManaStorage.set(ManaStorage.itemTag(charged), ManaAttribute.MANA1, 120);
        final ItemEntity matching = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.8d, pos.getZ() + 0.5d, charged);
        helper.getLevel().addFreshEntity(matching);
        helper.assertTrue(basin.convertDrop(matching, ManaAttribute.MANA1) == 120,
                "The matching drop must convert its mana into fluid");
        helper.assertTrue(matching.isRemoved(), "The converted drop must be removed");
        helper.assertTrue(basin.getFluid().getAmount() == 120,
                "The basin must hold the converted fluid");
        helper.assertTrue(basin.getFluid().getFluid().isSame(ManaFluids.SOURCE.source.get()),
                "A source basin must produce source fluid");

        // A drop carrying only another attribute is left alone.
        final ItemStack other = new ItemStack(TheKerllos.ICE_SHARD.get());
        ManaStorage.set(ManaStorage.itemTag(other), ManaAttribute.MANA2, 80);
        final ItemEntity foreign = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.8d, pos.getZ() + 0.5d, other);
        helper.getLevel().addFreshEntity(foreign);
        helper.assertTrue(basin.convertDrop(foreign, ManaAttribute.MANA1) == 0,
                "A basin must ignore drops of another nature");
        helper.assertTrue(!foreign.isRemoved(), "The foreign drop must survive");
        helper.assertTrue(basin.getFluid().getAmount() == 120,
                "The foreign drop must not add fluid");

        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void blacklistedItemsAreNeverConverted(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(6, 3, 12));
        helper.setBlock(new BlockPos(6, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        // A weapon is on the enrichment blacklist even when it carries source mana.
        final ItemStack blade = new ItemStack(TheKerllos.KERLLOS_BLADE.get());
        ManaStorage.set(ManaStorage.itemTag(blade), ManaAttribute.MANA1, 90);
        helper.assertTrue(blade.is(TheKerllosTags.ENRICHMENT_BLACKLIST),
                "The blade must be part of the enrichment blacklist");

        final ItemEntity drop = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.8d, pos.getZ() + 0.5d, blade);
        helper.getLevel().addFreshEntity(drop);

        helper.assertTrue(basin.convertDrop(drop, ManaAttribute.MANA1) == 0,
                "A blacklisted item must not be converted");
        helper.assertTrue(!drop.isRemoved(), "A blacklisted item must not be destroyed");
        helper.assertTrue(basin.getFluid().isEmpty(), "A blacklisted item must not fill the pool");

        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void iceShardDropFeedsTenMillibuckets(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(5, 3, 12));
        helper.setBlock(new BlockPos(5, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        final ItemEntity shard = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.ICE_SHARD.get()));
        helper.getLevel().addFreshEntity(shard);

        helper.assertTrue(basin.convertShard(shard) == SourceEnrichmentBasinBlockEntity.ICE_SHARD_MB,
                "An ice shard must yield 10 mB of source mana");
        helper.assertTrue(shard.isRemoved(), "The consumed shard must be deleted");
        helper.assertTrue(basin.getFluid().getAmount() == 10, "The pool must hold the shard's mana");

        // A full stack must pay per item, not once per entity.
        final ItemEntity stack = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.ICE_SHARD.get(), 64));
        helper.getLevel().addFreshEntity(stack);
        helper.assertTrue(basin.convertShard(stack) == 490,
                "A 64 shard stack converts until the 500 mB pool is full");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "The pool is full after the stack");
        helper.assertTrue(stack.getItem().getCount() == 15,
                "The remainder of the stack must stay as a drop");

        // When the pool is already full, no shard may be consumed.
        helper.assertTrue(basin.convertShard(stack) == 0,
                "A full pool must not consume any ice shards");
        helper.assertTrue(stack.getItem().getCount() == 15,
                "All shards must remain untouched when the pool is full");

        // When fewer than 10 mB remain free, one shard tops off the pool and is consumed.
        basin.drain(5, IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(basin.getFluid().getAmount() == 495, "Pool should now have 5 mB free");
        helper.assertTrue(basin.convertShard(stack) == 5,
                "With 5 mB free, a shard must top off the pool by 5 mB");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "The pool must be completely full");
        helper.assertTrue(stack.getItem().getCount() == 14,
                "Exactly one shard must be consumed to top off the remaining 5 mB");
        stack.discard();

        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void ironAlloysIntoFrostSteelOnlyWithCatalyst(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(11, 3, 12));
        helper.setBlock(new BlockPos(11, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        helper.assertTrue(basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 150),
                IFluidHandler.FluidAction.EXECUTE) == 150, "The basin must accept 150 mB");

        final ItemEntity ingot = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.IRON_INGOT));
        helper.getLevel().addFreshEntity(ingot);

        helper.assertTrue(basin.tryAlloyIron(ingot) == 0,
                "Without the ice shard catalyst the alloy must not happen");
        helper.assertTrue(!ingot.isRemoved(), "The ingot must survive without a catalyst");

        // Plant the catalyst on the shelf; it must never be consumed.
        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        helper.assertTrue(basin.tryAlloyIron(ingot) == 1, "With the catalyst the alloy must happen");
        helper.assertTrue(ingot.isRemoved(), "The iron ingot must be consumed");
        helper.assertTrue(basin.getFluid().getAmount() == 50, "150 - 100 = 50 mB must remain");
        helper.assertTrue(basin.getHeld().is(TheKerllos.ICE_SHARD.get()),
                "The catalyst on the shelf must survive the craft");

        final java.util.List<ItemEntity> outputs = helper.getLevel().getEntitiesOfClass(
                ItemEntity.class, new net.minecraft.world.phys.AABB(
                        pos.getX() - 2, pos.getY() - 1, pos.getZ() - 2,
                        pos.getX() + 3, pos.getY() + 3, pos.getZ() + 3));
        helper.assertTrue(outputs.stream().anyMatch(entity ->
                        entity.getItem().is(TheKerllos.FROST_STEEL_INGOT.get())),
                "A frost steel ingot must be dropped beside the basin");

        // A whole stack must pay per item, never one product for the entire stack.
        final BlockPos stackPos = helper.absolutePos(new BlockPos(13, 3, 12));
        helper.setBlock(new BlockPos(13, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity stackBasin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(stackPos);
        stackBasin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500),
                IFluidHandler.FluidAction.EXECUTE);
        stackBasin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        final ItemEntity stackOfIron = new ItemEntity(helper.getLevel(),
                stackPos.getX() + 0.5d, stackPos.getY() + 0.9d, stackPos.getZ() + 0.5d,
                new ItemStack(Items.IRON_INGOT, 64));
        helper.getLevel().addFreshEntity(stackOfIron);

        helper.assertTrue(stackBasin.tryAlloyIron(stackOfIron) == 5,
                "500 mB must produce five ingots from a 64 stack, not a single ingot");
        helper.assertTrue(stackBasin.getFluid().isEmpty(), "All 500 mB must be spent");
        helper.assertTrue(stackOfIron.getItem().getCount() == 59,
                "The unconverted remainder of the stack must stay in the drop");

        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void redglowChargesIntoPoweredDustWithRedstoneTorch(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(13, 3, 12));
        helper.setBlock(new BlockPos(13, 3, 12), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500),
                IFluidHandler.FluidAction.EXECUTE);

        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get(), 2));
        helper.getLevel().addFreshEntity(dust);

        helper.assertTrue(basin.tryChargeRedglow(dust) == 0,
                "Without the redstone torch catalyst the charge must not happen");
        helper.assertTrue(!dust.isRemoved(), "The powder must survive without a catalyst");

        // Plant the catalyst on the shelf; it must never be consumed.
        basin.setHeld(new ItemStack(Items.REDSTONE_TORCH));
        helper.assertTrue(basin.tryChargeRedglow(dust) == 1,
                "500 mB must charge exactly one powder out of a two-item stack");
        helper.assertTrue(basin.getFluid().isEmpty(), "All 500 mB must be spent");
        helper.assertTrue(dust.getItem().getCount() == 1,
                "The unconverted remainder of the stack must stay in the drop");
        helper.assertTrue(basin.getHeld().is(Items.REDSTONE_TORCH),
                "The catalyst on the shelf must survive the charge");

        final java.util.List<ItemEntity> outputs = helper.getLevel().getEntitiesOfClass(
                ItemEntity.class, new net.minecraft.world.phys.AABB(
                        pos.getX() - 2, pos.getY() - 1, pos.getZ() - 2,
                        pos.getX() + 3, pos.getY() + 3, pos.getZ() + 3));
        final ItemEntity product = outputs.stream()
                .filter(entity -> entity.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()))
                .findFirst().orElseThrow(() -> new AssertionError("The powered powder must drop"));
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(product.getItem()),
                        ManaAttribute.MANA1) == SourceEnrichmentBasinBlockEntity.CHARGED_DUST_MANA,
                "Every powered powder must carry 500 source mana");
        helper.succeed();
    }

    /**
     * 充能产物带着 500 本源魔力，若掉在池扫描 AABB 内会被下一轮 serverTick 重新吸收销毁
     * （H1 配方失效缺陷）。这里推进真实 tick，验证产物在后续扫描中存活。
     */
    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void chargedDustSurvivesTheNextPoolScan(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(14, 3, 13));
        helper.setBlock(new BlockPos(14, 3, 13), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500),
                IFluidHandler.FluidAction.EXECUTE);
        basin.setHeld(new ItemStack(Items.REDSTONE_TORCH));

        final ItemEntity dust = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get(), 1));
        helper.getLevel().addFreshEntity(dust);
        helper.assertTrue(basin.tryChargeRedglow(dust) == 1,
                "The powder must charge once with the catalyst on the shelf");
        dust.discard();

        // Let real server ticks run (the basin scans the pool every 5 ticks). If the charged
        // product were dropped inside the scan AABB it would be absorbed and destroyed here.
        helper.runAfterDelay(12, () -> {
            final java.util.List<ItemEntity> products = helper.getLevel().getEntitiesOfClass(
                    ItemEntity.class, new net.minecraft.world.phys.AABB(
                            pos.getX() - 2, pos.getY() - 1, pos.getZ() - 2,
                            pos.getX() + 4, pos.getY() + 3, pos.getZ() + 4));
            helper.assertTrue(products.stream().anyMatch(
                            entity -> entity.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get())),
                    "The charged powder must survive the following pool scans");
            helper.assertTrue(basin.getFluid().isEmpty(),
                    "The product's 500 mana must not be re-absorbed into the pool");
            helper.succeed();
        });
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinTopsUpWhenNearlyFull(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(6, 3, 11));
        helper.setBlock(new BlockPos(6, 3, 11), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 491),
                IFluidHandler.FluidAction.EXECUTE);

        final ItemStack shard = new ItemStack(TheKerllos.ICE_SHARD.get());
        ManaStorage.set(ManaStorage.itemTag(shard), ManaAttribute.MANA1, 10);
        final ItemEntity drop = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d, shard);
        helper.getLevel().addFreshEntity(drop);

        final int converted = basin.convertDrop(drop, ManaAttribute.MANA1);
        helper.assertTrue(converted == 9, "Only the 9 mB of free space must be filled");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "The pool must end up full");
        helper.assertTrue(!drop.isRemoved(), "The partially converted item must stay in the pool");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(drop.getItem()), ManaAttribute.MANA1)
                        == 1,
                "The leftover 1 mB must stay on the item");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void cauldronAndWaterBucketMakeCrystalCauldron(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(5, 3, 5));
        helper.setBlock(new BlockPos(5, 3, 5), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500),
                IFluidHandler.FluidAction.EXECUTE);

        final ItemEntity cauldron = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d,
                new ItemStack(Items.CAULDRON));
        final ItemEntity bucket = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.55d, pos.getY() + 1.0d, pos.getZ() + 0.55d,
                new ItemStack(Items.WATER_BUCKET));
        helper.getLevel().addFreshEntity(cauldron);
        helper.getLevel().addFreshEntity(bucket);

        // Drive the recipe directly instead of waiting for the periodic scan: entity physics
        // in a GameTest structure (items bouncing out of the pool mouth) made the timed check flaky.
        helper.assertTrue(basin.tryMakeCrystalCauldron(java.util.List.of(cauldron, bucket)) == 1,
                "One cauldron + one water bucket must craft a crystal cauldron");
        helper.assertTrue(basin.getFluid().isEmpty(), "The full 500 mB must be spent");
        helper.assertTrue(cauldron.isRemoved() && bucket.isRemoved(),
                "Both the cauldron and the water bucket must be consumed");

        final java.util.List<ItemEntity> outputs = helper.getLevel().getEntitiesOfClass(
                ItemEntity.class, new net.minecraft.world.phys.AABB(
                        pos.getX() - 2, pos.getY(), pos.getZ() - 2,
                        pos.getX() + 3, pos.getY() + 3, pos.getZ() + 3));
        helper.assertTrue(outputs.stream().anyMatch(entity ->
                        entity.getItem().is(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get())),
                "A crystal cauldron must drop above the pool");
        helper.assertTrue(outputs.stream().anyMatch(entity ->
                        entity.getItem().is(Items.BUCKET)),
                "An empty bucket must drop above the pool");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinUsePreservesItemComponents(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(12, 3, 8));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState()
                .setValue(SourceEnrichmentBasinBlock.FACING, Direction.NORTH);
        helper.setBlock(new BlockPos(12, 3, 8), state);

        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "basin-test"));
        player.setPos(pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d);
        player.getAbilities().instabuild = false;

        // A named, enchanted and partially damaged sword: every component must survive
        // the round trip onto the shelf and back into the player's inventory.
        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setHoverName(Component.literal("Test Blade"));
        sword.enchant(Enchantments.SHARPNESS, 3);
        sword.setDamageValue(25);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        // Placement shrinks the hand stack, which mutates it to EMPTY; compare against a
        // snapshot so the assertions below still describe the original stack.
        final ItemStack expected = sword.copy();

        final var blockEntity = helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(blockEntity instanceof SourceEnrichmentBasinBlockEntity,
                "The basin must expose its block entity");
        final SourceEnrichmentBasinBlockEntity basin = (SourceEnrichmentBasinBlockEntity) blockEntity;

        TheKerllos.SOURCE_ENRICHMENT_BASIN.get().use(state, helper.getLevel(), pos, player,
                InteractionHand.MAIN_HAND, BlockHitResult.miss(Vec3.atCenterOf(pos), Direction.UP, pos));
        helper.assertTrue(!basin.getHeld().isEmpty(), "Use with an item must place it on the shelf");
        helper.assertTrue(ItemStack.isSameItemSameTags(basin.getHeld(), expected),
                "The shelf copy must keep name, enchantment and durability components");

        // Sneak-use with the now empty hand must return the item with all components intact.
        player.setShiftKeyDown(true);
        TheKerllos.SOURCE_ENRICHMENT_BASIN.get().use(state, helper.getLevel(), pos, player,
                InteractionHand.MAIN_HAND, BlockHitResult.miss(Vec3.atCenterOf(pos), Direction.UP, pos));
        helper.assertTrue(basin.getHeld().isEmpty(), "Sneak-use must clear the shelf");
        final ItemStack returned = player.getInventory().items.stream()
                .filter(stack -> stack.is(Items.IRON_SWORD))
                .findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.isSameItemSameTags(returned, expected),
                "The returned item must keep every component it had before placement");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinLoadIgnoresWrongTypedHeldTag(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(12, 3, 8));
        helper.setBlock(new BlockPos(12, 3, 8), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final var blockEntity = helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(blockEntity instanceof SourceEnrichmentBasinBlockEntity,
                "The basin must expose its block entity");
        final SourceEnrichmentBasinBlockEntity basin = (SourceEnrichmentBasinBlockEntity) blockEntity;

        // A corrupted save (e.g. /data merge writing Held as an int) must load as an empty shelf,
        // not throw and break chunk loading.
        final CompoundTag corrupt = new CompoundTag();
        corrupt.putInt("Held", 5);
        basin.load(corrupt);
        helper.assertTrue(basin.getHeld().isEmpty(),
                "A wrong-typed Held tag must be ignored instead of crashing the load");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void basinDropsOnlyWhenBroken(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(12, 3, 8));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState();
        helper.setBlock(new BlockPos(12, 3, 8), state);
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        // The block itself must come back from its loot table when mined with a pickaxe.
        final java.util.List<ItemStack> mined = net.minecraft.world.level.block.Block.getDrops(
                state, helper.getLevel(), pos, null, null, new ItemStack(Items.NETHERITE_PICKAXE));
        helper.assertTrue(mined.stream().anyMatch(stack -> stack.is(TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get())),
                "Breaking with a pickaxe must drop the basin item itself");

        // Removing the basin must pop the item resting on its shelf into the world.
        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        helper.getLevel().removeBlock(pos, false);
        final java.util.List<ItemEntity> popped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(8.0d),
                item -> item.getItem().is(TheKerllos.ICE_SHARD.get()));
        helper.assertTrue(!popped.isEmpty(),
                "Removing the basin must drop the item that was resting on its shelf");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void interruptedConversionCannotDuplicateMana(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(12, 3, 8));
        helper.setBlock(new BlockPos(12, 3, 8), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        // 490 of 500 mB already inside: only one item's share (10 mB) fits.
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 490), IFluidHandler.FluidAction.EXECUTE);

        // Ten items, each carrying 10 source mana (per-item mana NBT).
        final ItemStack charged = new ItemStack(TheKerllos.ICE_SHARD.get(), 10);
        ManaStorage.set(ManaStorage.itemTag(charged), ManaAttribute.MANA1, 10);
        final ItemEntity drop = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.8d, pos.getZ() + 0.5d, charged);
        helper.getLevel().addFreshEntity(drop);

        helper.assertTrue(basin.convertDrop(drop, ManaAttribute.MANA1) == 10,
                "Only the 10 mB that fits may be converted");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "The pool must be full afterwards");
        helper.assertTrue(drop.getItem().getCount() == 9, "Nine unconverted items must remain");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(drop.getItem()), ManaAttribute.MANA1) == 10,
                "Each remaining item must keep its 10 per-item mana");

        // Partial fill on a stacked drop splits out one partially drained item without altering the rest.
        final BlockPos splitPos = helper.absolutePos(new BlockPos(10, 3, 8));
        // Clear any leftover drops from prior GameTest runs sharing run-gametest/world.
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(splitPos).inflate(1.5d))) {
            if (stale != drop) {
                stale.discard();
            }
        }
        helper.setBlock(new BlockPos(10, 3, 8), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity splitBasin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(splitPos);
        splitBasin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 495), IFluidHandler.FluidAction.EXECUTE);
        final ItemStack stacked = new ItemStack(TheKerllos.ICE_SHARD.get(), 2);
        ManaStorage.set(ManaStorage.itemTag(stacked), ManaAttribute.MANA1, 10);
        final ItemEntity stackedDrop = new ItemEntity(helper.getLevel(),
                splitPos.getX() + 0.5d, splitPos.getY() + 0.8d, splitPos.getZ() + 0.5d, stacked);
        helper.getLevel().addFreshEntity(stackedDrop);

        helper.assertTrue(splitBasin.convertDrop(stackedDrop, ManaAttribute.MANA1) == 5,
                "Partial fill must take the 5 mB free space");
        helper.assertTrue(stackedDrop.getItem().getCount() == 1,
                "One unconsumed item must remain in the original drop");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(stackedDrop.getItem()), ManaAttribute.MANA1) == 10,
                "The untouched item in the stack must keep its full 10 mana");
        final java.util.List<ItemEntity> partials = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(splitPos).inflate(1.5d),
                entity -> entity != stackedDrop
                        && entity.getItem().is(TheKerllos.ICE_SHARD.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(entity.getItem()), ManaAttribute.MANA1) == 5);
        helper.assertTrue(partials.size() == 1 && partials.get(0).getItem().getCount() == 1,
                "The partially drained item must split into its own 1-count drop with 5 mana");
        drop.discard();
        stackedDrop.discard();
        partials.forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void sneakTakeWorksEvenWithOffhandItem(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(11, 3, 8));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState();
        helper.setBlock(new BlockPos(11, 3, 8), state);
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));

        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "basin-offhand-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        player.setShiftKeyDown(true);

        final var event = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        helper.assertTrue(event.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.ALLOW,
                "Sneak right-clicking a basin holding an item must allow block use despite offhand shield");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void sourceLogRegisteredWithPillarAxesTagsAndDrop(final GameTestHelper helper) {
        final net.minecraft.world.level.block.Block block = TheKerllos.SOURCE_LOG.get();
        helper.assertTrue(block instanceof net.minecraft.world.level.block.RotatedPillarBlock,
                "source_log must be a RotatedPillarBlock");
        final BlockPos rel = new BlockPos(11, 3, 9);
        final BlockPos abs = helper.absolutePos(rel);
        for (final Direction.Axis axis : Direction.Axis.values()) {
            final BlockState state = block.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, axis);
            helper.setBlock(rel, state);
            helper.assertTrue(helper.getLevel().getBlockState(abs)
                            .getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) == axis,
                    "source_log must preserve axis=" + axis.getName());
        }
        final BlockState yState = block.defaultBlockState();
        helper.assertTrue(yState.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE),
                "source_log must be mineable with axe");
        helper.assertTrue(yState.is(net.minecraft.tags.BlockTags.LOGS)
                        && yState.is(net.minecraft.tags.BlockTags.LOGS_THAT_BURN),
                "source_log must belong to vanilla logs and logs_that_burn block tags");
        final ItemStack item = new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get());
        helper.assertTrue(item.is(net.minecraft.tags.ItemTags.LOGS)
                        && item.is(net.minecraft.tags.ItemTags.LOGS_THAT_BURN),
                "source_log item must belong to vanilla logs and logs_that_burn item tags");
        helper.assertTrue(Float.compare(yState.getDestroySpeed(helper.getLevel(), abs),
                        net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState()
                                .getDestroySpeed(helper.getLevel(), abs)) == 0,
                "source_log destroy speed must match oak log");
        final java.util.List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
                yState, helper.getLevel(), abs, null, null, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(TheKerllos.SOURCE_LOG_ITEM.get()),
                "source_log loot table must drop itself");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 20)
    public static void sourceLeavesRegisteredWithDecayTagsAndShearsDrop(final GameTestHelper helper) {
        final net.minecraft.world.level.block.Block block = TheKerllos.SOURCE_LEAVES.get();
        helper.assertTrue(block instanceof net.minecraft.world.level.block.LeavesBlock,
                "source_leaves must be a LeavesBlock");
        final BlockPos logRel = new BlockPos(11, 3, 9);
        final BlockPos leafRel = new BlockPos(12, 3, 9);
        final BlockPos leafAbs = helper.absolutePos(leafRel);
        helper.setBlock(logRel, TheKerllos.SOURCE_LOG.get());
        helper.setBlock(leafRel, block.defaultBlockState());

        final BlockState leafState = helper.getLevel().getBlockState(leafAbs);
        helper.assertTrue(leafState.is(net.minecraft.tags.BlockTags.LEAVES),
                "source_leaves must belong to #minecraft:leaves block tag");
        helper.assertTrue(leafState.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_HOE),
                "source_leaves must belong to #minecraft:mineable/hoe");
        helper.assertTrue(new ItemStack(TheKerllos.SOURCE_LEAVES_ITEM.get()).is(net.minecraft.tags.ItemTags.LEAVES),
                "source_leaves item must belong to #minecraft:leaves item tag");
        helper.assertTrue(Float.compare(leafState.getDestroySpeed(helper.getLevel(), leafAbs),
                        net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()
                                .getDestroySpeed(helper.getLevel(), leafAbs)) == 0,
                "source_leaves destroy speed must match oak leaves");

        // Adjacent to source_log (#minecraft:logs), LeavesBlock.tick resolves distance=1 so leaves stay supported.
        leafState.tick(helper.getLevel(), leafAbs, helper.getLevel().random);
        helper.assertTrue(helper.getLevel().getBlockState(leafAbs)
                        .getValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE) == 1,
                "source_leaves next to source_log must resolve distance=1");

        // Shears and Silk Touch drop the leaf block; bare hand does not.
        final java.util.List<ItemStack> shearDrops = net.minecraft.world.level.block.Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, new ItemStack(Items.SHEARS));
        helper.assertTrue(shearDrops.size() == 1 && shearDrops.get(0).is(TheKerllos.SOURCE_LEAVES_ITEM.get()),
                "Shearing source_leaves must drop itself");

        final ItemStack silkHoe = new ItemStack(Items.IRON_HOE);
        silkHoe.enchant(Enchantments.SILK_TOUCH, 1);
        final java.util.List<ItemStack> silkDrops = net.minecraft.world.level.block.Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, silkHoe);
        helper.assertTrue(silkDrops.size() == 1 && silkDrops.get(0).is(TheKerllos.SOURCE_LEAVES_ITEM.get()),
                "Silk Touch on source_leaves must drop itself");

        final java.util.List<ItemStack> handDrops = net.minecraft.world.level.block.Block.getDrops(
                leafState, helper.getLevel(), leafAbs, null, null, ItemStack.EMPTY);
        helper.assertTrue(handDrops.stream().noneMatch(s -> s.is(TheKerllos.SOURCE_LEAVES_ITEM.get())),
                "Bare-hand break must not drop source_leaves block");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void sourceSaplingGrowsSourceTreeAndLeavesDropSapling(final GameTestHelper helper) {
        final net.minecraft.world.level.block.Block saplingBlock = TheKerllos.SOURCE_SAPLING.get();
        helper.assertTrue(saplingBlock instanceof net.minecraft.world.level.block.SaplingBlock,
                "source_sapling must be a SaplingBlock");
        final BlockPos dirtRel = new BlockPos(8, 1, 8);
        final BlockPos saplingRel = new BlockPos(8, 2, 8);
        final BlockPos saplingAbs = helper.absolutePos(saplingRel);
        helper.setBlock(dirtRel, net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        final BlockState readySapling = saplingBlock.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SaplingBlock.STAGE, 1);
        helper.setBlock(saplingRel, readySapling);

        helper.assertTrue(readySapling.is(net.minecraft.tags.BlockTags.SAPLINGS),
                "source_sapling must belong to #minecraft:saplings block tag");
        helper.assertTrue(new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get())
                        .is(net.minecraft.tags.ItemTags.SAPLINGS),
                "source_sapling item must belong to #minecraft:saplings item tag");

        final java.util.List<ItemStack> saplingDrops = net.minecraft.world.level.block.Block.getDrops(
                readySapling, helper.getLevel(), saplingAbs, null, null, ItemStack.EMPTY);
        helper.assertTrue(saplingDrops.size() == 1
                        && saplingDrops.get(0).is(TheKerllos.SOURCE_SAPLING_ITEM.get()),
                "source_sapling must drop itself");

        // Trigger real vanilla 1x1 tree growth via SaplingBlock.advanceTree -> SourceTreeGrower -> source_tree.
        ((net.minecraft.world.level.block.SaplingBlock) saplingBlock).advanceTree(
                helper.getLevel(), saplingAbs, readySapling, net.minecraft.util.RandomSource.create(20261208L));

        helper.assertTrue(helper.getLevel().getBlockState(saplingAbs.below())
                        .is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK),
                "Growing a 1x1 source tree must not replace the ground block underneath");

        int trunkColumn = 0;
        for (int dy = 0; dy <= 12; dy++) {
            if (helper.getLevel().getBlockState(saplingAbs.above(dy)).is(TheKerllos.SOURCE_LOG.get())) {
                trunkColumn++;
            } else {
                break;
            }
        }
        int leaves = 0;
        int unsupportedLeaves = 0;
        int straySideLogs = 0;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = 0; dy <= 18; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    final BlockPos p = saplingAbs.offset(dx, dy, dz);
                    final BlockState s = helper.getLevel().getBlockState(p);
                    if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                        leaves++;
                        if (s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                                || !io.github.andrewnovkerllos.thekerllos.block.SourceLeavesBlock
                                        .isSupported(helper.getLevel(), p, s)) {
                            unsupportedLeaves++;
                        }
                    } else if (s.is(TheKerllos.SOURCE_LOG.get()) && (dx != 0 || dz != 0)) {
                        straySideLogs++;
                    }
                }
            }
        }
        helper.assertTrue(trunkColumn >= 6 && trunkColumn <= 10,
                "1x1 source tree trunk column must be 6..10 with no extra top core, got " + trunkColumn);
        helper.assertTrue(straySideLogs == 0,
                "1x1 source tree must keep a pure straight trunk with no artificial cross/X crown ribs, stray="
                        + straySideLogs);
        helper.assertTrue(leaves >= 40, "1x1 crystal cluster crown must place source_leaves, got " + leaves);
        helper.assertTrue(unsupportedLeaves == 0,
                "Every generated 1x1 source_leaves block must be non-persistent and log-supported, unsupported="
                        + unsupportedLeaves);

        // Verify source_leaves loot table drops source_sapling when mined normally (no shears / silk touch).
        final BlockState leafState = TheKerllos.SOURCE_LEAVES.get().defaultBlockState();
        boolean droppedSapling = false;
        for (int i = 0; i < 200; i++) {
            final java.util.List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
                    leafState, helper.getLevel(), saplingAbs, null, null, ItemStack.EMPTY);
            if (drops.stream().anyMatch(stack -> stack.is(TheKerllos.SOURCE_SAPLING_ITEM.get()))) {
                droppedSapling = true;
                break;
            }
        }
        helper.assertTrue(droppedSapling, "Breaking source_leaves normally must be able to drop source_sapling");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 40)
    public static void megaSourceTreeGrows2x2WithSideRootsBranchesAndPreservesGround(final GameTestHelper helper) {
        final net.minecraft.world.level.block.SaplingBlock saplingBlock =
                (net.minecraft.world.level.block.SaplingBlock) TheKerllos.SOURCE_SAPLING.get();
        final BlockPos originRel = new BlockPos(23, 2, 23);
        final BlockPos originAbs = helper.absolutePos(originRel);
        final BlockState readySapling = saplingBlock.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SaplingBlock.STAGE, 1);

        // Test 6 diverse seeds to cover intact/shattered, radii 6..9, layers 7..11, and branches.
        final long[] seeds = {20261209L, 20261210L, 20261211L, 20261212L, 20261213L, 20261214L};
        int treesWithBranches = 0;
        for (final long seed : seeds) {
            // Reset test volume before each seed.
            for (int dx = -14; dx <= 15; dx++) {
                for (int dy = 0; dy <= 28; dy++) {
                    for (int dz = -14; dz <= 15; dz++) {
                        helper.getLevel().setBlock(originAbs.offset(dx, dy, dz),
                                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    helper.setBlock(originRel.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
                    helper.setBlock(originRel.offset(dx, 0, dz), readySapling);
                }
            }

            saplingBlock.advanceTree(helper.getLevel(), originAbs, readySapling,
                    net.minecraft.util.RandomSource.create(seed));

            // Ground blocks under all 4 saplings must remain grass blocks.
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    helper.assertTrue(helper.getLevel().getBlockState(originAbs.offset(dx, -1, dz))
                                    .is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK),
                            "seed=" + seed + " 2x2 mega source tree must not modify ground block at (" + dx + "," + dz + ")");
                }
            }

            // 2x2 trunk must reach at least height 9 (1.5x of 6).
            for (int y = 0; y < 9; y++) {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        helper.assertTrue(helper.getLevel().getBlockState(originAbs.offset(dx, y, dz))
                                        .is(TheKerllos.SOURCE_LOG.get()),
                                "seed=" + seed + " 2x2 trunk must be solid source_log at (" + dx + "," + y + "," + dz + ")");
                    }
                }
            }

            // Side roots (1..3 tall source_log) must exist on at least 2 of the 8 side columns at y=0.
            final int[][] sideOffsets = {{-1, 0}, {-1, 1}, {2, 0}, {2, 1}, {0, -1}, {1, -1}, {0, 2}, {1, 2}};
            int sideRootCount = 0;
            for (final int[] off : sideOffsets) {
                if (helper.getLevel().getBlockState(originAbs.offset(off[0], 0, off[1])).is(TheKerllos.SOURCE_LOG.get())) {
                    sideRootCount++;
                    helper.assertFalse(helper.getLevel().getBlockState(originAbs.offset(off[0], 3, off[1]))
                                    .is(TheKerllos.SOURCE_LOG.get()),
                            "seed=" + seed + " 2x2 side root must not exceed 3 blocks tall");
                }
            }
            helper.assertTrue(sideRootCount >= 2,
                    "seed=" + seed + " 2x2 mega source tree must generate side roots, got " + sideRootCount);

            // Verify massive crystal cluster canopy + extended log support + pure 2x2 trunk top (no cross/X ribs).
            int leaves = 0;
            int unsupportedLeaves = 0;
            int outerBranchLogs = 0;
            int uncappedCrownOrTipLogs = 0;
            int trunkHeight = 0;
            for (int y = 0; y <= 20; y++) {
                if (helper.getLevel().getBlockState(originAbs.above(y)).is(TheKerllos.SOURCE_LOG.get())) {
                    trunkHeight++;
                } else {
                    break;
                }
            }
            helper.assertTrue(trunkHeight >= 9 && trunkHeight <= 15,
                    "seed=" + seed + " 2x2 trunk height must be 9..15, got " + trunkHeight);

            int topCrossOrDiagRibs = 0;
            BlockPos sampleOuterLeaf = null;
            for (int dx = -14; dx <= 15; dx++) {
                for (int dy = 0; dy <= 28; dy++) {
                    for (int dz = -14; dz <= 15; dz++) {
                        final BlockPos p = originAbs.offset(dx, dy, dz);
                        final BlockState s = helper.getLevel().getBlockState(p);
                        if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                            leaves++;
                            if (sampleOuterLeaf == null && Math.abs(dx) >= 5) {
                                sampleOuterLeaf = p;
                            }
                            if (s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                                    || !io.github.andrewnovkerllos.thekerllos.block.SourceLeavesBlock
                                            .isSupported(helper.getLevel(), p, s)) {
                                unsupportedLeaves++;
                            }
                        } else if (s.is(TheKerllos.SOURCE_LOG.get())) {
                            final int distFromTrunk = Math.max(
                                    dx < 0 ? -dx : Math.max(0, dx - 1),
                                    dz < 0 ? -dz : Math.max(0, dz - 1));
                            if (dy >= 4 && dy <= 16 && distFromTrunk >= 4) {
                                outerBranchLogs++;
                            }
                            // No artificial cross/X rib logs at the top of the 2x2 trunk (dy >= trunkHeight - 2 and adjacent to trunk).
                            if (dy >= trunkHeight - 1 && distFromTrunk >= 1 && distFromTrunk <= 2) {
                                topCrossOrDiagRibs++;
                            }
                            final BlockState above = helper.getLevel().getBlockState(p.above());
                            final boolean isInnerBranchStem = dy >= 4 && dy <= 14 && distFromTrunk >= 1 && distFromTrunk <= 2
                                    && s.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)
                                            != Direction.Axis.Y;
                            if (dy >= 4 && !isInnerBranchStem
                                    && !above.is(TheKerllos.SOURCE_LOG.get())
                                    && !above.is(TheKerllos.SOURCE_LEAVES.get())) {
                                uncappedCrownOrTipLogs++;
                            }
                        }
                    }
                }
            }
            helper.assertTrue(topCrossOrDiagRibs == 0,
                    "seed=" + seed + " 2x2 trunk top must not have fixed cross/X crown ribs, found=" + topCrossOrDiagRibs);
            helper.assertTrue(leaves >= 200,
                    "seed=" + seed + " 2x2 crystal cluster crown must place dense source_leaves, got " + leaves);
            helper.assertTrue(unsupportedLeaves == 0,
                    "seed=" + seed + " every generated 2x2 source_leaves must be log-supported, unsupported="
                            + unsupportedLeaves);
            helper.assertTrue(uncappedCrownOrTipLogs == 0,
                    "seed=" + seed + " main trunk top and upturned branch tips must all be leaf-wrapped, uncapped="
                            + uncappedCrownOrTipLogs);
            if (outerBranchLogs >= 1) {
                treesWithBranches++;
            }
            // On last seed, remove all logs & set all leaves distance=7 to prove chopped canopy still decays naturally.
            if (seed == seeds[seeds.length - 1] && sampleOuterLeaf != null) {
                for (int dx = -14; dx <= 15; dx++) {
                    for (int dy = 0; dy <= 28; dy++) {
                        for (int dz = -14; dz <= 15; dz++) {
                            final BlockPos p = originAbs.offset(dx, dy, dz);
                            final BlockState s = helper.getLevel().getBlockState(p);
                            if (s.is(TheKerllos.SOURCE_LOG.get())) {
                                helper.getLevel().setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                            } else if (s.is(TheKerllos.SOURCE_LEAVES.get())) {
                                helper.getLevel().setBlock(p,
                                        s.setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 7), 2);
                            }
                        }
                    }
                }
                final BlockState detached = helper.getLevel().getBlockState(sampleOuterLeaf);
                helper.assertFalse(io.github.andrewnovkerllos.thekerllos.block.SourceLeavesBlock
                                .isSupported(helper.getLevel(), sampleOuterLeaf, detached),
                        "Once logs are removed, outer source_leaves must no longer be supported and will decay");
            }
        }
        helper.assertTrue(treesWithBranches >= 1,
                "At least one seeded 2x2 mega source tree must exhibit upper-middle branches extending >= 4 blocks");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void sourceWoodKitStrippingTagsLootAndRecipesWork(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(4, 2, 4);
        final BlockPos abs = helper.absolutePos(rel);

        // 1. Axe stripping preserves AXIS for both source_log -> stripped_source_log and source_wood -> stripped_source_wood.
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "source-wood-strip-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        final var stripCtx = new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));

        final BlockState logX = TheKerllos.SOURCE_LOG.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X);
        final BlockState strippedLog = logX.getToolModifiedState(stripCtx, net.minecraftforge.common.ToolActions.AXE_STRIP, true);
        helper.assertTrue(strippedLog != null
                        && strippedLog.is(TheKerllos.STRIPPED_SOURCE_LOG.get())
                        && strippedLog.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) == Direction.Axis.X,
                "Stripping source_log must yield stripped_source_log preserving axis=x");

        final BlockState woodZ = TheKerllos.SOURCE_WOOD.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Z);
        final BlockState strippedWood = woodZ.getToolModifiedState(stripCtx, net.minecraftforge.common.ToolActions.AXE_STRIP, true);
        helper.assertTrue(strippedWood != null
                        && strippedWood.is(TheKerllos.STRIPPED_SOURCE_WOOD.get())
                        && strippedWood.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) == Direction.Axis.Z,
                "Stripping source_wood must yield stripped_source_wood preserving axis=z");
        player.discard();

        // 2. Vanilla block & item tags.
        helper.assertTrue(TheKerllos.SOURCE_WOOD.get().defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS_THAT_BURN)
                        && TheKerllos.STRIPPED_SOURCE_LOG.get().defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS)
                        && TheKerllos.STRIPPED_SOURCE_WOOD.get().defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS),
                "All source log/wood variants must belong to vanilla log tags");
        helper.assertTrue(TheKerllos.SOURCE_PLANKS.get().defaultBlockState().is(net.minecraft.tags.BlockTags.PLANKS)
                        && new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get()).is(net.minecraft.tags.ItemTags.PLANKS),
                "source_planks must belong to #minecraft:planks");
        helper.assertTrue(TheKerllos.SOURCE_STAIRS.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WOODEN_STAIRS)
                        && TheKerllos.SOURCE_SLAB.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WOODEN_SLABS)
                        && TheKerllos.SOURCE_FENCE.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WOODEN_FENCES)
                        && TheKerllos.SOURCE_FENCE_GATE.get().defaultBlockState().is(net.minecraft.tags.BlockTags.FENCE_GATES)
                        && TheKerllos.SOURCE_PRESSURE_PLATE.get().defaultBlockState()
                                .is(net.minecraft.tags.BlockTags.WOODEN_PRESSURE_PLATES)
                        && TheKerllos.SOURCE_BUTTON.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WOODEN_BUTTONS),
                "All source wood building blocks must carry their vanilla wooden tags");
        helper.assertTrue(TheKerllos.SOURCE_PLANKS.get().defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)
                        && TheKerllos.SOURCE_FENCE.get().defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)
                        && TheKerllos.SOURCE_BUTTON.get().defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE),
                "Source wood kit blocks must be mineable with axe");

        // 3. Loot tables: double slab drops 2, planks drop 1.
        final BlockState doubleSlab = TheKerllos.SOURCE_SLAB.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                        net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
        helper.setBlock(rel, doubleSlab);
        final java.util.List<ItemStack> doubleDrops = net.minecraft.world.level.block.Block.getDrops(
                doubleSlab, helper.getLevel(), abs, null, null, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(doubleDrops.size() == 1
                        && doubleDrops.get(0).is(TheKerllos.SOURCE_SLAB_ITEM.get())
                        && doubleDrops.get(0).getCount() == 2,
                "Double source_slab must drop 2 slabs");

        // 4. All 9 wood crafting recipes are registered with vanilla output counts.
        final var recipes = helper.getLevel().getRecipeManager();
        final var regAccess = helper.getLevel().registryAccess();
        final String[] recipeIds = {
                "source_planks", "source_wood", "stripped_source_wood",
                "source_stairs", "source_slab", "source_fence",
                "source_fence_gate", "source_pressure_plate", "source_button"
        };
        final int[] expectedCounts = {4, 3, 3, 4, 6, 3, 1, 1, 1};
        for (int i = 0; i < recipeIds.length; i++) {
            final var r = recipes.byKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, recipeIds[i]));
            helper.assertTrue(r.isPresent(), "Missing crafting recipe thekerllos:" + recipeIds[i]);
            helper.assertTrue(r.get().getResultItem(regAccess).getCount() == expectedCounts[i],
                    "Recipe " + recipeIds[i] + " must output count " + expectedCounts[i]);
        }
        helper.succeed();
    }
}
