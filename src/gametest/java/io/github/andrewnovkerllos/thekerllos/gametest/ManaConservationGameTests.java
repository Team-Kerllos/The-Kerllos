// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.item.BraveFruitItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.TooltipFlag;
import java.util.ArrayList;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.compat.jei.ManaAbsorptionRecipe;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** 魔力守恒全链路回归测试：覆盖富集池、炼药锅持久化、建筑固有值、工作台/熔炉继承、法杖归零限制与悬浊液拦截。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ManaConservationGameTests {
    private ManaConservationGameTests() {
    }

    private static void clearCompactArena(final GameTestHelper helper) {
        final AABB box = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(5, 6, 5))).inflate(2);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y < 6; y++) {
                for (int z = 0; z < 5; z++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void manaConservationTinySuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkBraveFruitRecipe(helper);
        checkSourceBuildingBlocksHoldInherentSourceAndDivideCleanly(helper);
        checkSurvivalRitualBlocksCraftInTheirSpecifiedPatterns(helper);
        checkCraftingAndSmeltingInheritManaOrBlockIndivisible(helper); helper.setBlock(rel, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void manaConservationCompactSuite(final GameTestHelper helper) {
        checkCrystalCauldronPersistsManaAcrossPlaceAndBreak(helper); clearCompactArena(helper);
        checkZeroedSourceCrystalRejectedAndBlockedRedglowPauses(helper); clearCompactArena(helper);
        helper.succeed();
    }

    private static void checkBraveFruitRecipe(GameTestHelper helper) {
        var level = helper.getLevel();
        var input = grid();
        var crystal = TheKerllos.SOURCE_CRYSTAL.get();
        var items = List.of(Items.OAK_LOG, Items.BIRCH_LOG, Items.DARK_OAK_LOG,
                Items.JUNGLE_LOG, Items.APPLE, Items.ACACIA_LOG, crystal, Items.SPRUCE_LOG, crystal);
        for (int i = 0; i < items.size(); i++) input.setItem(i, new ItemStack(items.get(i)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        ItemStack fruit = recipe.assemble(input, level.registryAccess());
        helper.assertTrue(fruit.is(TheKerllos.BRAVE_FRUIT.get()) && SourceCarrier.available(fruit) == 50
                && fruit.getMaxStackSize() == 1 && BraveFruitItem.remaining(fruit) == 100, "果实默认值错误");
        var lines = new ArrayList<Component>();
        fruit.getItem().appendHoverText(fruit, level, lines, TooltipFlag.Default.NORMAL);
        helper.assertTrue(lines.stream().anyMatch(line -> line.getString().equals("本源之力:50")), "缺少固有本源提示");
        input.setItem(6, withMana(new ItemStack(crystal), 7, 0, 0, 0));
        fruit = recipe.assemble(input, level.registryAccess());
        helper.assertTrue(SourceCarrier.available(fruit) == 32, "未按结晶余额继承");
        lines.clear();
        fruit.getItem().appendHoverText(fruit, level, lines, TooltipFlag.Default.NORMAL);
        helper.assertTrue(lines.stream().noneMatch(line -> line.getString().startsWith("本源之力")),
                "显式魔力应只由公共悬浮窗展示");
    }

    @GameTest(template = "medium_arena")
    public static void braveFruitEating(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "fruit-test"));
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(Vec3.atBottomCenterOf(origin));
        var near = helper.spawn(EntityType.CREEPER, 8, 2, 2);
        var far = helper.spawn(EntityType.CREEPER, 8, 2, 5);
        var cow = helper.spawn(EntityType.COW, 3, 2, 3);
        for (var pos : List.of(origin.south(6), origin.south(6).east(3))) {
            level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.WHEAT.defaultBlockState());
        }
        var food = player.getFoodData();
        food.setFoodLevel(4);
        food.setSaturation(0);
        ItemStack fruit = new ItemStack(TheKerllos.BRAVE_FRUIT.get());
        fruit = fruit.finishUsingItem(level, player);
        helper.assertTrue(food.getFoodLevel() == 9 && food.getSaturationLevel() == 4, "果实恢复量错误");
        var resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        var poison = near.getEffect(MobEffects.POISON);
        helper.assertTrue(resistance != null && resistance.getDuration() == 200 && resistance.getAmplifier() == 1,
                "抗性时长或等级错误");
        helper.assertTrue(poison != null && poison.getDuration() == 100 && poison.getAmplifier() == 1
                && !far.hasEffect(MobEffects.POISON) && !cow.hasEffect(MobEffects.POISON), "中毒范围或效果错误");
        helper.assertTrue(((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).isMaxAge(level.getBlockState(origin.south(6)))
                && !((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).isMaxAge(level.getBlockState(origin.south(6).east(3))), "催熟范围错误");
        fruit = ItemStack.of(fruit.save(new CompoundTag()));
        helper.assertTrue(BraveFruitItem.remaining(fruit) == 99, "重载丢失次数");
        fruit.getOrCreateTag().putInt("thekerllos:eaten", 98);
        fruit = fruit.finishUsingItem(level, player);
        helper.assertTrue(fruit.is(TheKerllos.BRAVE_FRUIT.get()) && BraveFruitItem.remaining(fruit) == 1, "提前分瓣");
        var slices = fruit.finishUsingItem(level, player);
        helper.assertTrue(slices.is(TheKerllos.BRAVE_FRUIT_SLICE.get()) && slices.getCount() == 3
                && SourceCarrier.available(slices) == 0, "分瓣数量或魔力错误");
        player.removeAllEffects();
        food.setFoodLevel(4);
        food.setSaturation(0);
        slices = slices.finishUsingItem(level, player);
        helper.assertTrue(slices.getCount() == 2 && food.getFoodLevel() == 10 && food.getSaturationLevel() == 6
                && player.getActiveEffects().isEmpty(), "果瓣应只提供食物恢复");
        helper.succeed();
    }

    private static CraftingContainer grid() {
        return new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(final Player player, final int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final Player player) {
                return true;
            }
        }, 3, 3);
    }

    private static ItemStack withMana(final ItemStack stack, final int m1, final int m2, final int m3, final int m4) {
        final CompoundTag tag = ManaStorage.itemTag(stack);
        if (m1 > 0) ManaStorage.set(tag, ManaAttribute.MANA1, m1);
        if (m2 > 0) ManaStorage.set(tag, ManaAttribute.MANA2, m2);
        if (m3 > 0) ManaStorage.set(tag, ManaAttribute.MANA3, m3);
        if (m4 > 0) ManaStorage.set(tag, ManaAttribute.MANA4, m4);
        return stack;
    }

    private static int manaOf(final ItemStack stack, final ManaAttribute attr) {
        return ManaStorage.get(ManaStorage.peekItemTag(stack), attr);
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void basinProductsConserveManaAndProtectOtherAttributes(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        final var level = helper.getLevel();
        final AABB box = new AABB(pos).inflate(2.0d);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(pos);
        final var source = ManaFluids.SOURCE.source.get();
        final var exec = IFluidHandler.FluidAction.EXECUTE;

        // 1. 冰霜钢锭带 100 本源 + 原料附加魔力，且从池沿出料不自吸。
        basin.setHeld(new ItemStack(TheKerllos.ICE_SHARD.get()));
        basin.fill(new FluidStack(source, 200), exec);
        final ItemEntity iron = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                withMana(new ItemStack(Items.IRON_INGOT), 15, 8, 0, 0));
        level.addFreshEntity(iron);
        helper.assertTrue(basin.tryAlloyIron(iron) == 1 && basin.getFluid().getAmount() == 100,
                "含魔铁锭应正常消耗 100 mB 合成冰霜钢锭");
        final ItemEntity frostDrop = level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.getItem().is(TheKerllos.FROST_STEEL_INGOT.get())).stream().findFirst().orElseThrow();
        helper.assertTrue(manaOf(frostDrop.getItem(), ManaAttribute.MANA1) == 115
                        && manaOf(frostDrop.getItem(), ManaAttribute.MANA2) == 8,
                "冰霜钢锭应携带 100 基础本源 + 原料额外魔力");

        // 2. 四侧受阻时冰霜钢锭暂缓扣费。
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(rel.above().relative(side), Blocks.STONE);
        }
        final ItemEntity blockedIron = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(basin.tryAlloyIron(blockedIron) == 0 && !blockedIron.isRemoved()
                        && basin.getFluid().getAmount() == 100,
                "四侧受阻时冰霜钢锭应暂缓扣费防回落池心自吸");
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(rel.above().relative(side), Blocks.AIR);
        }

        // 3. 充能萤红粉继承额外魔力；本源树苗带 500 + 原料魔力。
        basin.drain(500, exec);
        basin.fill(new FluidStack(source, 500), exec);
        basin.setHeld(new ItemStack(Items.REDSTONE_TORCH));
        final ItemEntity extraDust = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                withMana(new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get()), 20, 0, 5, 0));
        helper.assertTrue(basin.tryChargeRedglow(extraDust) == 1 && basin.getFluid().isEmpty(),
                "带额外魔力的萤红混合粉应消耗 500 mB 充能");
        final ItemEntity chargedDrop = level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.getItem().is(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get())).stream().findFirst().orElseThrow();
        helper.assertTrue(manaOf(chargedDrop.getItem(), ManaAttribute.MANA1) == 520
                        && manaOf(chargedDrop.getItem(), ManaAttribute.MANA3) == 5,
                "充能萤红混合粉应继承原料额外魔力");

        basin.fill(new FluidStack(source, 500), exec);
        basin.setHeld(new ItemStack(Items.OAK_SAPLING));
        final ItemEntity saplingIn = new ItemEntity(level, 0, 0, 0, withMana(new ItemStack(Items.BIRCH_SAPLING), 10, 0, 0, 0));
        final ItemEntity reagentIn = new ItemEntity(level, 0, 0, 0, withMana(new ItemStack(TheKerllos.MYSTIC_LEAF.get()), 0, 6, 0, 0));
        helper.assertTrue(basin.tryMakeSourceSapling(List.of(saplingIn, reagentIn)) == 1 && basin.getFluid().isEmpty(),
                "本源树苗转化应成功扣费");
        final ItemEntity saplingOut = level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.getItem().is(TheKerllos.SOURCE_SAPLING_ITEM.get())).stream().findFirst().orElseThrow();
        helper.assertTrue(manaOf(saplingOut.getItem(), ManaAttribute.MANA1) == 510
                        && manaOf(saplingOut.getItem(), ManaAttribute.MANA2) == 6,
                "本源树苗应携带 500 基础本源及两种原料附加魔力");

        // 4. 富集池吸收多属性物品时不得销毁其他属性。
        final ItemEntity dual = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                withMana(new ItemStack(Items.STICK, 2), 30, 40, 0, 0));
        level.addFreshEntity(dual);
        helper.assertTrue(basin.convertDrop(dual, ManaAttribute.MANA1) == 60 && basin.getFluid().getAmount() == 60,
                "富集池应吸完两根木棍的 60 点本源");
        helper.assertTrue(!dual.isRemoved() && dual.getItem().getCount() == 2
                        && manaOf(dual.getItem(), ManaAttribute.MANA1) == 0
                        && manaOf(dual.getItem(), ManaAttribute.MANA2) == 40,
                "吸完本源后含有其他属性魔力的物品必须保留且虚无魔力完好");
        dual.discard();

        // 5. JEI 魔力吸收展示同步携带基础本源。
        final var jeiRecipes = ManaAbsorptionRecipe.recipes();
        helper.assertTrue(jeiRecipes.stream().anyMatch(r -> r.outputs().get(0).is(TheKerllos.FROST_STEEL_INGOT.get())
                        && manaOf(r.outputs().get(0), ManaAttribute.MANA1) == 100),
                "JEI 冰霜钢锭应展示 100 本源");
        helper.assertTrue(jeiRecipes.stream().anyMatch(r -> r.outputs().get(0).is(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get())
                        && manaOf(r.outputs().get(0), ManaAttribute.MANA1) == 500),
                "JEI 镶晶炼药锅应展示 500 本源");
        helper.assertTrue(jeiRecipes.stream().anyMatch(r -> r.outputs().get(0).is(TheKerllos.SOURCE_SAPLING_ITEM.get())
                        && manaOf(r.outputs().get(0), ManaAttribute.MANA1) == 500),
                "JEI 本源树苗应展示 500 本源");

        // 6. 推进真实 tick 确认池沿冰霜钢锭和树苗不被后续扫描自吸。
        basin.setHeld(ItemStack.EMPTY);
        basin.drain(500, exec);
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(!frostDrop.isRemoved() && !saplingOut.isRemoved()
                            && basin.getFluid().getAmount() <= SourceEnrichmentBasinBlockEntity.PASSIVE_MB,
                    "池沿产出的含魔冰霜钢锭与树苗不得被后续扫描自吸");
            frostDrop.discard();
            chargedDrop.discard();
            saplingOut.discard();
            helper.succeed();
        });
    }

    private static void checkCrystalCauldronPersistsManaAcrossPlaceAndBreak(final GameTestHelper helper) {
        final BlockPos basinRel = new BlockPos(1, 2, 2);
        final BlockPos basinPos = helper.absolutePos(basinRel);
        final var level = helper.getLevel();
        final AABB box = new AABB(basinPos).inflate(2.0d);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        helper.setBlock(basinRel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(basinPos);
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 500), IFluidHandler.FluidAction.EXECUTE);

        final ItemEntity cauldronDrop = new ItemEntity(level, 0, 0, 0,
                withMana(new ItemStack(Items.CAULDRON), 0, 7, 0, 0));
        final ItemEntity bucketDrop = new ItemEntity(level, 0, 0, 0,
                withMana(new ItemStack(Items.WATER_BUCKET), 0, 0, 3, 0));
        helper.assertTrue(basin.tryMakeCrystalCauldron(List.of(cauldronDrop, bucketDrop)) == 1,
                "炼药锅加满水桶应合成镶晶炼药锅");

        final ItemStack crafted = level.getEntitiesOfClass(ItemEntity.class, box,
                        e -> e.getItem().is(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get()))
                .stream().findFirst().orElseThrow().getItem().copy();
        final ItemStack emptyBucket = level.getEntitiesOfClass(ItemEntity.class, box,
                        e -> e.getItem().is(Items.BUCKET))
                .stream().findFirst().orElseThrow().getItem().copy();
        helper.assertTrue(manaOf(crafted, ManaAttribute.MANA1) == 500
                        && manaOf(crafted, ManaAttribute.MANA2) == 7
                        && manaOf(crafted, ManaAttribute.MANA3) == 3
                        && !ManaConservation.hasExplicitMana(emptyBucket),
                "镶晶炼药锅应携带 500 本源及双原料附加魔力，空桶不带魔力");

        // 放置、保存/重载 BE、再挖掘掉落：必须完整无损还原 NBT。
        final BlockPos placeRel = new BlockPos(3, 2, 2);
        final BlockPos placePos = helper.absolutePos(placeRel);
        final var cauldronBlock = TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get();
        helper.setBlock(placeRel, cauldronBlock);
        cauldronBlock.setPlacedBy(level, placePos, level.getBlockState(placePos), null, crafted);
        final var be = (SourceCrystalCauldronBlockEntity) level.getBlockEntity(placePos);
        be.load(be.saveWithoutMetadata());

        final List<ItemStack> drops = Block.getDrops(level.getBlockState(placePos), level, placePos, be,
                null, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(drops.size() == 1 && ItemStack.isSameItemSameTags(drops.get(0), crafted),
                "镶晶炼药锅放置重载后挖回必须精确还原全部魔力标签");

        // 普通无魔力炼药锅挖回不应带有空魔力标签。
        final BlockPos plainRel = new BlockPos(3, 2, 3);
        final BlockPos plainPos = helper.absolutePos(plainRel);
        helper.setBlock(plainRel, cauldronBlock);
        final var plainBe = (SourceCrystalCauldronBlockEntity) level.getBlockEntity(plainPos);
        final List<ItemStack> plainDrops = Block.getDrops(level.getBlockState(plainPos), level, plainPos, plainBe,
                null, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(plainDrops.size() == 1 && !plainDrops.get(0).hasTag(),
                "无魔力炼药锅挖回不应生成冗余标签");
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
    }

    private static void checkSourceBuildingBlocksHoldInherentSourceAndDivideCleanly(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipes = level.getRecipeManager();
        final var access = level.registryAccess();

        helper.assertTrue(SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get())) == 20
                        && SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get())) == 20
                        && SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get())) == 20
                        && SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM.get())) == 20
                        && SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get())) == 20
                        && SourceCarrier.available(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get())) == 10,
                "本源建筑全套应按 20/20/10 拥有固有本源");

        // 作为四角载体被抽取后转为显式余额，耗尽即销毁。
        final ItemStack brick = new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get());
        helper.assertTrue(SourceCarrier.drainOne(brick, 12) == 12
                        && SourceCarrier.available(brick) == 8 && !brick.isEmpty(),
                "抽取部分固有本源后应保留剩余 8 显式余额");
        helper.assertTrue(SourceCarrier.drainOne(brick, 8) == 8 && brick.isEmpty(),
                "余额耗尽时方块载体应销毁");

        // 6 普通砖 -> 6 普通楼梯（无冗余 NBT，固有 20）。
        final var stairsGrid = grid();
        for (final int slot : new int[]{0, 3, 4, 6, 7, 8}) {
            stairsGrid.setItem(slot, new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()));
        }
        final var stairsRecipe = recipes.getRecipeFor(RecipeType.CRAFTING, stairsGrid, level).orElseThrow();
        final ItemStack plainStairs = stairsRecipe.assemble(stairsGrid, access);
        helper.assertTrue(plainStairs.is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get())
                        && plainStairs.getCount() == 6 && !plainStairs.hasTag(),
                "6 块普通本源镶晶石砖应合成 6 个无冗余标签楼梯（固有 20）");

        // 6 块显式 120 本源砖 -> 6 个显式 120 本源楼梯（720/6=120）。
        for (final int slot : new int[]{0, 3, 4, 6, 7, 8}) {
            stairsGrid.setItem(slot, withMana(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()), 120, 0, 0, 0));
        }
        final ItemStack extraStairs = recipes.getRecipeFor(RecipeType.CRAFTING, stairsGrid, level)
                .orElseThrow().assemble(stairsGrid, access);
        helper.assertTrue(extraStairs.getCount() == 6 && manaOf(extraStairs, ManaAttribute.MANA1) == 120,
                "720 本源整除 6 个楼梯应各得 120 本源");

        // 合计 201 本源不能被 6 整除 -> 拦截。
        stairsGrid.setItem(0, withMana(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()), 101, 0, 0, 0));
        for (final int slot : new int[]{3, 4, 6, 7, 8}) {
            stairsGrid.setItem(slot, new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()));
        }
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, stairsGrid, level).isEmpty(),
                "201 本源无法被 6 个楼梯整除时必须拦截合成");

        // 3 普通砖 -> 6 普通台阶（无冗余 NBT，固有 10）。
        final var slabGrid = grid();
        for (int s = 0; s < 3; s++) {
            slabGrid.setItem(s, new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get()));
        }
        final ItemStack plainSlabs = recipes.getRecipeFor(RecipeType.CRAFTING, slabGrid, level)
                .orElseThrow().assemble(slabGrid, access);
        helper.assertTrue(plainSlabs.is(TheKerllos.SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get())
                        && plainSlabs.getCount() == 6 && !plainSlabs.hasTag(),
                "3 块普通砖合成 6 个台阶不应写入冗余标签");
    }

    private static void checkSurvivalRitualBlocksCraftInTheirSpecifiedPatterns(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipes = level.getRecipeManager();
        final var access = level.registryAccess();
        final var table = grid();
        final var brick = TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get();
        final var crystal = TheKerllos.SOURCE_CRYSTAL.get();
        table.setItem(0, new ItemStack(Items.GOLD_INGOT));
        table.setItem(1, new ItemStack(crystal));
        table.setItem(2, new ItemStack(Items.GOLD_INGOT));
        table.setItem(3, new ItemStack(brick));
        table.setItem(4, new ItemStack(Items.ENCHANTING_TABLE));
        table.setItem(5, new ItemStack(brick));
        table.setItem(6, new ItemStack(Items.POLISHED_DIORITE));
        table.setItem(7, new ItemStack(TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get()));
        table.setItem(8, new ItemStack(Items.POLISHED_DIORITE));
        final var tableRecipe = recipes.getRecipeFor(RecipeType.CRAFTING, table, level).orElseThrow();
        final var tableOutput = tableRecipe.assemble(table, access);
        helper.assertTrue(tableOutput.is(io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry.SOURCE_ITEM.get())
                        && tableOutput.getCount() == 1 && manaOf(tableOutput, ManaAttribute.MANA1) == 85,
                "本源仪式台应按指定九宫格产出一座并继承 85 本源");
        table.setItem(4, new ItemStack(Items.BOOK));
        helper.assertFalse(tableRecipe.matches(table, level), "仪式台中央必须使用附魔台");

        final var pedestal = grid();
        pedestal.setItem(0, new ItemStack(Items.GOLD_NUGGET));
        pedestal.setItem(1, withMana(new ItemStack(crystal), 9, 4, 0, 0));
        pedestal.setItem(2, new ItemStack(Items.GOLD_NUGGET));
        pedestal.setItem(4, new ItemStack(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get()));
        pedestal.setItem(6, new ItemStack(brick));
        for (int slot : new int[]{3, 5, 7}) pedestal.setItem(slot, new ItemStack(crystal));
        pedestal.setItem(8, new ItemStack(brick));
        final var pedestalRecipe = recipes.getRecipeFor(RecipeType.CRAFTING, pedestal, level).orElseThrow();
        final var pedestalOutput = pedestalRecipe.assemble(pedestal, access);
        helper.assertTrue(pedestalOutput.is(TheKerllos.SOURCE_RITUAL_PEDESTAL_ITEM.get())
                        && pedestalOutput.getCount() == 4
                        && manaOf(pedestalOutput, ManaAttribute.MANA1) == 36
                        && manaOf(pedestalOutput, ManaAttribute.MANA2) == 1,
                "本源仪式基座应消耗指定材料并按实际数值继承余晶的混合魔力");
        pedestal.setItem(3, new ItemStack(brick));
        helper.assertFalse(pedestalRecipe.matches(pedestal, level), "基座中排两边须留空");

        final var voidBricks = grid();
        for (final int slot : new int[]{0, 1, 3, 4}) {
            voidBricks.setItem(slot, new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get()));
        }
        final var voidBricksOutput = recipes.getRecipeFor(RecipeType.CRAFTING, voidBricks, level).orElseThrow()
                .assemble(voidBricks, access);
        helper.assertTrue(voidBricksOutput.is(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get())
                        && voidBricksOutput.getCount() == 4,
                "磨制虚无黑曜石 2×2 应继续产出 4 块砖");
    }

    private static void checkCraftingAndSmeltingInheritManaOrBlockIndivisible(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipes = level.getRecipeManager();
        final var access = level.registryAccess();

        // 1. 本源魔力透镜：普通 4 颗结晶 -> 100 本源；JEI 展示同样 100；余晶按实际余额汇总。
        final var lensGrid = grid();
        for (final int slot : new int[]{1, 3, 5, 7}) {
            lensGrid.setItem(slot, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        }
        lensGrid.setItem(4, new ItemStack(Items.GLASS_PANE));
        final var lensRecipe = recipes.getRecipeFor(RecipeType.CRAFTING, lensGrid, level).orElseThrow();
        helper.assertTrue(manaOf(lensRecipe.getResultItem(access), ManaAttribute.MANA1) == 100,
                "魔力透镜配方展示结果应带 100 基础本源");
        final ItemStack plainLens = lensRecipe.assemble(lensGrid, access);
        helper.assertTrue(manaOf(plainLens, ManaAttribute.MANA1) == 100,
                "4 颗普通结晶合成的魔力透镜应带 100 本源");
        lensGrid.setItem(1, withMana(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()), 9, 5, 0, 0));
        final ItemStack partialLens = lensRecipe.assemble(lensGrid, access);
        helper.assertTrue(manaOf(partialLens, ManaAttribute.MANA1) == 84
                        && manaOf(partialLens, ManaAttribute.MANA2) == 5,
                "含余晶的魔力透镜应按实际余额汇总 75+9=84 本源与 5 虚无");

        // 2. 灵魂转化：灵魂沙/灵魂土上的魔力转入主产物虚无黑曜石，返还沙子/泥土不带魔力。
        final var voidGrid = grid();
        voidGrid.setItem(0, withMana(new ItemStack(Items.SOUL_SAND), 12, 8, 0, 0));
        voidGrid.setItem(1, new ItemStack(Items.LAPIS_LAZULI));
        voidGrid.setItem(2, withMana(new ItemStack(Items.SOUL_SOIL), 0, 0, 8, 0));
        voidGrid.setItem(3, new ItemStack(Items.LAPIS_LAZULI));
        voidGrid.setItem(4, withMana(new ItemStack(Items.OBSIDIAN), 0, 4, 0, 0));
        voidGrid.setItem(5, new ItemStack(Items.LAPIS_LAZULI));
        voidGrid.setItem(6, new ItemStack(Items.SOUL_SAND));
        voidGrid.setItem(7, new ItemStack(Items.LAPIS_LAZULI));
        voidGrid.setItem(8, new ItemStack(Items.SOUL_SOIL));
        final var voidRecipe = recipes.getRecipeFor(RecipeType.CRAFTING, voidGrid, level).orElseThrow();
        final ItemStack voidObsidian = voidRecipe.assemble(voidGrid, access);
        helper.assertTrue(voidObsidian.is(TheKerllos.VOID_OBSIDIAN_ITEM.get())
                        && manaOf(voidObsidian, ManaAttribute.MANA1) == 3
                        && manaOf(voidObsidian, ManaAttribute.MANA2) == 3
                        && manaOf(voidObsidian, ManaAttribute.MANA3) == 2 && voidObsidian.getCount() == 4,
                "灵魂沙与灵魂土的魔力应全部转入虚无黑曜石");
        final var remainders = voidRecipe.getRemainingItems(voidGrid);
        helper.assertTrue(remainders.get(0).is(Items.SAND) && !ManaConservation.hasExplicitMana(remainders.get(0))
                        && remainders.get(2).is(Items.DIRT) && !ManaConservation.hasExplicitMana(remainders.get(2)),
                "返还的沙子与泥土不得复制魔力");

        // 3. 无序多产物：本源木板 1 -> 4，整除均分、不整除拦截。
        final var plankGrid = grid();
        plankGrid.setItem(0, withMana(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), 20, 8, 0, 0));
        final ItemStack manaPlanks = recipes.getRecipeFor(RecipeType.CRAFTING, plankGrid, level)
                .orElseThrow().assemble(plankGrid, access);
        helper.assertTrue(manaPlanks.is(TheKerllos.SOURCE_PLANKS_ITEM.get()) && manaPlanks.getCount() == 4
                        && manaOf(manaPlanks, ManaAttribute.MANA1) == 5
                        && manaOf(manaPlanks, ManaAttribute.MANA2) == 2,
                "带 20 本源 8 虚无的原木合成 4 块木板应各得 5 本源 2 虚无");
        plankGrid.setItem(0, withMana(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), 10, 0, 0, 0));
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, plankGrid, level).isEmpty(),
                "10 点本源无法被 4 块木板整除时应拦截");

        // 4. 熔炉烧炼：普通无 NBT、整除继承、不整除拒绝烧炼。
        final var plainLogIn = new SimpleContainer(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()));
        final ItemStack plainCrystals = recipes.getRecipeFor(RecipeType.SMELTING, plainLogIn, level)
                .orElseThrow().assemble(plainLogIn, access);
        helper.assertTrue(plainCrystals.is(TheKerllos.SOURCE_CRYSTAL.get()) && plainCrystals.getCount() == 4
                        && !plainCrystals.hasTag(),
                "普通本源原木烧炼 4 颗结晶不应写入冗余标签");

        final var divLogIn = new SimpleContainer(withMana(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), 40, 8, 0, 0));
        final ItemStack divCrystals = recipes.getRecipeFor(RecipeType.SMELTING, divLogIn, level)
                .orElseThrow().assemble(divLogIn, access);
        helper.assertTrue(divCrystals.getCount() == 4
                        && manaOf(divCrystals, ManaAttribute.MANA1) == 35
                        && manaOf(divCrystals, ManaAttribute.MANA2) == 2,
                "带 40 本源 8 虚无的原木烧 4 颗结晶应各得 35 本源 2 虚无");

        final var indivLogIn = new SimpleContainer(withMana(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), 10, 0, 0, 0));
        helper.assertTrue(recipes.getRecipeFor(RecipeType.SMELTING, indivLogIn, level).isEmpty(),
                "带 10 本源的原木烧 4 颗结晶因不可整除应拒绝匹配");

        // 真实熔炉也不得消耗燃料烧炼不可整除原木。
        final BlockPos furnaceRel = new BlockPos(0, 1, 0);
        final BlockPos furnacePos = helper.absolutePos(furnaceRel);
        helper.setBlock(furnaceRel, Blocks.FURNACE);
        final var furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        furnace.setItem(0, withMana(new ItemStack(TheKerllos.SOURCE_LOG_ITEM.get()), 10, 0, 0, 0));
        furnace.setItem(1, new ItemStack(Items.COAL, 1));
        for (int t = 0; t < 20; t++) {
            AbstractFurnaceBlockEntity.serverTick(level, furnacePos, level.getBlockState(furnacePos), furnace);
        }
        helper.assertTrue(furnace.getItem(1).getCount() == 1 && furnace.getItem(2).isEmpty(),
                "不可整除原木在真实熔炉中不得消耗燃料或产出结晶");

        // 单产物烧炼：1 块带 7 本源的木板 -> 1 颗带 32 本源结晶。
        final var singleIn = new SimpleContainer(withMana(new ItemStack(TheKerllos.SOURCE_PLANKS_ITEM.get()), 7, 0, 0, 0));
        final ItemStack singleCrystal = recipes.getRecipeFor(RecipeType.SMELTING, singleIn, level)
                .orElseThrow().assemble(singleIn, access);
        helper.assertTrue(singleCrystal.getCount() == 1 && manaOf(singleCrystal, ManaAttribute.MANA1) == 32,
                "带 7 本源的木板烧 1 颗结晶应得 32 本源");
    }

    @GameTest(template = "compact_arena", timeoutTicks = 90)
    public static void staffRequiresZeroBeforeSwitchAndRedglowRejectsExtraMana(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos tankRel = new BlockPos(2, 3, 4);
        helper.setBlock(tankRel, TheKerllos.VOID_MANA_TANK.get());
        final var tank = (VoidManaTankBlockEntity) level.getBlockEntity(helper.absolutePos(tankRel));
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 100), IFluidHandler.FluidAction.EXECUTE);

        final FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "staff-zero-test"));
        final Vec3 eyeBase = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        player.setPos(eyeBase.x, eyeBase.y, eyeBase.z);
        player.setNoGravity(true);
        player.setYHeadRot(0);

        // 法杖自带额外衍构魔力 7，充能切换时应完整保留。
        final ItemStack staff = withMana(new ItemStack(TheKerllos.GRAVITY_STAFF.get()), 0, 0, 7, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 2));

        // 1. 空形态充本源 -> 25 本源。
        staff.use(level, player, InteractionHand.MAIN_HAND);
        for (int t = 0; t < GravityStaffItem.CHARGE_TICKS; t++) player.doTick();
        helper.assertTrue(manaOf(staff, ManaAttribute.MANA1) == 25 && manaOf(staff, ManaAttribute.MANA3) == 7,
                "空法杖充本源应写入 25 本源并保留额外衍构魔力");

        // 2. 本源未归零时禁止切虚无。
        final var hit = (BlockHitResult) player.pick(player.getBlockReach(), 1.0F, false);
        final var ctx = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        staff.useOn(ctx);
        helper.assertFalse(player.isUsingItem(), "本源未归零时不能切换为虚无形态");
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA1, 5);
        staff.useOn(ctx);
        helper.assertFalse(player.isUsingItem(), "本源尚余 5 点时仍不能切换为虚无形态");

        // 3. 本源归零后才可充虚无；虚无未归零时同样禁止切本源。
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA1, 0);
        staff.useOn(ctx);
        helper.assertTrue(player.isUsingItem(), "本源归零后应允许瞄准储罐充虚无");
        for (int t = 0; t < GravityStaffItem.CHARGE_TICKS; t++) player.doTick();
        helper.assertTrue(manaOf(staff, ManaAttribute.MANA2) == 25 && manaOf(staff, ManaAttribute.MANA3) == 7
                        && tank.getFluid().getAmount() == 75,
                "归零后应成功充入 25 虚无并保留衍构魔力");
        staff.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertFalse(player.isUsingItem(), "虚无未归零时不能切回本源形态");
        player.discard();

        // 4. 荧红悬浊液严格拦截（方案 1）：仅允许恰好 500 本源充能粉 + 无魔力粘液球。
        final BlockPos cauldronRel = new BlockPos(1, 2, 1);
        final BlockPos cauldronPos = helper.absolutePos(cauldronRel);
        helper.setBlock(cauldronRel, TheKerllos.REDGLOW_SUSPENSION_CAULDRON.get());
        final var cauldron = (SourceCrystalCauldronBlockEntity) level.getBlockEntity(cauldronPos);
        cauldron.setFluid(new FluidStack(Fluids.WATER, 1000));

        final ItemEntity overDust = spawnStill(level, cauldronPos, 0.55d,
                withMana(new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()), 501, 0, 0, 0));
        final ItemEntity mixedDust = spawnStill(level, cauldronPos, 0.45d,
                withMana(new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()), 500, 1, 0, 0));
        final ItemEntity manaSlime = spawnStill(level, cauldronPos, 0.5d,
                withMana(new ItemStack(Items.SLIME_BALL), 1, 0, 0, 0));
        final ItemEntity plainSlime = spawnStill(level, cauldronPos, 0.52d, new ItemStack(Items.SLIME_BALL));

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER)
                            && !overDust.isRemoved() && !mixedDust.isRemoved() && !plainSlime.isRemoved(),
                    "超额 501 本源或含其他属性的充能粉不得触发悬浊液转化");
            overDust.discard();
            mixedDust.discard();
            plainSlime.discard();
            final ItemEntity exactDust = spawnStill(level, cauldronPos, 0.55d,
                    SourceEnrichmentBasinBlockEntity.createChargedDust());
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(cauldron.getFluid().getFluid().isSame(Fluids.WATER)
                                && !exactDust.isRemoved() && !manaSlime.isRemoved(),
                        "带附加魔力的粘液球不得触发悬浊液转化");
                manaSlime.discard();
                final ItemEntity okSlime = spawnStill(level, cauldronPos, 0.5d, new ItemStack(Items.SLIME_BALL));
                helper.runAfterDelay(20, () -> {
                    helper.assertTrue(cauldron.getFluid().getFluid().isSame(ManaFluids.REDGLOW_SUSPENSION.source.get())
                                    && exactDust.isRemoved() && okSlime.isRemoved(),
                            "恰好 500 本源充能粉与无魔力粘液球应正常转化为荧红悬浊液");
                    helper.succeed();
                });
            });
        });
    }

    private static ItemEntity spawnStill(final net.minecraft.server.level.ServerLevel level,
                                         final BlockPos pos, final double xOffset, final ItemStack stack) {
        final ItemEntity entity = new ItemEntity(level, pos.getX() + xOffset, pos.getY() + 0.6d, pos.getZ() + 0.5d, stack);
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setPickUpDelay(32767);
        level.addFreshEntity(entity);
        return entity;
    }

    private static void checkZeroedSourceCrystalRejectedAndBlockedRedglowPauses(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        final AABB box = new AABB(pos).inflate(2.0d);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);

        helper.setBlock(rel, TheKerllos.SOURCE_ENRICHMENT_BASIN.get());
        final var basin = (SourceEnrichmentBasinBlockEntity) level.getBlockEntity(pos);

        // 1. 显式归零的本源结晶（{thekerllos:mana: {mana1: 0}}）不得回落为 25 mB 固定产魔。
        final ItemStack zeroCrystal = new ItemStack(TheKerllos.SOURCE_CRYSTAL.get());
        ManaStorage.set(ManaStorage.itemTag(zeroCrystal), ManaAttribute.MANA1, 0);
        final ItemEntity zeroDrop = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                zeroCrystal);
        level.addFreshEntity(zeroDrop);
        helper.assertTrue(basin.convertDrop(zeroDrop, ManaAttribute.MANA1) == 0
                        && basin.convertSourceCrystal(zeroDrop) == 0
                        && basin.getFluid().isEmpty() && !zeroDrop.isRemoved(),
                "显式归零的本源结晶不得在富集池凭空转化为 25 mB 本源魔力");
        zeroDrop.discard();

        // 普通无显式标签的本源结晶仍正常产魔 25 mB。
        final ItemEntity plainDrop = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
        level.addFreshEntity(plainDrop);
        helper.assertTrue(basin.convertSourceCrystal(plainDrop) == 25 && basin.getFluid().getAmount() == 25,
                "普通本源结晶仍应正常转化为 25 mB 本源魔力");

        // 2. 四侧被方块围死时，充能萤红混合粉应暂缓扣费；腾出一侧后立即正常出料。
        basin.fill(new FluidStack(ManaFluids.SOURCE.source.get(), 475), IFluidHandler.FluidAction.EXECUTE);
        basin.setHeld(new ItemStack(Items.REDSTONE_TORCH));
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(rel.above().relative(side), Blocks.STONE);
        }
        final ItemEntity dust = new ItemEntity(level, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get()));
        level.addFreshEntity(dust);
        helper.assertTrue(basin.tryChargeRedglow(dust) == 0
                        && basin.getFluid().getAmount() == 500 && !dust.isRemoved(),
                "四侧受阻时充能萤红混合粉必须暂缓扣费");

        helper.setBlock(rel.above().east(), Blocks.AIR);
        helper.assertTrue(basin.tryChargeRedglow(dust) == 1 && basin.getFluid().isEmpty(),
                "腾出东侧出料口后充能萤红混合粉应正常扣费并产出");
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
    }
}
