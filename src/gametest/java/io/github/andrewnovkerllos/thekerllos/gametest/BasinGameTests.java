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
import net.minecraft.world.item.Item;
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

import java.util.List;
import java.util.UUID;

/** Placement, waterlogging and shelf-storage checks for the enrichment basin. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class BasinGameTests {
    private BasinGameTests() {
    }

    private static void clearCompactArena(final GameTestHelper helper) {
        final var box = new net.minecraft.world.phys.AABB(
                helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(5, 6, 5))).inflate(2);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y < 6; y++) {
                for (int z = 0; z < 5; z++) {
                    helper.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR);
                }
            }
        }
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void basinTinyCoreSuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkBasinShapeFollowsShelfAndWaterloggedState(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkBasinShelfStoresAndPersistsOneItem(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkBasinTankHoldsFiveHundredMillibucketsOfMana(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkBasinRecipeDisplayMatchesInputs(helper);
        checkBasinUsePreservesItemComponents(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkBasinLoadIgnoresWrongTypedHeldTag(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        checkSneakTakeWorksEvenWithOffhandItem(helper); helper.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void basinCompactSyncSuite(final GameTestHelper helper) {
        checkDropWithMatchingManaBecomesFluid(helper); clearCompactArena(helper);
        checkBlacklistedItemsAreNeverConverted(helper); clearCompactArena(helper);
        checkIceShardDropFeedsTenMillibuckets(helper); clearCompactArena(helper);
        checkIronAlloysIntoFrostSteelOnlyWithCatalyst(helper); clearCompactArena(helper);
        checkRedglowChargesIntoPoweredDustWithRedstoneTorch(helper); clearCompactArena(helper);
        checkBasinTopsUpWhenNearlyFull(helper); clearCompactArena(helper);
        checkCauldronAndWaterBucketMakeCrystalCauldron(helper); clearCompactArena(helper);
        checkSourceSaplingRecipeAcceptsOtherSaplingsAndEachReagent(helper); clearCompactArena(helper);
        checkBlockedSaplingOutletsPreserveInputs(helper); clearCompactArena(helper);
        checkBasinDropsOnlyWhenBroken(helper); clearCompactArena(helper);
        checkInterruptedConversionCannotDuplicateMana(helper); clearCompactArena(helper);
        helper.succeed();
    }

    private static void checkBasinShapeFollowsShelfAndWaterloggedState(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(0, 1, 0);
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState()
                .setValue(SourceEnrichmentBasinBlock.FACING, Direction.EAST)
                .setValue(SourceEnrichmentBasinBlock.WATERLOGGED, Boolean.TRUE);
        helper.setBlock(pos, state);

        final VoxelShape shape = helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos));
        for (final Direction facing : Direction.Plane.HORIZONTAL) {
            final VoxelShape rotated = state.setValue(SourceEnrichmentBasinBlock.FACING, facing)
                    .getShape(helper.getLevel(), helper.absolutePos(pos));
            final var boxes = rotated.toAabbs();
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final double x = 0.5 + side.getStepX() * 7.0 / 16;
                final double z = 0.5 + side.getStepZ() * 7.0 / 16;
                helper.assertTrue(boxes.stream().anyMatch(box -> box.contains(x, 12.5 / 16, z)) == (side == facing),
                        "置物台碰撞应只出现在正面");
            }
        }
        helper.assertTrue(shape.toAabbs().stream().noneMatch(box ->
                box.contains(0.5, 0.9, 0.5) || box.contains(0.2, 0.5, 0.5)),
                "池口和晶柱两旁应留空");
        helper.assertTrue(shape.toAabbs().stream().anyMatch(box -> box.contains(0.5, 11.5 / 16, 0.5)),
                "池底应承接投料");

        final BlockState read = helper.getBlockState(pos);
        helper.assertTrue(read.getValue(SourceEnrichmentBasinBlock.FACING) == Direction.EAST,
                "Facing must survive placement");
        helper.assertTrue(read.getValue(SourceEnrichmentBasinBlock.WATERLOGGED),
                "The basin must be waterloggable");
        helper.assertTrue(read.getFluidState().isSource() && read.getFluidState().isEmpty() == false,
                "A waterlogged basin must report a water source fluid state");
        helper.assertTrue(shape.toAabbs().size() > 1,
                "The bowl opening must be carved out of the collision, leaving a rim");
    }

    @GameTest(template = "compact_arena", timeoutTicks = 20)
    public static void crystalAppearanceTracksSourceMana(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(2, 2, 2);
        final var level = helper.getLevel();
        final var worldPos = helper.absolutePos(pos);
        final var appearance = SourceEnrichmentBasinBlock.SOURCE_CHARGED;
        final var execute = IFluidHandler.FluidAction.EXECUTE;
        helper.setBlock(pos, TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState()
                .setValue(SourceEnrichmentBasinBlock.FACING, Direction.WEST)
                .setValue(SourceEnrichmentBasinBlock.WATERLOGGED, true));
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(worldPos);
        basin.setHeld(new ItemStack(Items.OAK_SAPLING));
        helper.assertTrue(!helper.getBlockState(pos).getValue(appearance), "空池应使用绿宝石色");
        basin.fill(new FluidStack(ManaFluids.VOID.source.get(), 1), execute);
        helper.assertTrue(!helper.getBlockState(pos).getValue(appearance), "虚无魔力不能使本源结晶变色");
        basin.drain(1, execute);
        final var source = new FluidStack(ManaFluids.SOURCE.source.get(), 2);
        basin.fill(source, IFluidHandler.FluidAction.SIMULATE);
        helper.assertTrue(!helper.getBlockState(pos).getValue(appearance), "模拟灌注不能改变外观");
        basin.fill(source, execute);
        helper.assertTrue(helper.getBlockState(pos).getValue(appearance), "存有本源魔力应显示本源结晶色");
        basin.drain(1, execute);
        helper.assertTrue(helper.getBlockState(pos).getValue(appearance), "剩余 1 mB 仍应显示本源结晶色");
        final CompoundTag stored = basin.getUpdateTag();
        basin.drain(1, execute);
        helper.assertTrue(!helper.getBlockState(pos).getValue(appearance), "抽空后应恢复绿宝石色");
        basin.load(stored);
        helper.succeedWhen(() -> {
            final BlockState state = helper.getBlockState(pos);
            helper.assertTrue(state.getValue(appearance), "读取旧存档的本源魔力后应更新外观");
            helper.assertTrue(state.getValue(SourceEnrichmentBasinBlock.FACING) == Direction.WEST
                            && state.getValue(SourceEnrichmentBasinBlock.WATERLOGGED)
                            && level.getBlockEntity(worldPos) == basin && basin.getHeld().is(Items.OAK_SAPLING),
                    "切换外观须保留朝向、含水与置物台物品");
        });
    }

    private static void checkBasinShelfStoresAndPersistsOneItem(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());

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
    }

    private static void checkBasinTankHoldsFiveHundredMillibucketsOfMana(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkDropWithMatchingManaBecomesFluid(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkBlacklistedItemsAreNeverConverted(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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

        // 收割者与虚无之刃必须在黑名单中，且收割者必须在 #minecraft:swords 标签中。
        final ItemStack reaper = new ItemStack(TheKerllos.REAPER.get());
        helper.assertTrue(reaper.is(TheKerllosTags.ENRICHMENT_BLACKLIST)
                        && reaper.is(net.minecraft.tags.ItemTags.SWORDS),
                "Reaper must be in enrichment blacklist and #minecraft:swords");
        helper.assertTrue(new ItemStack(TheKerllos.VOID_BLADE.get()).is(TheKerllosTags.ENRICHMENT_BLACKLIST),
                "Void blade must be explicitly in enrichment blacklist");

        // 任何武器（含模组武器、原版剑/斧/三叉戟/弓/弩与带正攻击力加成的自定义物品）均不得作为魔力来源。
        final ItemStack customWeapon = new ItemStack(Items.STICK);
        customWeapon.addAttributeModifier(
                net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        UUID.randomUUID(), "test_weapon", 5.0d,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION),
                net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        for (final ItemStack weapon : List.of(
                reaper,
                new ItemStack(TheKerllos.VOID_BLADE.get()),
                new ItemStack(TheKerllos.DAY_NIGHT_CYCLE.get()),
                new ItemStack(TheKerllos.TIDAL_OATH.get()),
                new ItemStack(TheKerllos.WIND_PERCH_BOW.get()),
                new ItemStack(TheKerllos.FATE_CROSSBOW.get()),
                new ItemStack(TheKerllos.USURPER.get()),
                new ItemStack(Items.DIAMOND_SWORD),
                new ItemStack(Items.IRON_AXE),
                new ItemStack(Items.TRIDENT),
                new ItemStack(Items.BOW),
                new ItemStack(Items.CROSSBOW),
                customWeapon)) {
            final ItemStack manaWeapon = weapon.copy();
            ManaStorage.set(ManaStorage.itemTag(manaWeapon), ManaAttribute.MANA1, 100);
            helper.assertFalse(SourceEnrichmentBasinBlockEntity.acceptsInput(manaWeapon),
                    "Weapon must never be accepted by enrichment basin: " + manaWeapon.getItem());
            final ItemEntity wDrop = new ItemEntity(helper.getLevel(),
                    pos.getX() + 0.5d, pos.getY() + 0.8d, pos.getZ() + 0.5d, manaWeapon);
            helper.getLevel().addFreshEntity(wDrop);
            helper.assertTrue(basin.convertDrop(wDrop, ManaAttribute.MANA1) == 0
                            && !wDrop.isRemoved() && basin.getFluid().isEmpty(),
                    "Weapon drop must never feed the enrichment basin: " + manaWeapon.getItem());
            wDrop.discard();
        }
    }

    private static void checkIceShardDropFeedsTenMillibuckets(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkIronAlloysIntoFrostSteelOnlyWithCatalyst(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 2));
        helper.setBlock(new BlockPos(1, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
        final BlockPos stackPos = helper.absolutePos(new BlockPos(3, 2, 2));
        helper.setBlock(new BlockPos(3, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkRedglowChargesIntoPoweredDustWithRedstoneTorch(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    /**
     * 充能产物带着 500 本源魔力，若掉在池扫描 AABB 内会被下一轮 serverTick 重新吸收销毁
     * （H1 配方失效缺陷）。这里推进真实 tick，验证产物在后续扫描中存活。
     */
    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void chargedDustSurvivesTheNextPoolScan(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
            helper.assertTrue(basin.getFluid().getAmount() <= SourceEnrichmentBasinBlockEntity.PASSIVE_MB,
                    "Only the scheduled passive gain may enter the pool after charging");
            helper.succeed();
        });
    }

    private static void checkBasinTopsUpWhenNearlyFull(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkCauldronAndWaterBucketMakeCrystalCauldron(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.setBlock(new BlockPos(2, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkSourceSaplingRecipeAcceptsOtherSaplingsAndEachReagent(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final BlockPos worldPos = helper.absolutePos(pos);
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(worldPos);
        final var source = ManaFluids.SOURCE.source.get();
        final var action = IFluidHandler.FluidAction.EXECUTE;
        final ItemStack catalyst = new ItemStack(Items.SPRUCE_SAPLING);
        final List<Item> reagents = List.of(TheKerllos.MYSTIC_LEAF.get(), TheKerllos.ICE_SHARD.get(),
                TheKerllos.ISOMERIC_HONEYCOMB.get());
        // 测试世界可能保留旧掉落物，逐次核对本次反应的净产量。
        final var outputBox = new net.minecraft.world.phys.AABB(worldPos.above());
        final java.util.function.IntSupplier countSaplings = () -> helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, outputBox,
                        drop -> drop.getItem().is(TheKerllos.SOURCE_SAPLING_ITEM.get()))
                .stream().mapToInt(drop -> drop.getItem().getCount()).sum();
        for (final Item ingredient : reagents) {
            final int before = countSaplings.getAsInt();
            final ItemEntity sapling = new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(Items.BIRCH_SAPLING, 2));
            final ItemEntity reagent = new ItemEntity(helper.getLevel(), 0, 0, 0, new ItemStack(ingredient, 2));
            final var drops = List.of(reagent, sapling);
            basin.setHeld(catalyst);
            basin.fill(new FluidStack(source, 499), action);
            helper.assertTrue(basin.tryMakeSourceSapling(drops) == 0 && basin.getFluid().getAmount() == 499,
                    "499 mB 不应触发树苗转化");
            basin.fill(new FluidStack(source, 1), action);
            basin.setHeld(ItemStack.EMPTY);
            helper.assertTrue(basin.tryMakeSourceSapling(drops) == 0, "没有催化剂不应转化");
            basin.setHeld(catalyst);
            helper.assertTrue(basin.tryMakeSourceSapling(List.of(reagent)) == 0
                            && basin.tryMakeSourceSapling(List.of(sapling)) == 0
                            && sapling.getItem().getCount() == 2 && reagent.getItem().getCount() == 2
                            && basin.getFluid().getAmount() == 500,
                    "缺少投入物时不应消耗原料或魔力，催化剂不能代替投入的树苗");
            helper.assertTrue(basin.tryMakeSourceSapling(drops) == 1 && basin.getFluid().isEmpty(),
                    "三种材料中任意一种均可消耗 500 mB 转化");
            helper.assertTrue(sapling.getItem().getCount() == 1 && reagent.getItem().getCount() == 1
                            && basin.getHeld().is(Items.SPRUCE_SAPLING) && basin.getHeld().getCount() == 1,
                    "两种投入物各消耗一件，催化剂保留");
            final int after = countSaplings.getAsInt();
            helper.assertTrue(after == before + 1,
                    ingredient + " 应在池上方新增一株本源树苗，实际数量 " + before + " → " + after);
        }
    }

    @GameTest(template = "compact_arena", timeoutTicks = 45)
    public static void saplingCatalystPreservesIngredientsAndResultDuringPoolScans(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final BlockPos worldPos = helper.absolutePos(pos);
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(worldPos);
        final var source = ManaFluids.SOURCE.source.get();
        final var action = IFluidHandler.FluidAction.EXECUTE;
        basin.setHeld(new ItemStack(Items.CHERRY_SAPLING));
        basin.fill(new FluidStack(source, 250), action);
        final ItemEntity sapling = new ItemEntity(helper.getLevel(), worldPos.getX() + 0.5d,
                worldPos.getY() + 1.05d, worldPos.getZ() + 0.5d, new ItemStack(Items.OAK_SAPLING, 2));
        final ItemEntity shard = new ItemEntity(helper.getLevel(), worldPos.getX() + 0.5d,
                worldPos.getY() + 1.05d, worldPos.getZ() + 0.5d, new ItemStack(TheKerllos.ICE_SHARD.get(), 2));
        for (final ItemEntity ingredient : List.of(sapling, shard)) {
            ingredient.setNoGravity(true);
            ingredient.setDeltaMovement(Vec3.ZERO);
            helper.getLevel().addFreshEntity(ingredient);
        }
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(!sapling.isRemoved() && !shard.isRemoved()
                            && sapling.getItem().getCount() == 2 && shard.getItem().getCount() == 2
                            && basin.getFluid().getAmount() <= 251,
                    "用树苗催化时，缺魔力的树苗和冰之碎片应留在池内等待");
            basin.fill(new FluidStack(source, 500), action);
            helper.runAfterDelay(18, () -> {
                helper.assertTrue(!sapling.isRemoved() && !shard.isRemoved()
                                && sapling.getItem().getCount() == 1 && shard.getItem().getCount() == 1
                                && basin.getFluid().getAmount() <= 1,
                        "自然扫描应转化一组，剩余物品不应在后续扫描中被吸收");
                helper.assertItemEntityPresent(TheKerllos.SOURCE_SAPLING_ITEM.get(), pos.above(), 1.5d);
                helper.succeed();
            });
        });
    }

    private static void checkBasinRecipeDisplayMatchesInputs(final GameTestHelper helper) {
        final var recipes = io.github.andrewnovkerllos.thekerllos.compat.jei.ManaAbsorptionRecipe.recipes();
        final var source = new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get());
        final var saplings = recipes.stream().filter(r -> r.outputs().get(0).is(source.getItem())).findFirst().orElseThrow();
        helper.assertTrue(saplings.catalyst().test(source) && !saplings.items().get(0).test(source)
                        && saplings.items().get(0).test(new ItemStack(Items.OAK_SAPLING))
                        && saplings.items().get(1).test(new ItemStack(TheKerllos.ICE_SHARD.get())),
                "JEI 树苗催化槽应保留本源树苗，消耗槽必须排除它");
        helper.assertTrue(recipes.stream().anyMatch(r -> r.catalyst().test(new ItemStack(Items.SPONGE))
                        && r.items().size() == 1 && r.items().get(0).test(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()))
                        && r.mana().getAmount() == 500 && ItemStack.matches(r.outputs().get(0),
                        SourceEnrichmentBasinBlockEntity.createTidalCrystal())),
                "JEI 应显示海绵催化、本源结晶投入和整池消耗");
        helper.assertTrue(recipes.stream().anyMatch(r -> r.catalyst().isEmpty() && r.items().size() == 1
                        && r.items().get(0).test(new ItemStack(Items.GOLD_INGOT)) && r.mana().getAmount() == 500
                        && r.outputs().get(0).is(TheKerllos.SOURCE_GILDED_INGOT.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(r.outputs().get(0)), ManaAttribute.MANA1) == 500),
                "镀源金锭配方无需催化剂，消耗整池本源");
        helper.assertTrue(recipes.size() == 9 && recipes.stream().flatMap(r -> r.items().stream())
                        .allMatch(i -> !i.isEmpty() && java.util.Arrays.stream(i.getItems())
                                .allMatch(SourceEnrichmentBasinBlockEntity::acceptsInput)),
                "默认九项配方均有可投入的原料");
        helper.assertFalse(SourceEnrichmentBasinBlockEntity.acceptsInput(new ItemStack(TheKerllos.PRIMAL_BADGE.get())),
                "黑名单必须优先于原料登记");
        final var compost = net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES;
        for (final Item item : List.of(Items.STONE_BRICKS, Items.CHISELED_STONE_BRICKS, Items.QUARTZ_PILLAR)) {
            final boolean registered = compost.containsKey(item);
            final float old = compost.put(item, 0.3f);
            try {
                helper.assertFalse(SourceEnrichmentBasinBlockEntity.isCompostableFeed(new ItemStack(item)),
                        "第三方追加的建筑原料不能走堆肥分支");
            } finally {
                if (registered) {
                    compost.put(item, old);
                } else {
                    compost.removeFloat(item);
                }
            }
        }
    }

    @GameTest(template = "compact_arena", timeoutTicks = 80)
    public static void sourceSaplingOutputSurvivesRefillAndCatalystRemoval(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final var level = helper.getLevel();
        final BlockPos world = helper.absolutePos(pos);
        // 测试世界会复用，避免上轮留在池沿的产物混入本轮统计或合并掉落物。
        for (final ItemEntity stale : level.getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(world).inflate(1.5d))) {
            stale.discard();
        }
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(world);
        final Item product = TheKerllos.SOURCE_SAPLING_ITEM.get();
        basin.setHeld(new ItemStack(product));
        final var source = ManaFluids.SOURCE.source.get();
        final var action = IFluidHandler.FluidAction.EXECUTE;
        basin.fill(new FluidStack(source, 500), action);
        final Vec3 center = Vec3.atCenterOf(world).add(0, 0.55d, 0);
        final ItemEntity shard = new ItemEntity(level, center.x, center.y, center.z,
                new ItemStack(TheKerllos.ICE_SHARD.get(), 2), 0, 0, 0);
        final ItemEntity sapling = new ItemEntity(level, center.x, center.y, center.z,
                new ItemStack(Items.OAK_SAPLING), 0, 0, 0);
        final ItemEntity invalid = new ItemEntity(level, center.x, center.y, center.z, new ItemStack(product));
        helper.assertTrue(basin.tryMakeSourceSapling(List.of(invalid, shard)) == 0 && !invalid.isRemoved()
                        && shard.getItem().getCount() == 2 && basin.getFluid().getAmount() == 500,
                "本源树苗只能催化，不能作消耗原料");
        shard.setNoGravity(true);
        level.addFreshEntity(shard);
        level.addFreshEntity(sapling);
        helper.runAfterDelay(17, () -> {
            final var outputs = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(world.above()),
                    drop -> drop.getItem().is(product));
            helper.assertTrue(outputs.size() == 1 && outputs.get(0).getItem().getCount() == 1 && sapling.isRemoved()
                    && basin.getHeld().is(product) && basin.getFluid().getAmount() <= 1,
                    "应成功产出一株并保留催化剂，出料数=" + outputs.size() + "，原料已消耗=" + sapling.isRemoved()
                            + "，魔力=" + basin.getFluid().getAmount());
            final var output = outputs.get(0);
            basin.fill(new FluidStack(source, 500), action);
            helper.runAfterDelay(12, () -> {
                helper.assertTrue(!shard.isRemoved() && shard.getItem().getCount() == 1 && !output.isRemoved()
                                && basin.getFluid().getAmount() == 500, "补满后不能再次消耗产物和试剂，试剂="
                                + shard.getItem().getCount() + "，试剂已移除=" + shard.isRemoved()
                                + "，产物已移除=" + output.isRemoved() + "，魔力=" + basin.getFluid().getAmount());
                shard.discard();
                basin.setHeld(ItemStack.EMPTY);
                basin.drain(500, action);
                helper.runAfterDelay(12, () -> {
                    helper.assertTrue(!output.isRemoved() && basin.getFluid().getAmount() <= 1,
                            "撤走催化剂不能把产物当作堆肥");
                    final int before = basin.getFluid().getAmount();
                    helper.assertTrue(basin.convertCompostable(invalid) == 5 && basin.getFluid().getAmount() == before + 5,
                            "主动投回本源树苗仍可堆肥");
                    output.discard();
                    helper.succeed();
                });
            });
        });
    }

    private static void checkBlockedSaplingOutletsPreserveInputs(final GameTestHelper helper) {
        final BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(pos.above().relative(side), net.minecraft.world.level.block.Blocks.STONE);
        }
        final var level = helper.getLevel();
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(helper.absolutePos(pos));
        basin.setHeld(new ItemStack(Items.OAK_SAPLING));
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500), IFluidHandler.FluidAction.EXECUTE);
        final var sapling = new ItemEntity(level, 0, 0, 0, new ItemStack(Items.BIRCH_SAPLING));
        final var reagent = new ItemEntity(level, 0, 0, 0, new ItemStack(TheKerllos.MYSTIC_LEAF.get()));
        final var inputs = List.of(sapling, reagent);
        helper.assertTrue(basin.tryMakeSourceSapling(inputs) == 0 && !sapling.isRemoved() && !reagent.isRemoved()
                        && basin.getFluid().getAmount() == 500, "出口全部受阻时原料和魔力应保留");
        helper.setBlock(pos.above().west(), net.minecraft.world.level.block.Blocks.AIR);
        helper.assertTrue(basin.tryMakeSourceSapling(inputs) == 1 && sapling.isRemoved() && reagent.isRemoved()
                        && basin.getFluid().isEmpty(), "仅一个可用出口时应恢复生产");
    }

    private static void checkBasinUsePreservesItemComponents(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState()
                .setValue(SourceEnrichmentBasinBlock.FACING, Direction.NORTH);
        helper.setBlock(new BlockPos(0, 1, 0), state);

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
    }

    private static void checkBasinLoadIgnoresWrongTypedHeldTag(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkBasinDropsOnlyWhenBroken(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState();
        helper.setBlock(new BlockPos(2, 2, 2), state);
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
    }

    private static void checkInterruptedConversionCannotDuplicateMana(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 2));
        helper.setBlock(new BlockPos(3, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
        final BlockPos splitPos = helper.absolutePos(new BlockPos(1, 2, 2));
        // Clear any leftover drops from prior GameTest runs sharing run-gametest/world.
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(splitPos).inflate(1.5d))) {
            if (stale != drop) {
                stale.discard();
            }
        }
        helper.setBlock(new BlockPos(1, 2, 2), TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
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
    }

    private static void checkSneakTakeWorksEvenWithOffhandItem(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        final BlockState state = TheKerllos.SOURCE_ENRICHMENT_BASIN.get().defaultBlockState();
        helper.setBlock(new BlockPos(0, 1, 0), state);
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
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void sourceBasinAcceptsCompostablesAndSourceCrystals(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        // Clear any leftover drops from prior GameTest runs sharing run-gametest/world.
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(1.5d))) {
            stale.discard();
        }
        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);

        // 1. Compostable items yield 5 mB each (vanilla seeds, apples, and source leaves/sapling).
        final ItemEntity seeds = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.WHEAT_SEEDS, 3));
        helper.getLevel().addFreshEntity(seeds);
        helper.assertTrue(basin.convertCompostable(seeds) == 15,
                "3 wheat seeds must yield 3 * 5 = 15 mB source mana");
        helper.assertTrue(seeds.isRemoved(), "All 3 consumed seeds must be removed");
        helper.assertTrue(basin.getFluid().getAmount() == 15, "Pool must hold 15 mB");

        final ItemEntity leaves = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_LEAVES_ITEM.get(), 2));
        helper.getLevel().addFreshEntity(leaves);
        helper.assertTrue(basin.convertCompostable(leaves) == 10,
                "2 source leaves (compostable) must yield 10 mB source mana");
        helper.assertTrue(leaves.isRemoved(), "Consumed source leaves must be removed");

        // 2. Non-feed items (cobblestone, oak log, and all source wood blocks/derivatives) must be ignored.
        final ItemEntity cobble = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.COBBLESTONE, 2));
        final ItemEntity oakLog = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.OAK_LOG, 1));
        final ItemEntity sourceLog = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get(), 1));
        final ItemEntity strippedLog = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.STRIPPED_SOURCE_LOG_ITEM.get(), 1));
        final ItemEntity sourceWood = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_WOOD_ITEM.get(), 1));
        final ItemEntity sourcePlanks = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get(), 1));
        helper.getLevel().addFreshEntity(cobble);
        helper.getLevel().addFreshEntity(oakLog);
        helper.getLevel().addFreshEntity(sourceLog);
        helper.getLevel().addFreshEntity(strippedLog);
        helper.getLevel().addFreshEntity(sourceWood);
        helper.getLevel().addFreshEntity(sourcePlanks);
        for (final ItemEntity ignored : new ItemEntity[]{cobble, oakLog, sourceLog, strippedLog, sourceWood, sourcePlanks}) {
            helper.assertTrue(basin.convertCompostable(ignored) == 0 && basin.convertSourceCrystal(ignored) == 0,
                    ignored.getItem().getItem() + " must not enrich the basin");
            ignored.discard();
        }

        // 2b. Mana-infused compostable / source_crystal must not be eaten by direct fixed-feed calls.
        final ItemStack manaSeedStack = new ItemStack(Items.WHEAT_SEEDS, 1);
        ManaStorage.set(ManaStorage.itemTag(manaSeedStack), ManaAttribute.MANA2, 40);
        final ItemEntity manaSeed = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d, manaSeedStack);
        final ItemStack manaCrystalStack = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 1);
        ManaStorage.set(ManaStorage.itemTag(manaCrystalStack), ManaAttribute.MANA2, 40);
        final ItemEntity manaCrystal = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d, manaCrystalStack);
        helper.getLevel().addFreshEntity(manaSeed);
        helper.getLevel().addFreshEntity(manaCrystal);
        helper.assertTrue(basin.convertCompostable(manaSeed) == 0 && !manaSeed.isRemoved(),
                "convertCompostable must reject mana-infused compostables even on direct call");
        helper.assertTrue(basin.convertSourceCrystal(manaCrystal) == 0 && !manaCrystal.isRemoved(),
                "convertSourceCrystal must reject mana-infused crystals even on direct call");
        manaSeed.discard();
        manaCrystal.discard();

        // 3. source_crystal yields 25 mB each and caps cleanly when near full.
        basin.drain(basin.getFluid().getAmount(), IFluidHandler.FluidAction.EXECUTE);
        final ItemEntity crystals = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 18));
        helper.getLevel().addFreshEntity(crystals);
        helper.assertTrue(basin.convertSourceCrystal(crystals) == 450,
                "18 source_crystal must yield 18 * 25 = 450 mB source mana");
        helper.assertTrue(crystals.isRemoved(), "All 18 consumed source_crystal must be removed");

        final ItemEntity moreCrystals = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 3));
        helper.getLevel().addFreshEntity(moreCrystals);
        helper.assertTrue(basin.convertSourceCrystal(moreCrystals) == 50,
                "With 50 mB free, 3 source_crystal must fill 50 mB and consume 2 crystals");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "Basin must be completely full");
        helper.assertTrue(moreCrystals.getItem().getCount() == 1,
                "1 unconverted source_crystal must remain when full");
        moreCrystals.discard();

        // 4. source_crystal partial top-off when fewer than 25 mB remain free.
        basin.drain(15, IFluidHandler.FluidAction.EXECUTE);
        final ItemEntity topOffCrystals = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2));
        helper.getLevel().addFreshEntity(topOffCrystals);
        helper.assertTrue(basin.convertSourceCrystal(topOffCrystals) == 15,
                "With 15 mB free, 1 source_crystal must top off 15 mB");
        helper.assertTrue(basin.getFluid().getAmount() == 500, "Basin must be full after crystal top-off");
        helper.assertTrue(topOffCrystals.getItem().getCount() == 1,
                "Exactly 1 source_crystal must be consumed for top-off");
        topOffCrystals.discard();

        // 5. Real serverTick dispatch converts compostables and source_crystal while leaving source_log untouched.
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(1.5d))) {
            stale.discard();
        }
        basin.drain(500, IFluidHandler.FluidAction.EXECUTE);
        final ItemEntity tickSeed = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(Items.WHEAT_SEEDS, 1), 0.0d, 0.0d, 0.0d);
        tickSeed.setNoGravity(true);
        final ItemEntity tickCrystal = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2), 0.0d, 0.0d, 0.0d);
        tickCrystal.setNoGravity(true);
        final ItemEntity tickLog = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get(), 1), 0.0d, 0.0d, 0.0d);
        tickLog.setNoGravity(true);
        helper.getLevel().addFreshEntity(tickSeed);
        helper.getLevel().addFreshEntity(tickCrystal);
        helper.getLevel().addFreshEntity(tickLog);

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(tickSeed.isRemoved() && tickCrystal.isRemoved(),
                    "Real serverTick must consume both compostable and source_crystal drops");
            helper.assertTrue(!tickLog.isRemoved() && tickLog.getItem().getCount() == 1,
                    "Real serverTick must leave source_log untouched");
            final int amount = basin.getFluid().getAmount();
            helper.assertTrue(amount == 55 || amount == 56,
                    "1 seed (5 mB) + 2 source_crystal (50 mB) [+ optional 1 mB overworld passive tick] must fill 55..56 mB, got "
                            + amount);
            tickLog.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void sourceCrystalCatalystInfusesQuartzPillarAndStoneBricks(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0d))) {
            stale.discard();
        }
        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final SourceEnrichmentBasinBlockEntity basin =
                (SourceEnrichmentBasinBlockEntity) helper.getLevel().getBlockEntity(pos);
        final var source = ManaFluids.SOURCE.source.get();
        final var action = IFluidHandler.FluidAction.EXECUTE;

        // 1. Without source_crystal catalyst (empty or wrong catalyst), neither block converts.
        basin.fill(new FluidStack(source, 150), action);
        final ItemEntity pillar = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.QUARTZ_PILLAR, 1));
        helper.getLevel().addFreshEntity(pillar);
        helper.assertTrue(basin.tryInfuseSourceBlock(pillar) == 0 && !pillar.isRemoved(),
                "无本源结晶催化剂时石英柱不应转化");
        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        helper.assertTrue(basin.tryInfuseSourceBlock(pillar) == 0 && !pillar.isRemoved(),
                "错误催化剂时石英柱不应转化");

        // 2. With source_crystal catalyst, 1 quartz_pillar spends 100 mB and leaves 50 mB.
        basin.setHeld(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        helper.assertTrue(basin.tryInfuseSourceBlock(pillar) == 1,
                "摆放本源结晶后应转化 1 个石英柱为本源石英柱");
        helper.assertTrue(pillar.isRemoved(), "被转化的石英柱掉落物应被消耗");
        helper.assertTrue(basin.getFluid().getAmount() == 50, "150 - 100 应剩余 50 mB");
        helper.assertTrue(basin.getHeld().is(TheKerllos.SOURCE_CRYSTAL.get()),
                "置物台上的本源结晶催化剂不应被消耗");

        final var outBox = new net.minecraft.world.phys.AABB(pos).inflate(2.0d);
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox,
                        e -> e.getItem().is(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get()))
                .stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                "池上方应产出 1 个本源石英柱");

        // 3. 99 mB must not convert stone bricks; 500 mB converts 5 out of a 64-stack.
        basin.fill(new FluidStack(source, 49), action);
        helper.assertTrue(basin.getFluid().getAmount() == 99, "池内应为 99 mB");
        final ItemEntity bricks = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.STONE_BRICKS, 64));
        helper.getLevel().addFreshEntity(bricks);
        helper.assertTrue(basin.tryInfuseSourceBlock(bricks) == 0 && basin.getFluid().getAmount() == 99,
                "99 mB 不足单次 100 mB 消耗，不应转化石砖");

        basin.fill(new FluidStack(source, 500), action);
        helper.assertTrue(basin.tryInfuseSourceBlock(bricks) == 5,
                "500 mB 满池应从 64 个石砖中逐件转化 5 个本源镶晶石砖");
        helper.assertTrue(basin.getFluid().isEmpty(), "5 次转化应耗尽 500 mB");
        helper.assertTrue(bricks.getItem().getCount() == 59, "剩余 59 个石砖应留在掉落物中");
        helper.assertTrue(basin.getHeld().is(TheKerllos.SOURCE_CRYSTAL.get()),
                "批量转化后催化剂本源结晶仍应保留");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox,
                        e -> e.getItem().is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()))
                .stream().mapToInt(e -> e.getItem().getCount()).sum() == 5,
                "池上方应产出 5 个本源镶晶石砖");
        bricks.discard();

        // 4. 真实调度应同时转化三种建筑方块并保留产物。
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox)) {
            stale.discard();
        }
        basin.fill(new FluidStack(source, 300), action);
        final ItemEntity tickPillar = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(Items.QUARTZ_PILLAR, 1), 0.0d, 0.0d, 0.0d);
        tickPillar.setNoGravity(true);
        final ItemEntity tickBrick = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(Items.STONE_BRICKS, 1), 0.0d, 0.0d, 0.0d);
        tickBrick.setNoGravity(true);
        final ItemEntity tickChiseled = new ItemEntity(helper.getLevel(),
                pos.getX() + 0.5d, pos.getY() + 0.85d, pos.getZ() + 0.5d,
                new ItemStack(Items.CHISELED_STONE_BRICKS), 0.0d, 0.0d, 0.0d);
        tickChiseled.setNoGravity(true);
        helper.getLevel().addFreshEntity(tickChiseled);
        helper.getLevel().addFreshEntity(tickPillar);
        helper.getLevel().addFreshEntity(tickBrick);

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(tickPillar.isRemoved() && tickBrick.isRemoved() && tickChiseled.isRemoved(),
                    "真实 serverTick 应转化投入的石英柱、石砖与錾制石砖");
            helper.assertTrue(basin.getFluid().getAmount() <= SourceEnrichmentBasinBlockEntity.PASSIVE_MB,
                    "300 mB 应已被三次转化消耗完毕");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox,
                            e -> e.getItem().is(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get()))
                    .stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                    "真实 serverTick 后应保留 1 个本源石英柱产物");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox,
                            e -> e.getItem().is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()))
                    .stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                    "真实 serverTick 后应保留 1 个本源镶晶石砖产物");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, outBox,
                            e -> e.getItem().is(TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get()))
                    .stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                    "真实 serverTick 后应保留 1 个本源錾制石砖产物");
            helper.succeed();
        });
    }
}
