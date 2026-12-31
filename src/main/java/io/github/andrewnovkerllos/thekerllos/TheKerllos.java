// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import io.github.andrewnovkerllos.thekerllos.item.SourceBuildingItem;
import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyBlock;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyMenu;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.block.ConstructLine;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;

import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import io.github.andrewnovkerllos.thekerllos.item.BraveFruitItem;
import io.github.andrewnovkerllos.thekerllos.item.CrumbPieItem;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidBladeItem;
import io.github.andrewnovkerllos.thekerllos.item.UsurperItem;
import io.github.andrewnovkerllos.thekerllos.item.ReaperItem;
import io.github.andrewnovkerllos.thekerllos.item.VoidSoulCrystalItem;
import io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity;
import io.github.andrewnovkerllos.thekerllos.entity.UsurperOrb;
import io.github.andrewnovkerllos.thekerllos.item.TidalOathItem;
import io.github.andrewnovkerllos.thekerllos.item.WindPerchBowItem;
import io.github.andrewnovkerllos.thekerllos.entity.DayNightSlash;
import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import io.github.andrewnovkerllos.thekerllos.item.FateCrossbowItem;
import io.github.andrewnovkerllos.thekerllos.entity.WindField;
import io.github.andrewnovkerllos.thekerllos.entity.TidalWave;
import io.github.andrewnovkerllos.thekerllos.entity.ThrownTidalOath;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.entity.IceBolt;
import io.github.andrewnovkerllos.thekerllos.item.HeartOfAncientPlantsItem;
import io.github.andrewnovkerllos.thekerllos.item.GlintingItem;
import io.github.andrewnovkerllos.thekerllos.item.CreativeGravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.KerllosBladeItem;
import io.github.andrewnovkerllos.thekerllos.item.PrimalBadgeItem;
import io.github.andrewnovkerllos.thekerllos.item.SourceManaLensItem;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import org.slf4j.Logger;

/** Entry point for The Kerllos. Content registrations will be added as features are developed. */
@Mod(TheKerllos.MODID)
public final class TheKerllos {
    public static final String MODID = "thekerllos";
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Items in this tag enable the mana HUD while held or worn in the Kerllos curio slot. */
    public static final net.minecraft.tags.TagKey<Item> MANA_LENS_TAG =
            net.minecraft.tags.ItemTags.create(new net.minecraft.resources.ResourceLocation(MODID, "mana_lens"));

    /** Items are registered under the "thekerllos" namespace. */
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    /** Entities registered under the "thekerllos" namespace. */
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    /** Blocks registered under the "thekerllos" namespace. */
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    /** Block entities registered under the "thekerllos" namespace. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MODID);
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<io.github.andrewnovkerllos.thekerllos.recipe.SoulTransformingShapedRecipe>>
            SOUL_TRANSFORMING_SHAPED = RECIPE_SERIALIZERS.register("soul_transforming_shaped",
            io.github.andrewnovkerllos.thekerllos.recipe.SoulTransformingShapedRecipe.Serializer::new);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingShapedRecipe>>
            MANA_INHERITING_SHAPED = RECIPE_SERIALIZERS.register("mana_inheriting_shaped",
            io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingShapedRecipe.Serializer::new);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingShapelessRecipe>>
            MANA_INHERITING_SHAPELESS = RECIPE_SERIALIZERS.register("mana_inheriting_shapeless",
            io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingShapelessRecipe.Serializer::new);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingSmeltingRecipe>>
            MANA_INHERITING_SMELTING = RECIPE_SERIALIZERS.register("mana_inheriting_smelting",
            io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingSmeltingRecipe.Serializer::new);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingBlastingRecipe>>
            MANA_INHERITING_BLASTING = RECIPE_SERIALIZERS.register("mana_inheriting_blasting",
            io.github.andrewnovkerllos.thekerllos.recipe.ManaInheritingBlastingRecipe.Serializer::new);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType<?>>
            TRUNK_PLACER_TYPES = DeferredRegister.create(Registries.TRUNK_PLACER_TYPE, MODID);
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType<io.github.andrewnovkerllos.thekerllos.worldgen.SourceTreeTrunkPlacer>>
            SOURCE_TRUNK_PLACER = TRUNK_PLACER_TYPES.register("source_trunk_placer",
            () -> new net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType<>(
                    io.github.andrewnovkerllos.thekerllos.worldgen.SourceTreeTrunkPlacer.CODEC));
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType<?>>
            FOLIAGE_PLACER_TYPES = DeferredRegister.create(Registries.FOLIAGE_PLACER_TYPE, MODID);
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType<io.github.andrewnovkerllos.thekerllos.worldgen.CrystalClusterFoliagePlacer>>
            CRYSTAL_CLUSTER_FOLIAGE_PLACER = FOLIAGE_PLACER_TYPES.register("crystal_cluster_foliage_placer",
            () -> new net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType<>(
                    io.github.andrewnovkerllos.thekerllos.worldgen.CrystalClusterFoliagePlacer.CODEC));
    public static final RegistryObject<SimpleParticleType> USURPER_SMOKE =
            PARTICLES.register("usurper_smoke", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> VOID_SMOKE =
            PARTICLES.register("void_smoke", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> CURSE_SMOKE =
            PARTICLES.register("curse_smoke", () -> new SimpleParticleType(false));

    /** Source absorption: the basin pulls source motes inward when its pool grows. */
    public static final RegistryObject<ParticleType<io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions>>
            SOURCE_ABSORPTION = PARTICLES.register("source_absorption",
            () -> new io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionParticleType());

    /** Void absorption: slower void-tinted convergence motes used by the void sacrifice altar. */
    public static final RegistryObject<ParticleType<io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions>>
            VOID_ABSORPTION = PARTICLES.register("void_absorption",
            () -> new io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionParticleType());

    public static final RegistryObject<SimpleParticleType> REDGLOW_CRYSTALLIZATION =
            PARTICLES.register("redglow_crystallization", () -> new SimpleParticleType(false));

    /** 聚魔水晶向蚀刻台输送能量连线的纯白自发光粒子（客户端按魔力属性实时染色）。 */
    public static final RegistryObject<SimpleParticleType> ETCHING_BEAM =
            PARTICLES.register("etching_beam", () -> new SimpleParticleType(false));

    /** Domain wall: upward-floating plant-green recolored basin motes forming the ancient plants domain wall. */
    public static final RegistryObject<SimpleParticleType> DOMAIN_WALL =
            PARTICLES.register("domain_wall", () -> new SimpleParticleType(false));

    /** Void sacrifice circle crown: Lodestone spiral particle hovering above the formed multiblock. */
    public static final RegistryObject<team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType>
            VOID_CIRCLE_SPIRAL = PARTICLES.register("void_circle_spiral",
            team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType::new);

    /** Void ritual array crown: Lodestone sigil particle hovering above the formed 9x7x9 multiblock. */
    public static final RegistryObject<team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType>
            VOID_RITUAL_ARRAY_SIGIL = PARTICLES.register("void_ritual_array_sigil",
            team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType::new);

    /** Source ritual array crown: Lodestone vortex particle hovering above the formed 11x9x11 multiblock. */
    public static final RegistryObject<team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType>
            SOURCE_RITUAL_ARRAY_VORTEX = PARTICLES.register("source_ritual_array_vortex",
            team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType::new);

    /** Global loot modifier serializers (e.g. natural bee nest isomeric honeycomb drop). */
    public static final DeferredRegister<com.mojang.serialization.Codec<? extends net.minecraftforge.common.loot.IGlobalLootModifier>>
            LOOT_MODIFIER_SERIALIZERS = DeferredRegister.create(
            ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);
    public static final RegistryObject<com.mojang.serialization.Codec<IsomericHoneycombDrops.Modifier>>
            ISOMERIC_HONEYCOMB_LOOT_MODIFIER = LOOT_MODIFIER_SERIALIZERS.register("isomeric_honeycomb",
            () -> IsomericHoneycombDrops.Modifier.CODEC);

    /** The dedicated "Kerllos" creative tab for all mod content. */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /**
     * Kerllos Blade: an iron-grade sword. Chills the target
     * on hit and fires ice bolts after a charged right click.
     */
    public static final RegistryObject<Item> KERLLOS_BLADE = ITEMS.register("ice_blade",
            () -> new KerllosBladeItem(Tiers.IRON, 4, -2.4f, new Item.Properties()));
    public static final RegistryObject<SimpleParticleType> ANNIHILATION_PARTICLE =
            PARTICLES.register("annihilation", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> ANNIHILATION_BURST_PARTICLE =
            PARTICLES.register("annihilation_burst", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> ANNIHILATION_GROUND_PARTICLE =
            PARTICLES.register("annihilation_ground", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> VOID_MARK_PARTICLE =
            PARTICLES.register("void_mark", () -> new SimpleParticleType(false));
    // 玩家基础伤害 1 + 钻石工具等级加成 3 + 剑伤害 7 = 11。
    public static final RegistryObject<Item> VOID_BLADE = ITEMS.register("void_blade",
            VoidBladeItem::new);
    public static final RegistryObject<Item> USURPER = ITEMS.register("usurper", UsurperItem::new);
    public static final RegistryObject<Item> REAPER = ITEMS.register("reaper", ReaperItem::new);
    public static final RegistryObject<Item> VOID_SOUL_CRYSTAL = ITEMS.register("void_soul_crystal",
            VoidSoulCrystalItem::new);
    public static final RegistryObject<EntityType<SoulVortexEntity>> SOUL_VORTEX = ENTITIES.register("soul_vortex",
            () -> EntityType.Builder.<SoulVortexEntity>of(SoulVortexEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(12).updateInterval(1).build("soul_vortex"));
    public static final RegistryObject<Item> USURPER_ORB = ITEMS.register("usurper_orb",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<EntityType<UsurperOrb>> USURPER_ORB_ENTITY = ENTITIES.register("usurper_orb",
            () -> EntityType.Builder.<UsurperOrb>of(UsurperOrb::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F).clientTrackingRange(6).updateInterval(1).noSave().build("usurper_orb"));
    public static final RegistryObject<Item> DAY_NIGHT_CYCLE = ITEMS.register("day_night_cycle",
            DayNightCycleItem::new);
    public static final RegistryObject<Item> FATE_CROSSBOW = ITEMS.register("fate_crossbow", FateCrossbowItem::new);
    public static final RegistryObject<Item> WIND_PERCH_BOW = ITEMS.register("wind_perch_bow", WindPerchBowItem::new);
    public static final RegistryObject<Item> TIDAL_CRYSTAL = ITEMS.register("tidal_crystal",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> ABYSSAL_PEARL = ITEMS.register("abyssal_pearl",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> TIDAL_OATH = ITEMS.register("tidal_oath", TidalOathItem::new);
    public static final RegistryObject<Item> GRAVITY_STAFF = ITEMS.register("gravity_staff", GravityStaffItem::new);

    /**
     * Heart of Ancient Plants: right-click unfolds a 20-block domain that heals
     * the user and non-hostile creatures with Regeneration V while poisoning
     * and withering hostile creatures for fifteen seconds. Crops inside are instantly grown.
     */
    public static final RegistryObject<Item> HEART_OF_ANCIENT_PLANTS = ITEMS.register("heart_of_ancient_plants",
            () -> new HeartOfAncientPlantsItem(new Item.Properties()));

    /** Ice shard: drops from packed ice (5%) and blue ice (15%). */
    public static final RegistryObject<Item> ICE_SHARD = ITEMS.register("ice_shard",
            () -> new Item(new Item.Properties()));

    /** Frost steel ingot: alloyed from iron with 100 mB source mana in the enrichment basin. */
    public static final RegistryObject<Item> FROST_STEEL_INGOT = ITEMS.register("frost_steel_ingot",
            () -> new Item(new Item.Properties()));

    /** 屑派绘制的五种锭。 */
    public static final RegistryObject<Item> SOUL_FLAME_INGOT = ITEMS.register("soul_flame_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> MOLTEN_GOLD_INGOT = ITEMS.register("molten_gold_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> DIORITE_ALLOY_INGOT = ITEMS.register("diorite_alloy_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> DIORITE_ALLOY_BLANK = ITEMS.register("diorite_alloy_blank",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CONSTRUCTION_CRYSTAL = ITEMS.register("construction_crystal",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CONSTRUCTION_CORE = ITEMS.register("construction_core",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<io.github.andrewnovkerllos.thekerllos.recipe.ManaStonecuttingRecipe.Serializer>
            MANA_STONECUTTING = RECIPE_SERIALIZERS.register("mana_stonecutting",
            io.github.andrewnovkerllos.thekerllos.recipe.ManaStonecuttingRecipe.Serializer::new);

    public static final RegistryObject<Block> CONSTRUCTION_TANK = BLOCKS.register("construction_mana_tank",
            ConstructionTankBlock::new);
    public static final RegistryObject<Item> CONSTRUCTION_TANK_ITEM = ITEMS.register("construction_mana_tank",
            io.github.andrewnovkerllos.thekerllos.item.ConstructionTransfer.TankItem::new);
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<ConstructionTankBlock.Tank>>
            CONSTRUCTION_TANK_BE = BLOCK_ENTITY_TYPES.register("construction_mana_tank",
            () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    ConstructionTankBlock.Tank::new, CONSTRUCTION_TANK.get()).build(null));
    public static final RegistryObject<Item> CONSTRUCTION_CELL = ITEMS.register("construction_cell",
            io.github.andrewnovkerllos.thekerllos.item.ConstructionTransfer.Cell::new);
    public static final RegistryObject<Block> DISSOCIATOR = BLOCKS.register("dissociator", DissociatorBlock::new);
    public static final RegistryObject<Item> DISSOCIATOR_ITEM = ITEMS.register("dissociator",
            () -> new BlockItem(DISSOCIATOR.get(), new Item.Properties()));
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<DissociatorBlockEntity>>
            DISSOCIATOR_BE = BLOCK_ENTITY_TYPES.register("dissociator",
            () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    DissociatorBlockEntity::new, DISSOCIATOR.get()).build(null));
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, MODID);
    public static final RegistryObject<MenuType<DissociatorMenu>> DISSOCIATOR_MENU = MENUS.register("dissociator",
            () -> new MenuType<>(DissociatorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    /** 衍构系列建筑砖块与装饰构件（闪长合金块、衍构合金砖套、錾制衍构合金砖、衍构合金柱）。 */
    public static final RegistryObject<Block> DIORITE_ALLOY_BLOCK = BLOCKS.register("diorite_alloy_block",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 6.0F)
                    .requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> DIORITE_ALLOY_BLOCK_ITEM = ITEMS.register("diorite_alloy_block",
            () -> new BlockItem(DIORITE_ALLOY_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ALLOY_BRICKS = BLOCKS.register("construct_alloy_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 6.0F)
                    .requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> CONSTRUCT_ALLOY_BRICKS_ITEM = ITEMS.register("construct_alloy_bricks",
            () -> new BlockItem(CONSTRUCT_ALLOY_BRICKS.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ALLOY_BRICK_STAIRS = BLOCKS.register("construct_alloy_brick_stairs",
            () -> new net.minecraft.world.level.block.StairBlock(
                    () -> CONSTRUCT_ALLOY_BRICKS.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(CONSTRUCT_ALLOY_BRICKS.get())));
    public static final RegistryObject<Item> CONSTRUCT_ALLOY_BRICK_STAIRS_ITEM = ITEMS.register("construct_alloy_brick_stairs",
            () -> new BlockItem(CONSTRUCT_ALLOY_BRICK_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ALLOY_BRICK_SLAB = BLOCKS.register("construct_alloy_brick_slab",
            () -> new net.minecraft.world.level.block.SlabBlock(
                    BlockBehaviour.Properties.copy(CONSTRUCT_ALLOY_BRICKS.get())));
    public static final RegistryObject<Item> CONSTRUCT_ALLOY_BRICK_SLAB_ITEM = ITEMS.register("construct_alloy_brick_slab",
            () -> new BlockItem(CONSTRUCT_ALLOY_BRICK_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ALLOY_BRICK_WALL = BLOCKS.register("construct_alloy_brick_wall",
            () -> new net.minecraft.world.level.block.WallBlock(
                    BlockBehaviour.Properties.copy(CONSTRUCT_ALLOY_BRICKS.get())));
    public static final RegistryObject<Item> CONSTRUCT_ALLOY_BRICK_WALL_ITEM = ITEMS.register("construct_alloy_brick_wall",
            () -> new BlockItem(CONSTRUCT_ALLOY_BRICK_WALL.get(), new Item.Properties()));

    public static final RegistryObject<Block> CHISELED_CONSTRUCT_ALLOY_BRICKS = BLOCKS.register(
            "chiseled_construct_alloy_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(CONSTRUCT_ALLOY_BRICKS.get())));
    public static final RegistryObject<Item> CHISELED_CONSTRUCT_ALLOY_BRICKS_ITEM = ITEMS.register(
            "chiseled_construct_alloy_bricks",
            () -> new BlockItem(CHISELED_CONSTRUCT_ALLOY_BRICKS.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ALLOY_PILLAR = BLOCKS.register("construct_alloy_pillar",
            () -> new net.minecraft.world.level.block.RotatedPillarBlock(
                    BlockBehaviour.Properties.copy(CONSTRUCT_ALLOY_BRICKS.get())));
    public static final RegistryObject<Item> CONSTRUCT_ALLOY_PILLAR_ITEM = ITEMS.register("construct_alloy_pillar",
            () -> new BlockItem(CONSTRUCT_ALLOY_PILLAR.get(), new Item.Properties()));

    /** 衍构装配阵四大专用方块（装配台、装配平台、置物台、16000 mB 装配核心）。 */
    public static final RegistryObject<Block> CONSTRUCT_ASSEMBLY_TABLE = BLOCKS.register("construct_assembly_table",
            () -> new AssemblyBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion(), true));
    public static final RegistryObject<Item> CONSTRUCT_ASSEMBLY_TABLE_ITEM = ITEMS.register("construct_assembly_table",
            () -> new BlockItem(CONSTRUCT_ASSEMBLY_TABLE.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_ASSEMBLY_PLATFORM = BLOCKS.register("construct_assembly_platform",
            () -> new io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyBlocks.ShapedBlock(
                    BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                            .strength(4.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion(),
                    io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyBlocks.PLATFORM_SHAPE));
    public static final RegistryObject<Item> CONSTRUCT_ASSEMBLY_PLATFORM_ITEM = ITEMS.register("construct_assembly_platform",
            () -> new BlockItem(CONSTRUCT_ASSEMBLY_PLATFORM.get(), new Item.Properties()));

    public static final RegistryObject<Block> CONSTRUCT_PEDESTAL = BLOCKS.register("construct_pedestal",
            () -> new AssemblyBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion(), false));
    public static final RegistryObject<Item> CONSTRUCT_PEDESTAL_ITEM = ITEMS.register("construct_pedestal",
            () -> new BlockItem(CONSTRUCT_PEDESTAL.get(), new Item.Properties()));

    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<AssemblyEntity>>
            ASSEMBLY_BE = BLOCK_ENTITY_TYPES.register("construct_assembly",
            () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(AssemblyEntity::new,
                    CONSTRUCT_ASSEMBLY_TABLE.get(), CONSTRUCT_PEDESTAL.get()).build(null));
    public static final RegistryObject<MenuType<AssemblyMenu>> ASSEMBLY_MENU = MENUS.register("construct_assembly",
            () -> new MenuType<>(AssemblyMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryObject<team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType>
            ASSEMBLY_FIELD = PARTICLES.register("assembly_field",
            team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType::new);

    public static final RegistryObject<Block> CONSTRUCT_ASSEMBLY_CORE = BLOCKS.register("construct_assembly_core",
            () -> new io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock(
                    BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                            .strength(4.5F, 6.0F).requiresCorrectToolForDrops().noOcclusion()
                            .lightLevel(state -> 8)));
    public static final RegistryObject<Item> CONSTRUCT_ASSEMBLY_CORE_ITEM = ITEMS.register("construct_assembly_core",
            () -> new BlockItem(CONSTRUCT_ASSEMBLY_CORE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity>>
            CONSTRUCT_ASSEMBLY_CORE_BE = BLOCK_ENTITY_TYPES.register("construct_assembly_core",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock.CoreEntity::new,
                    CONSTRUCT_ASSEMBLY_CORE.get()).build(null));
    public static final RegistryObject<Item> VITALITY_INGOT = ITEMS.register("vitality_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FROST_CRYSTAL_INGOT = ITEMS.register("frost_crystal_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SOURCE_GILDED_INGOT = ITEMS.register("source_gilded_ingot",
            SourceGildedIngotItem::new);
    public static final RegistryObject<Item> CONFLUENCE_INGOT = ITEMS.register("confluence_ingot",
            () -> new Item(new Item.Properties()));

    /** 勇敢果实、果瓣与果屑。 */
    public static final RegistryObject<Item> BRAVE_FRUIT = ITEMS.register("brave_fruit", BraveFruitItem::new);
    public static final RegistryObject<Item> BRAVE_FRUIT_SLICE = ITEMS.register("brave_fruit_slice",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(6).saturationMod(0.5F).build())));
    public static final RegistryObject<Item> FRUIT_CRUMB = ITEMS.register("fruit_crumb",
            () -> new Item(new Item.Properties()));
    /** 屑派与切块屑派（切块屑派不可食用，仅作合成材料）。 */
    public static final RegistryObject<Item> CRUMB_PIE = ITEMS.register("xie_pie", CrumbPieItem::new);
    public static final RegistryObject<Item> CRUMB_PIE_SLICE = ITEMS.register("xie_pie_slice",
            () -> new Item(new Item.Properties()));

    /** Mystic leaf: shearing oak leaves (5%) or spruce leaves (15%), Fortune scales the count. */
    public static final RegistryObject<Item> MYSTIC_LEAF = ITEMS.register("mystic_leaf",
            () -> new Item(new Item.Properties()));

    /** Primal badge: right-click re-rolls mana1..3 to a 200 total and fixes the talent, once per save. */
    public static final RegistryObject<Item> PRIMAL_BADGE = ITEMS.register("primal_badge",
            () -> new PrimalBadgeItem(new Item.Properties().stacksTo(1)));

    /** Redglow mixed dust: crafting material only; no recipe or use has been assigned yet. */
    public static final RegistryObject<Block> CONSTRUCT_PORT = BLOCKS.register("construct_port", ConstructLine.Port::new);
    public static final RegistryObject<Item> CONSTRUCT_PORT_ITEM = ITEMS.register("construct_port",
            () -> new BlockItem(CONSTRUCT_PORT.get(), new Item.Properties()));
    public static final RegistryObject<Block> REDGLOW_LINE = BLOCKS.register("redglow_mixed_dust", ConstructLine.Dust::new);
    public static final RegistryObject<Item> REDGLOW_MIXED_DUST = ITEMS.register("redglow_mixed_dust",
            () -> new BlockItem(REDGLOW_LINE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<ConstructLine.Node>> LINE_BE = BLOCK_ENTITY_TYPES.register(
            "construct_line", () -> BlockEntityType.Builder.of(ConstructLine.Node::new,
                    REDGLOW_LINE.get(), CONSTRUCT_PORT.get()).build(null));

    /** Powered redglow dust: same material, permanently glinting for display only (no enchantment). */
    public static final RegistryObject<Item> POWERED_REDGLOW_MIXED_DUST =
            ITEMS.register("powered_redglow_mixed_dust",
                    () -> new GlintingItem(new Item.Properties().stacksTo(1)));

    /** Source mana lens: worn in the Kerllos curio slot; shows the mana HUD while equipped. */
    public static final RegistryObject<Item> SOURCE_MANA_LENS = ITEMS.register("source_mana_lens",
            () -> new SourceManaLensItem(new Item.Properties()));

    public static final RegistryObject<Item> CREATIVE_GRAVITY_STAFF = ITEMS.register(
            "creative_gravity_staff", CreativeGravityStaffItem::new);

    /** Source crystal: smelted from Source Wood logs and wood derivatives. */
    public static final RegistryObject<Item> SOURCE_CRYSTAL = ITEMS.register("source_crystal",
            () -> new Item(new Item.Properties()));

    /** 无序结晶：六种生物玩家击杀独立掉落，用于蚀刻台刷新与无序之星虚无仪式。 */
    public static final RegistryObject<Item> DISORDER_CRYSTAL = ITEMS.register("disorder_crystal",
            () -> new Item(new Item.Properties()));

    /** 无序之星：虚无仪式产物，右键无条件获得无序珍珠（冷却 60 秒），亦用于合成聚魔水晶。 */
    public static final RegistryObject<Item> DISORDER_STAR = ITEMS.register("disorder_star",
            io.github.andrewnovkerllos.thekerllos.item.DisorderStarItem::new);

    /** 无序珍珠：传送效果同原版末影珍珠，传送成功 5 秒后将使用者强制传回初始位置。 */
    public static final RegistryObject<Item> DISORDER_PEARL = ITEMS.register("disorder_pearl",
            io.github.andrewnovkerllos.thekerllos.item.DisorderPearlItem::new);

    public static final RegistryObject<EntityType<io.github.andrewnovkerllos.thekerllos.entity.ThrownDisorderPearl>>
            THROWN_DISORDER_PEARL = ENTITIES.register("thrown_disorder_pearl",
            () -> EntityType.Builder.<io.github.andrewnovkerllos.thekerllos.entity.ThrownDisorderPearl>of(
                            io.github.andrewnovkerllos.thekerllos.entity.ThrownDisorderPearl::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).build("thrown_disorder_pearl"));

    /** 聚魔水晶方块：无底座，任意方块上均可放置，BER 渲染双层纯玻璃旋转框与符文核心，保留自身魔力。 */
    public static final RegistryObject<Block> MANA_GATHERING_CRYSTAL = BLOCKS.register("mana_gathering_crystal",
            () -> new io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock(
                    BlockBehaviour.Properties.copy(Blocks.AMETHYST_BLOCK)
                            .noOcclusion()
                            .lightLevel(state -> 10)));

    public static final RegistryObject<Item> MANA_GATHERING_CRYSTAL_ITEM = ITEMS.register("mana_gathering_crystal",
            () -> new BlockItem(MANA_GATHERING_CRYSTAL.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock.CrystalEntity>>
            MANA_GATHERING_CRYSTAL_BE = BLOCK_ENTITY_TYPES.register("mana_gathering_crystal",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock.CrystalEntity::new,
                    MANA_GATHERING_CRYSTAL.get()).build(null));

    /** 蚀刻基座方块：与蚀刻台风格统一，聚魔水晶仅置于其正上方时有效链接 9×9 内蚀刻台。 */
    public static final RegistryObject<Block> ETCHING_PEDESTAL = BLOCKS.register("etching_pedestal",
            () -> new io.github.andrewnovkerllos.thekerllos.block.EtchingPedestalBlock(
                    BlockBehaviour.Properties.copy(Blocks.DEEPSLATE_BRICKS)
                            .strength(4.0F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.EtchingPedestalBlock.Material>>
            ETCHING_PEDESTAL_BE = BLOCK_ENTITY_TYPES.register("etching_pedestal", () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.EtchingPedestalBlock.Material::new,
                    ETCHING_PEDESTAL.get()).build(null));
    public static final RegistryObject<Item> ETCHING_PEDESTAL_ITEM = ITEMS.register("etching_pedestal",
            () -> new BlockItem(ETCHING_PEDESTAL.get(), new Item.Properties()));

    /** Isomeric honeycomb: drops from naturally generated bee nests (first break guaranteed, 25% thereafter). */
    public static final RegistryObject<Item> ISOMERIC_HONEYCOMB = ITEMS.register("isomeric_honeycomb",
            () -> new Item(new Item.Properties()));

    /** Void reaction core: crafting component only, no use assigned yet. */
    public static final RegistryObject<Item> VOID_REACTION_CORE = ITEMS.register("void_reaction_core",
            () -> new Item(new Item.Properties()));

    /** Bottled lightning: decorative item only, no use or recipe assigned yet. */
    public static final RegistryObject<Item> BOTTLED_LIGHTNING = ITEMS.register("bottled_lightning",
            () -> new Item(new Item.Properties().stacksTo(1)));

    /** 荧红悬浊液桶：舀取/倒出荧红悬浊液。 */
    public static final RegistryObject<Item> REDGLOW_SUSPENSION_BUCKET =
            ITEMS.register("redglow_suspension_bucket",
                    () -> new BucketItem(
                            () -> (net.minecraft.world.level.material.FlowingFluid)
                                    io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids
                                            .REDGLOW_SUSPENSION.source.get(),
                            new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

    /** 本源镶晶炼药锅：可存放任意流体，内部液面按原版炼药锅三档渲染。 */
    public static final RegistryObject<Block> REDGLOW_SUSPENSION_CAULDRON =
            BLOCKS.register("redglow_suspension_cauldron",
                    () -> new io.github.andrewnovkerllos.thekerllos.block.SourceCrystalCauldronBlock(
                            BlockBehaviour.Properties.copy(Blocks.CAULDRON)));

    public static final RegistryObject<Item> REDGLOW_SUSPENSION_CAULDRON_ITEM =
            ITEMS.register("redglow_suspension_cauldron",
                    () -> new BlockItem(REDGLOW_SUSPENSION_CAULDRON.get(), new Item.Properties()));

    public static final RegistryObject<Block> REDGLOW_CRYSTAL_BLOCK = BLOCKS.register("redglow_crystal_block",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.AMETHYST_BLOCK).requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> REDGLOW_CRYSTAL_BLOCK_ITEM = ITEMS.register("redglow_crystal_block",
            () -> new BlockItem(REDGLOW_CRYSTAL_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity>>
            REDGLOW_SUSPENSION_CAULDRON_BE = BLOCK_ENTITY_TYPES.register("redglow_suspension_cauldron",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity::new,
                    REDGLOW_SUSPENSION_CAULDRON.get()).build(null));

    /** Smooth stone source enrichment basin: facing, waterloggable, holds one item on its shelf. */
    public static final RegistryObject<Block> SOURCE_ENRICHMENT_BASIN =
            BLOCKS.register("smoothstone_source_enrichment_basin",
                    () -> new SourceEnrichmentBasinBlock(BlockBehaviour.Properties.copy(Blocks.SMOOTH_STONE)
                            .requiresCorrectToolForDrops()
                            .noOcclusion(), io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute.MANA1));

    public static final RegistryObject<Item> SOURCE_ENRICHMENT_BASIN_ITEM =
            ITEMS.register("smoothstone_source_enrichment_basin",
                    () -> new BlockItem(SOURCE_ENRICHMENT_BASIN.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<SourceEnrichmentBasinBlockEntity>>
            SOURCE_ENRICHMENT_BASIN_BE = BLOCK_ENTITY_TYPES.register("smoothstone_source_enrichment_basin",
            () -> BlockEntityType.Builder.of(SourceEnrichmentBasinBlockEntity::new,
                    SOURCE_ENRICHMENT_BASIN.get()).build(null));

    /** Void mana tank: void mana only, 1000 mB, fluid rendered inside the glass. */
    public static final RegistryObject<Block> VOID_MANA_TANK = BLOCKS.register("void_mana_tank",
            () -> new io.github.andrewnovkerllos.thekerllos.block.VoidManaTankBlock(
                    BlockBehaviour.Properties.copy(Blocks.SMOOTH_STONE)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()));

    public static final RegistryObject<Item> VOID_MANA_TANK_ITEM = ITEMS.register("void_mana_tank",
            () -> new io.github.andrewnovkerllos.thekerllos.item.VoidManaTankItem(
                    VOID_MANA_TANK.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity>>
            VOID_MANA_TANK_BE = BLOCK_ENTITY_TYPES.register("void_mana_tank",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity::new,
                    VOID_MANA_TANK.get()).build(null));

    /** Void sacrifice altar: holds one offering; nearby deaths feed void mana into tanks. */
    public static final RegistryObject<Block> VOID_SACRIFICE_ALTAR = BLOCKS.register("void_sacrifice_altar",
            () -> new io.github.andrewnovkerllos.thekerllos.block.VoidSacrificeAltarBlock(
                    BlockBehaviour.Properties.copy(Blocks.SMOOTH_STONE)
                            // 硬度与爆炸抗性对标原版铁砧（5.0 / 1200.0），挖掘时长一致。
                            .strength(5.0F, 1200.0F)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()));

    public static final RegistryObject<Item> VOID_SACRIFICE_ALTAR_ITEM = ITEMS.register("void_sacrifice_altar",
            () -> new BlockItem(VOID_SACRIFICE_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity>>
            VOID_SACRIFICE_ALTAR_BE = BLOCK_ENTITY_TYPES.register("void_sacrifice_altar",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity::new,
                    VOID_SACRIFICE_ALTAR.get()).build(null));

    public static final RegistryObject<Block> REDGLOW_CRYSTAL_GRINDSTONE = BLOCKS.register(
            "redglow_crystal_grindstone",
            () -> {
                final BlockBehaviour.Properties props = BlockBehaviour.Properties.copy(Blocks.GRINDSTONE)
                        .noOcclusion().lightLevel(state -> 7);
                return net.minecraftforge.fml.ModList.get().isLoaded("ldlib2")
                        ? io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneGuiBridge.createBlock(props)
                        : new io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneBlock(props);
            });
    public static final RegistryObject<Item> REDGLOW_CRYSTAL_GRINDSTONE_ITEM = ITEMS.register(
            "redglow_crystal_grindstone",
            () -> new BlockItem(REDGLOW_CRYSTAL_GRINDSTONE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneBlock.GrindstoneEntity>>
            REDGLOW_CRYSTAL_GRINDSTONE_BE = BLOCK_ENTITY_TYPES.register("redglow_crystal_grindstone",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneBlock.GrindstoneEntity::new,
                    REDGLOW_CRYSTAL_GRINDSTONE.get()).build(null));

    public static final RegistryObject<Block> THREE_PHASE_ETCHING_TABLE = etchingTable("three_phase_etching_table");
    public static final RegistryObject<Block> FOUR_PHASE_ETCHING_TABLE = etchingTable("four_phase_etching_table");
    public static final RegistryObject<BlockEntityType<EtchingTableBlock.TableEntity>> ETCHING_TABLE_BE =
            BLOCK_ENTITY_TYPES.register("etching_table", () -> BlockEntityType.Builder.of(
                    EtchingTableBlock.TableEntity::new, THREE_PHASE_ETCHING_TABLE.get(),
                    FOUR_PHASE_ETCHING_TABLE.get()).build(null));

    private static RegistryObject<Block> etchingTable(String id) {
        final BlockBehaviour.Properties properties = BlockBehaviour.Properties.copy(Blocks.ENCHANTING_TABLE)
                .noOcclusion().lightLevel(state -> 8);
        RegistryObject<Block> block = BLOCKS.register(id, () -> net.minecraftforge.fml.ModList.get().isLoaded("ldlib2")
                ? io.github.andrewnovkerllos.thekerllos.block.EtchingTableGuiBridge.createBlock(properties)
                : new EtchingTableBlock(properties));
        ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    /** Void ritual pedestal: holds a single hovering item above its top cap. */
    public static final RegistryObject<Block> VOID_RITUAL_PEDESTAL = BLOCKS.register("void_ritual_pedestal",
            () -> new io.github.andrewnovkerllos.thekerllos.block.VoidRitualPedestalBlock(
                    BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)
                            .noOcclusion()));

    public static final RegistryObject<Item> VOID_RITUAL_PEDESTAL_ITEM = ITEMS.register("void_ritual_pedestal",
            () -> new BlockItem(VOID_RITUAL_PEDESTAL.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity>>
            VOID_RITUAL_PEDESTAL_BE = BLOCK_ENTITY_TYPES.register("void_ritual_pedestal",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity::new,
                    VOID_RITUAL_PEDESTAL.get()).build(null));

    /** 本源仪式基座：单台可独立展示物品，亦为 11×9×11 本源仪式阵 16 座必选基座（十字 12 座只读映射至界面）。 */
    public static final RegistryObject<Block> SOURCE_RITUAL_PEDESTAL = BLOCKS.register("source_ritual_pedestal",
            () -> new io.github.andrewnovkerllos.thekerllos.block.VoidRitualPedestalBlock(
                    BlockBehaviour.Properties.copy(Blocks.POLISHED_DIORITE)
                            .noOcclusion()));

    public static final RegistryObject<Item> SOURCE_RITUAL_PEDESTAL_ITEM = ITEMS.register("source_ritual_pedestal",
            () -> new BlockItem(SOURCE_RITUAL_PEDESTAL.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity>>
            SOURCE_RITUAL_PEDESTAL_BE = BLOCK_ENTITY_TYPES.register("source_ritual_pedestal",
            () -> BlockEntityType.Builder.of(
                    io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity::new,
                    SOURCE_RITUAL_PEDESTAL.get()).build(null));

    /** Void obsidian building block series: full block, stairs, slab, and wall with standard vanilla shapes. */
    public static final RegistryObject<Block> VOID_OBSIDIAN = BLOCKS.register("void_obsidian",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_ITEM = ITEMS.register("void_obsidian",
            () -> new BlockItem(VOID_OBSIDIAN.get(), new Item.Properties()));

    public static final RegistryObject<Block> POLISHED_VOID_OBSIDIAN = BLOCKS.register("polished_void_obsidian",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> POLISHED_VOID_OBSIDIAN_ITEM = ITEMS.register("polished_void_obsidian",
            () -> new BlockItem(POLISHED_VOID_OBSIDIAN.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_STAIRS = BLOCKS.register("void_obsidian_stairs",
            () -> new StairBlock(() -> VOID_OBSIDIAN.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_STAIRS_ITEM = ITEMS.register("void_obsidian_stairs",
            () -> new BlockItem(VOID_OBSIDIAN_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_SLAB = BLOCKS.register("void_obsidian_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_SLAB_ITEM = ITEMS.register("void_obsidian_slab",
            () -> new BlockItem(VOID_OBSIDIAN_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_WALL = BLOCKS.register("void_obsidian_wall",
            () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_WALL_ITEM = ITEMS.register("void_obsidian_wall",
            () -> new BlockItem(VOID_OBSIDIAN_WALL.get(), new Item.Properties()));

    /** 虚无黑曜石砖及其衍生建筑方块（楼梯、台阶、墙）：沿用黑曜石硬度、抗爆与钻石镐采集条件。 */
    public static final RegistryObject<Block> VOID_OBSIDIAN_BRICKS = BLOCKS.register("void_obsidian_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_BRICKS_ITEM = ITEMS.register("void_obsidian_bricks",
            () -> new BlockItem(VOID_OBSIDIAN_BRICKS.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_BRICK_STAIRS = BLOCKS.register("void_obsidian_brick_stairs",
            () -> new StairBlock(() -> VOID_OBSIDIAN_BRICKS.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_BRICK_STAIRS_ITEM = ITEMS.register("void_obsidian_brick_stairs",
            () -> new BlockItem(VOID_OBSIDIAN_BRICK_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_BRICK_SLAB = BLOCKS.register("void_obsidian_brick_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_BRICK_SLAB_ITEM = ITEMS.register("void_obsidian_brick_slab",
            () -> new BlockItem(VOID_OBSIDIAN_BRICK_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> VOID_OBSIDIAN_BRICK_WALL = BLOCKS.register("void_obsidian_brick_wall",
            () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.OBSIDIAN)));

    public static final RegistryObject<Item> VOID_OBSIDIAN_BRICK_WALL_ITEM = ITEMS.register("void_obsidian_brick_wall",
            () -> new BlockItem(VOID_OBSIDIAN_BRICK_WALL.get(), new Item.Properties()));

    /** Void sand: behaves like vanilla sand, with a top-face core toggle powered by a void reaction core. */
    public static final RegistryObject<Block> VOID_SAND = BLOCKS.register("void_sand",
            () -> new io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock(
                    BlockBehaviour.Properties.copy(Blocks.SAND)));

    public static final RegistryObject<Item> VOID_SAND_ITEM = ITEMS.register("void_sand",
            () -> new io.github.andrewnovkerllos.thekerllos.item.VoidSandBlockItem(
                    VOID_SAND.get(), new Item.Properties()));

    /** 本源原木：支持斧头去皮为去皮本源原木，模型内自带 cutout 与自发光本源结晶层；可燃性与原版橡木一致。 */
    public static final RegistryObject<Block> STRIPPED_SOURCE_LOG = BLOCKS.register("stripped_source_log",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.STRIPPED_OAK_LOG)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 5;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> STRIPPED_SOURCE_LOG_ITEM = ITEMS.register("stripped_source_log",
            () -> sourceLogFuelItem(STRIPPED_SOURCE_LOG.get()));

    public static final RegistryObject<Block> STRIPPED_SOURCE_WOOD = BLOCKS.register("stripped_source_wood",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.STRIPPED_OAK_WOOD)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 5;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> STRIPPED_SOURCE_WOOD_ITEM = ITEMS.register("stripped_source_wood",
            () -> sourceLogFuelItem(STRIPPED_SOURCE_WOOD.get()));

    public static final RegistryObject<Block> SOURCE_LOG = BLOCKS.register("source_log",
            () -> new io.github.andrewnovkerllos.thekerllos.block.StrippablePillarBlock(
                    BlockBehaviour.Properties.copy(Blocks.OAK_LOG), STRIPPED_SOURCE_LOG));

    public static final RegistryObject<Item> SOURCE_LOG_ITEM = ITEMS.register("source_log",
            () -> sourceLogFuelItem(SOURCE_LOG.get()));

    public static final RegistryObject<Block> SOURCE_WOOD = BLOCKS.register("source_wood",
            () -> new io.github.andrewnovkerllos.thekerllos.block.StrippablePillarBlock(
                    BlockBehaviour.Properties.copy(Blocks.OAK_WOOD), STRIPPED_SOURCE_WOOD));

    public static final RegistryObject<Item> SOURCE_WOOD_ITEM = ITEMS.register("source_wood",
            () -> sourceLogFuelItem(SOURCE_WOOD.get()));

    /**
     * 本源原木/本源木物品移出 {@code #minecraft:logs_that_burn} 以免熔炉烧炼被原版木炭配方抢占，
     * 同时显式保留 300 刻（对齐原版橡木原木）熔炉燃料时长。
     */
    private static BlockItem sourceLogFuelItem(final Block block) {
        return new BlockItem(block, new Item.Properties()) {
            @Override
            public int getBurnTime(final ItemStack stack,
                                   @org.jetbrains.annotations.Nullable final net.minecraft.world.item.crafting.RecipeType<?> recipeType) {
                return 300;
            }
        };
    }

    /** 本源木质建筑套件：木板、楼梯、台阶、栅栏、栅栏门、压力板、按钮（不含门与活板门），可燃性对齐原版橡木。 */
    public static final RegistryObject<Block> SOURCE_PLANKS = BLOCKS.register("source_planks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 20;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> SOURCE_PLANKS_ITEM = ITEMS.register("source_planks",
            () -> new BlockItem(SOURCE_PLANKS.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_STAIRS = BLOCKS.register("source_stairs",
            () -> new StairBlock(() -> SOURCE_PLANKS.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(Blocks.OAK_STAIRS)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 20;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> SOURCE_STAIRS_ITEM = ITEMS.register("source_stairs",
            () -> new BlockItem(SOURCE_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_SLAB = BLOCKS.register("source_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.OAK_SLAB)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 20;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> SOURCE_SLAB_ITEM = ITEMS.register("source_slab",
            () -> new BlockItem(SOURCE_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_FENCE = BLOCKS.register("source_fence",
            () -> new FenceBlock(BlockBehaviour.Properties.copy(Blocks.OAK_FENCE)) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 20;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> SOURCE_FENCE_ITEM = ITEMS.register("source_fence",
            () -> new BlockItem(SOURCE_FENCE.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_FENCE_GATE = BLOCKS.register("source_fence_gate",
            () -> new FenceGateBlock(BlockBehaviour.Properties.copy(Blocks.OAK_FENCE_GATE), WoodType.OAK) {
                @Override
                public int getFlammability(final net.minecraft.world.level.block.state.BlockState state,
                                           final net.minecraft.world.level.BlockGetter level,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.core.Direction direction) {
                    return 20;
                }

                @Override
                public int getFireSpreadSpeed(final net.minecraft.world.level.block.state.BlockState state,
                                              final net.minecraft.world.level.BlockGetter level,
                                              final net.minecraft.core.BlockPos pos,
                                              final net.minecraft.core.Direction direction) {
                    return 5;
                }
            });

    public static final RegistryObject<Item> SOURCE_FENCE_GATE_ITEM = ITEMS.register("source_fence_gate",
            () -> new BlockItem(SOURCE_FENCE_GATE.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_PRESSURE_PLATE = BLOCKS.register("source_pressure_plate",
            () -> new PressurePlateBlock(PressurePlateBlock.Sensitivity.EVERYTHING,
                    BlockBehaviour.Properties.copy(Blocks.OAK_PRESSURE_PLATE), BlockSetType.OAK));

    public static final RegistryObject<Item> SOURCE_PRESSURE_PLATE_ITEM = ITEMS.register("source_pressure_plate",
            () -> new BlockItem(SOURCE_PRESSURE_PLATE.get(), new Item.Properties()));

    public static final RegistryObject<Block> SOURCE_BUTTON = BLOCKS.register("source_button",
            () -> new ButtonBlock(BlockBehaviour.Properties.copy(Blocks.OAK_BUTTON), BlockSetType.OAK, 30, true));

    public static final RegistryObject<Item> SOURCE_BUTTON_ITEM = ITEMS.register("source_button",
            () -> new BlockItem(SOURCE_BUTTON.get(), new Item.Properties()));

    /** 本源树叶：继承原版 LeavesBlock，扩展树冠连通支撑距离，模型内自带 cutout_mipped 与整体自发光效果。 */
    public static final RegistryObject<Block> SOURCE_LEAVES = BLOCKS.register("source_leaves",
            () -> new io.github.andrewnovkerllos.thekerllos.block.SourceLeavesBlock(
                    BlockBehaviour.Properties.copy(Blocks.OAK_LEAVES)));

    public static final RegistryObject<Block> HANGING_SOURCE_FRUIT = BLOCKS.register("hanging_source_fruit",
            io.github.andrewnovkerllos.thekerllos.block.SourceFruitBlock::new);
    public static final RegistryObject<Item> SOURCE_FRUIT = ITEMS.register("source_fruit",
            io.github.andrewnovkerllos.thekerllos.item.SourceFruitItem::new);
    public static final RegistryObject<Item> SOURCE_FRUIT_JUICE = ITEMS.register("source_fruit_juice",
            io.github.andrewnovkerllos.thekerllos.item.SourceFruitJuiceItem::new);

    public static final RegistryObject<Item> SOURCE_LEAVES_ITEM = ITEMS.register("source_leaves",
            () -> new BlockItem(SOURCE_LEAVES.get(), new Item.Properties()));

    /** 本源树苗：使用 SourceTreeGrower 驱动 thekerllos:source_tree 特征生长。 */
    public static final RegistryObject<Block> SOURCE_SAPLING = BLOCKS.register("source_sapling",
            () -> new SaplingBlock(new io.github.andrewnovkerllos.thekerllos.worldgen.SourceTreeGrower(),
                    BlockBehaviour.Properties.copy(Blocks.OAK_SAPLING)));

    public static final RegistryObject<Item> SOURCE_SAPLING_ITEM = ITEMS.register("source_sapling",
            () -> new BlockItem(SOURCE_SAPLING.get(), new Item.Properties()));

    /** 本源镶晶石砖及其衍生建筑方块（楼梯、台阶、墙）：沿用原版苔石砖硬度、抗爆与镐掘条件。 */
    public static final RegistryObject<Block> SOURCE_CRYSTAL_STONE_BRICKS =
            BLOCKS.register("source_crystal_stone_bricks",
                    () -> new Block(BlockBehaviour.Properties.copy(Blocks.MOSSY_STONE_BRICKS)));

    public static final RegistryObject<Item> SOURCE_CRYSTAL_STONE_BRICKS_ITEM =
            ITEMS.register("source_crystal_stone_bricks",
                    () -> new SourceBuildingItem(SOURCE_CRYSTAL_STONE_BRICKS.get()));

    public static final RegistryObject<Block> SOURCE_CRYSTAL_STONE_BRICK_STAIRS =
            BLOCKS.register("source_crystal_stone_brick_stairs",
                    () -> new StairBlock(() -> SOURCE_CRYSTAL_STONE_BRICKS.get().defaultBlockState(),
                            BlockBehaviour.Properties.copy(Blocks.MOSSY_STONE_BRICKS)));

    public static final RegistryObject<Item> SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM =
            ITEMS.register("source_crystal_stone_brick_stairs",
                    () -> new SourceBuildingItem(SOURCE_CRYSTAL_STONE_BRICK_STAIRS.get()));

    public static final RegistryObject<Block> SOURCE_CRYSTAL_STONE_BRICK_SLAB =
            BLOCKS.register("source_crystal_stone_brick_slab",
                    () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.MOSSY_STONE_BRICKS)));

    public static final RegistryObject<Item> SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM =
            ITEMS.register("source_crystal_stone_brick_slab",
                    () -> new SourceBuildingItem(SOURCE_CRYSTAL_STONE_BRICK_SLAB.get()));

    public static final RegistryObject<Block> SOURCE_CRYSTAL_STONE_BRICK_WALL =
            BLOCKS.register("source_crystal_stone_brick_wall",
                    () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.MOSSY_STONE_BRICKS)));

    public static final RegistryObject<Item> SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM =
            ITEMS.register("source_crystal_stone_brick_wall",
                    () -> new SourceBuildingItem(SOURCE_CRYSTAL_STONE_BRICK_WALL.get()));

    public static final RegistryObject<Block> SOURCE_CHISELED_STONE_BRICKS =
            BLOCKS.register("source_chiseled_stone_bricks",
                    () -> new Block(BlockBehaviour.Properties.copy(Blocks.CHISELED_STONE_BRICKS)));

    public static final RegistryObject<Item> SOURCE_CHISELED_STONE_BRICKS_ITEM =
            ITEMS.register("source_chiseled_stone_bricks",
                    () -> new SourceBuildingItem(SOURCE_CHISELED_STONE_BRICKS.get()));

    /** 本源石英柱：沿用原版石英柱三轴旋转与镐掘属性。 */
    public static final RegistryObject<Block> SOURCE_QUARTZ_PILLAR =
            BLOCKS.register("source_quartz_pillar",
                    () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.QUARTZ_PILLAR)));

    public static final RegistryObject<Item> SOURCE_QUARTZ_PILLAR_ITEM =
            ITEMS.register("source_quartz_pillar",
                    () -> new SourceBuildingItem(SOURCE_QUARTZ_PILLAR.get()));

    /**
     * Render-only item giving the ice bolt projectile its in-flight texture.
     * It is not obtainable and never appears in any creative tab.
     */
    public static final RegistryObject<Item> ICE_BOLT = ITEMS.register("ice_bolt",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<EntityType<DayNightSlash>> DAY_NIGHT_SLASH = ENTITIES.register("day_night_slash",
            () -> EntityType.Builder.<DayNightSlash>of(DayNightSlash::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F).clientTrackingRange(6).updateInterval(1).noSave().build("day_night_slash"));
    public static final RegistryObject<EntityType<FateArrow>> FATE_ARROW = ENTITIES.register("fate_arrow",
            () -> EntityType.Builder.<FateArrow>of(FateArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(6).updateInterval(1).noSave().build("fate_arrow"));
    public static final RegistryObject<EntityType<WindField>> WIND_FIELD = ENTITIES.register("wind_field",
            () -> EntityType.Builder.<WindField>of(WindField::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(6).updateInterval(1).build("wind_field"));
    public static final RegistryObject<EntityType<TidalWave>> TIDAL_WAVE = ENTITIES.register("tidal_wave",
            () -> EntityType.Builder.<TidalWave>of(TidalWave::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(6).updateInterval(1).noSave().build("tidal_wave"));
    public static final RegistryObject<EntityType<ThrownTidalOath>> THROWN_TIDAL_OATH = ENTITIES.register("thrown_tidal_oath",
            () -> EntityType.Builder.<ThrownTidalOath>of(ThrownTidalOath::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(1).build("thrown_tidal_oath"));

    /** Ice bolt projectile entity. */
    public static final RegistryObject<EntityType<IceBolt>> ICE_BOLT_ENTITY = ENTITIES.register("ice_bolt",
            () -> EntityType.Builder.<IceBolt>of(IceBolt::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("ice_bolt"));

    /** Void mana burst: Botania-style physicalized mana transfer pulse from altar to tank. */
    public static final RegistryObject<EntityType<io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity>>
            VOID_MANA_BURST_ENTITY = ENTITIES.register("void_mana_burst",
            () -> EntityType.Builder.<io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity>of(
                            io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("void_mana_burst"));

    /** Creative tab named "凯尔洛斯"; its icon is the primal badge artwork. */
    public static final RegistryObject<CreativeModeTab> KERLLOS_TAB = CREATIVE_MODE_TABS.register("kerllos",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.thekerllos"))
                    .icon(() -> new ItemStack(PRIMAL_BADGE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(PRIMAL_BADGE.get());
                        output.accept(RitualRecipe.ICE_BLADE.baseResult());
                        output.accept(RitualRecipe.VOID_BLADE.baseResult());
                        output.accept(RitualRecipe.USURPER.baseResult());
                        output.accept(RitualRecipe.REAPER.baseResult());
                        output.accept(RitualRecipe.DAY_NIGHT_CYCLE.baseResult());
                        output.accept(RitualRecipe.TIDAL_OATH.baseResult());
                        output.accept(RitualRecipe.FATE_CROSSBOW.baseResult());
                        output.accept(RitualRecipe.WIND_PERCH_BOW.baseResult());
                        output.accept(GRAVITY_STAFF.get());
                        output.accept(CREATIVE_GRAVITY_STAFF.get());
                        output.accept(HEART_OF_ANCIENT_PLANTS.get());
                        output.accept(ICE_SHARD.get());
                        output.accept(FROST_STEEL_INGOT.get());
                        output.accept(SOUL_FLAME_INGOT.get());
                        output.accept(MOLTEN_GOLD_INGOT.get());
                        output.accept(DIORITE_ALLOY_BLANK.get());
                        output.accept(DIORITE_ALLOY_INGOT.get());
                        output.accept(DissociatorBlockEntity.standardCrystal());
                        output.accept(DissociatorBlockEntity.standardCore());
                        output.accept(DISSOCIATOR_ITEM.get());
                        output.accept(CONSTRUCTION_TANK_ITEM.get());
                        output.accept(CONSTRUCTION_CELL.get());
                        output.accept(ConstructionTankBlock.chargedCell());
                        output.accept(DIORITE_ALLOY_BLOCK_ITEM.get());
                        output.accept(CONSTRUCT_PORT_ITEM.get());
                        output.accept(CONSTRUCT_ALLOY_BRICKS_ITEM.get());
                        output.accept(CONSTRUCT_ALLOY_BRICK_STAIRS_ITEM.get());
                        output.accept(CONSTRUCT_ALLOY_BRICK_SLAB_ITEM.get());
                        output.accept(CONSTRUCT_ALLOY_BRICK_WALL_ITEM.get());
                        output.accept(CHISELED_CONSTRUCT_ALLOY_BRICKS_ITEM.get());
                        output.accept(CONSTRUCT_ALLOY_PILLAR_ITEM.get());
                        output.accept(CONSTRUCT_ASSEMBLY_TABLE_ITEM.get());
                        output.accept(CONSTRUCT_ASSEMBLY_PLATFORM_ITEM.get());
                        output.accept(CONSTRUCT_PEDESTAL_ITEM.get());
                        output.accept(CONSTRUCT_ASSEMBLY_CORE_ITEM.get());
                        output.accept(RitualRecipe.VITALITY_INGOT.baseResult());
                        output.accept(FROST_CRYSTAL_INGOT.get());
                        output.accept(SourceGildedIngotItem.sample(SOURCE_GILDED_INGOT.get()));
                        output.accept(SourceGildedIngotItem.sample(CONFLUENCE_INGOT.get()));
                        output.accept(MYSTIC_LEAF.get());
                        output.accept(BRAVE_FRUIT.get());
                        output.accept(BRAVE_FRUIT_SLICE.get());
                        output.accept(FRUIT_CRUMB.get());
                        output.accept(CRUMB_PIE.get());
                        output.accept(CRUMB_PIE_SLICE.get());
                        output.accept(REDGLOW_MIXED_DUST.get());
                        output.accept(SourceEnrichmentBasinBlockEntity.createChargedDust());
                        output.accept(SOURCE_ENRICHMENT_BASIN_ITEM.get());
                        output.accept(SOURCE_MANA_LENS.get());
                        output.accept(VOID_REACTION_CORE.get());
                        output.accept(BOTTLED_LIGHTNING.get());
                        output.accept(VOID_MANA_TANK_ITEM.get());
                        output.accept(VOID_SACRIFICE_ALTAR_ITEM.get());
                        output.accept(VOID_RITUAL_PEDESTAL_ITEM.get());
                        output.accept(THREE_PHASE_ETCHING_TABLE.get());
                        output.accept(FOUR_PHASE_ETCHING_TABLE.get());
                        output.accept(ETCHING_PEDESTAL_ITEM.get());
                        output.accept(RitualRecipe.REDGLOW_CRYSTAL_GRINDSTONE.baseResult());
                        output.accept(SOURCE_RITUAL_PEDESTAL_ITEM.get());
                        output.accept(VOID_OBSIDIAN_ITEM.get());
                        output.accept(POLISHED_VOID_OBSIDIAN_ITEM.get());
                        output.accept(VOID_OBSIDIAN_STAIRS_ITEM.get());
                        output.accept(VOID_OBSIDIAN_SLAB_ITEM.get());
                        output.accept(VOID_OBSIDIAN_WALL_ITEM.get());
                        output.accept(VOID_OBSIDIAN_BRICKS_ITEM.get());
                        output.accept(VOID_OBSIDIAN_BRICK_STAIRS_ITEM.get());
                        output.accept(VOID_OBSIDIAN_BRICK_SLAB_ITEM.get());
                        output.accept(VOID_OBSIDIAN_BRICK_WALL_ITEM.get());
                        output.accept(VOID_SAND_ITEM.get());
                        output.accept(SOURCE_LOG_ITEM.get());
                        output.accept(SOURCE_WOOD_ITEM.get());
                        output.accept(STRIPPED_SOURCE_LOG_ITEM.get());
                        output.accept(STRIPPED_SOURCE_WOOD_ITEM.get());
                        output.accept(SOURCE_PLANKS_ITEM.get());
                        output.accept(SOURCE_STAIRS_ITEM.get());
                        output.accept(SOURCE_SLAB_ITEM.get());
                        output.accept(SOURCE_FENCE_ITEM.get());
                        output.accept(SOURCE_FENCE_GATE_ITEM.get());
                        output.accept(SOURCE_PRESSURE_PLATE_ITEM.get());
                        output.accept(SOURCE_BUTTON_ITEM.get());
                        output.accept(SOURCE_LEAVES_ITEM.get());
                        output.accept(SOURCE_SAPLING_ITEM.get());
                        output.accept(SOURCE_FRUIT.get());
                        output.accept(SOURCE_FRUIT_JUICE.get());
                        output.accept(SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get());
                        output.accept(SOURCE_CRYSTAL_STONE_BRICK_STAIRS_ITEM.get());
                        output.accept(SOURCE_CRYSTAL_STONE_BRICK_SLAB_ITEM.get());
                        output.accept(SOURCE_CRYSTAL_STONE_BRICK_WALL_ITEM.get());
                        output.accept(SOURCE_CHISELED_STONE_BRICKS_ITEM.get());
                        output.accept(SOURCE_QUARTZ_PILLAR_ITEM.get());
                        output.accept(SOURCE_CRYSTAL.get());
                        output.accept(DISORDER_CRYSTAL.get());
                        output.accept(RitualRecipe.DISORDER_STAR.baseResult());
                        output.accept(DISORDER_PEARL.get());
                        output.accept(io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock.sampleItem());
                        var tidalCrystal = SourceEnrichmentBasinBlockEntity.createTidalCrystal();
                        output.accept(tidalCrystal.isEmpty() ? new ItemStack(TIDAL_CRYSTAL.get()) : tidalCrystal);
                        output.accept(ABYSSAL_PEARL.get());
                        output.accept(VOID_SOUL_CRYSTAL.get());
                        output.accept(ISOMERIC_HONEYCOMB.get());
                        output.accept(REDGLOW_SUSPENSION_BUCKET.get());
                        output.accept(REDGLOW_SUSPENSION_CAULDRON_ITEM.get());
                        output.accept(REDGLOW_CRYSTAL_BLOCK_ITEM.get());
                        io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry.appendToCreativeTab(output);
                    })
                    .build());

    public TheKerllos() {
        final IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        DomainNetwork.register();
        TheKerllosConfig.register();
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == Dist.CLIENT) {
            // Kept in a client-only class so the dedicated server never resolves Screen.
            io.github.andrewnovkerllos.thekerllos.client.ClientConfigScreens.register();
        }
        modEventBus.addListener(this::commonSetup);

        ITEMS.register(modEventBus);
        MENUS.register(modEventBus);
        ENTITIES.register(modEventBus);
        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        PARTICLES.register(modEventBus);
        VoidEffects.EFFECTS.register(modEventBus);
        CrumbEffects.EFFECTS.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
        LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
        TRUNK_PLACER_TYPES.register(modEventBus);
        FOLIAGE_PLACER_TYPES.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids.register(modEventBus);
        // 虚无仪式台：方块/物品/方块实体无条件注册（标签与战利品表引用它们，条件注册
        // 会让无 ldlib2 的环境每次加载刷缺失引用错误）；LDLib2 类型只出现在 DemoGuiBridge，
        // 未装 ldlib2 时右键不打开 GUI 且桥接类永不加载。
        io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry.register(modEventBus);
        io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry.register(modEventBus);
    }

    /** Game-bus hooks that only exist on the logical server. */
    @Mod.EventBusSubscriber(modid = MODID)
    public static final class ServerEvents {
        private ServerEvents() {
        }

        @SubscribeEvent
        public static void onMissingMappings(final net.minecraftforge.registries.MissingMappingsEvent event) {
            for (var mapping : event.getMappings(Registries.BLOCK, MODID)) {
                switch (mapping.getKey().getPath()) {
                    case "winged_pigmee_fumo", "flying_pigmee_fumo" ->
                            mapping.remap(io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry.PIGMEE_FUMO.get());
                    case "source_reforging_table", "void_reforging_table", "construct_reforging_table" ->
                            mapping.remap(THREE_PHASE_ETCHING_TABLE.get());
                    case "four_phase_reforging_table" ->
                            mapping.remap(FOUR_PHASE_ETCHING_TABLE.get());
                    default -> { }
                }
            }
            for (var mapping : event.getMappings(Registries.ITEM, MODID)) {
                switch (mapping.getKey().getPath()) {
                    case "winged_pigmee_fumo", "flying_pigmee_fumo" ->
                            mapping.remap(io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry.PIGMEE_FUMO_ITEM.get());
                    case "multiblock_debug_tool", "wooden_pigmee_wings", "mana_deducter" -> mapping.ignore();
                    case "crumb_pie" -> mapping.remap(CRUMB_PIE.get());
                    case "crumb_pie_slice" -> mapping.remap(CRUMB_PIE_SLICE.get());
                    case "source_reforging_table", "void_reforging_table", "construct_reforging_table" ->
                            mapping.remap(THREE_PHASE_ETCHING_TABLE.get().asItem());
                    case "four_phase_reforging_table" ->
                            mapping.remap(FOUR_PHASE_ETCHING_TABLE.get().asItem());
                    default -> { }
                }
            }
            for (var mapping : event.getMappings(Registries.BLOCK_ENTITY_TYPE, MODID)) {
                if ("reforging_table".equals(mapping.getKey().getPath())) {
                    mapping.remap(ETCHING_TABLE_BE.get());
                }
            }
        }

        @SubscribeEvent
        public static void onRegisterCommands(final net.minecraftforge.event.RegisterCommandsEvent event) {
            io.github.andrewnovkerllos.thekerllos.command.ManaCommand.register(event.getDispatcher());
        }

        @SubscribeEvent
        public static void onLogin(final net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                // 旧版异常退出可能遗留猪咪授予的临时飞行权限。仅清理带原标记的存档。
                final String legacyFlight = "thekerllos_pigmee_flight";
                if (player.getPersistentData().getBoolean(legacyFlight)) {
                    player.getPersistentData().remove(legacyFlight);
                    if (!player.isCreative() && !player.isSpectator()) {
                        player.getAbilities().mayfly = false;
                        player.getAbilities().flying = false;
                        player.onUpdateAbilities();
                    }
                }
                PrimalBadgeItem.grantOnFirstLogin(player);
                io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.send(player);
                DisorderPearlRecallManager.onLogin(player);
                TidalOathItem.syncCooldown(player);
                WindPerchBowItem.syncCooldown(player);
                FateCrossbowItem.syncCooldown(player);
                UsurperItem.syncCooldown(player);
            }
        }

        @SubscribeEvent
        public static void onRespawn(final net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.send(player);
                TidalOathItem.syncCooldown(player);
                WindPerchBowItem.syncCooldown(player);
                FateCrossbowItem.syncCooldown(player);
                UsurperItem.syncCooldown(player);
            }
        }

        @SubscribeEvent
        public static void onChangedDimension(
                final net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.send(player);
                TidalOathItem.syncCooldown(player);
                WindPerchBowItem.syncCooldown(player);
                FateCrossbowItem.syncCooldown(player);
                UsurperItem.syncCooldown(player);
            }
        }

        @SubscribeEvent
        public static void onLogout(final net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
            io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.forget(event.getEntity().getUUID());
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                DisorderPearlRecallManager.onLogout(player);
            } else {
                DisorderPearlRecallManager.cancel(event.getEntity().getUUID());
            }
        }

        @SubscribeEvent
        public static void onServerTick(final net.minecraftforge.event.TickEvent.ServerTickEvent event) {
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END) {
                io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.tick(event.getServer());
                DisorderPearlRecallManager.tick(event.getServer());
            }
        }

        @SubscribeEvent
        public static void onServerStopped(final net.minecraftforge.event.server.ServerStoppedEvent event) {
            io.github.andrewnovkerllos.thekerllos.network.ManaSyncService.clear();
            DisorderPearlRecallManager.clear();
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // 对齐原版树叶与树苗（30% 堆肥概率）。
            net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES.put(SOURCE_LEAVES_ITEM.get(), 0.3F);
            net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES.put(SOURCE_SAPLING_ITEM.get(), 0.3F);
        });
        LOGGER.info("The Kerllos common setup complete");
    }

    /** Client-only lifecycle hooks are kept separate from the common mod entry point. */
    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientModEvents {
        @SubscribeEvent
        public static void registerFruitJuiceColor(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
            event.register((stack, layer) -> layer == 0 ? 0x22E2A2 : -1, SOURCE_FRUIT_JUICE.get());
        }

        private ClientModEvents() {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event) {
            event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(
                    ASSEMBLY_MENU.get(), io.github.andrewnovkerllos.thekerllos.client.AssemblyScreen::new));
            event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(
                    DISSOCIATOR_MENU.get(), io.github.andrewnovkerllos.thekerllos.client.DissociatorScreen::new));
            LOGGER.info("The Kerllos client setup complete");
            event.enqueueWork(() -> {
                // Wired here, next to the renderer registration, so smoke does not depend on a separate hook.
                io.github.andrewnovkerllos.thekerllos.client.CurseSmokeParticles.installReceiver();
                io.github.andrewnovkerllos.thekerllos.client.WeaponFlash.installReceiver();
                io.github.andrewnovkerllos.thekerllos.network.DomainNetwork.setUndertowReceiver((readyAt, duration) -> {
                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (player != null) TidalOathItem.setCooldownEnd(player, readyAt, duration);
                });
                io.github.andrewnovkerllos.thekerllos.network.DomainNetwork.setManaReceiver(
                        packet -> {
                            io.github.andrewnovkerllos.thekerllos.client.ClientManaState.update(packet);
                            var player = net.minecraft.client.Minecraft.getInstance().player;
                            if (player != null) DayNightCycleItem.setBalanceUntil(player, packet.balanceUntil());
                        });
                // The tank's glass uses binary alpha; without a cutout layer it renders opaque.
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(VOID_MANA_TANK.get(),
                        net.minecraft.client.renderer.RenderType.cutout());
                // The altar's table cloth has transparent cut-outs.
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(VOID_SACRIFICE_ALTAR.get(),
                        net.minecraft.client.renderer.RenderType.cutout());
                io.github.andrewnovkerllos.thekerllos.network.DomainNetwork.setWindReceiver((readyAt, duration) -> {
                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (player != null) WindPerchBowItem.setCooldownEnd(player, readyAt, duration);
                });
                io.github.andrewnovkerllos.thekerllos.network.DomainNetwork.setFateReceiver((readyAt, duration) -> {
                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (player != null) FateCrossbowItem.setCooldownEnd(player, readyAt, duration);
                });
                io.github.andrewnovkerllos.thekerllos.network.DomainNetwork.setUsurperReceiver(readyAt -> {
                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (player != null) UsurperItem.setCooldownEnd(player, readyAt);
                });
                net.minecraft.client.renderer.item.ItemProperties.register(SOURCE_GILDED_INGOT.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "tempering"),
                        (stack, level, entity, seed) -> SourceGildedIngotItem.modelStage(stack));
                net.minecraft.client.renderer.item.ItemProperties.register(FATE_CROSSBOW.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "stage"), (stack, level, entity, seed) -> {
                            if (FateCrossbowItem.isCharged(stack)) return 1F;
                            if (entity == null || entity.getUseItem() != stack) return 0F;
                            float pull = (float) entity.getTicksUsingItem() / FateCrossbowItem.CHARGE_TICKS;
                            return pull >= 0.85F ? 0.75F : pull >= 0.45F ? 0.5F : 0.25F;
                        });
                net.minecraft.client.renderer.item.ItemProperties.register(WIND_PERCH_BOW.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "pull"),
                        (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                                ? entity.getTicksUsingItem() / 20F : 0F);
                net.minecraft.client.renderer.item.ItemProperties.register(WIND_PERCH_BOW.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "pulling"),
                        (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                                && entity.getUseItem() == stack ? 1F : 0F);
                net.minecraft.client.renderer.item.ItemProperties.register(TIDAL_OATH.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "throwing"),
                        (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                                && entity.getUseItem() == stack ? 1.0F : 0.0F);
                net.minecraft.client.renderer.item.ItemProperties.register(CONSTRUCTION_CELL.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "charge"),
                        (stack, level, entity, seed) -> ConstructionTankBlock.cellLevel(stack));
                net.minecraft.client.renderer.item.ItemProperties.register(GRAVITY_STAFF.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "staff_form"),
                        (stack, level, entity, seed) -> GravityStaffItem.modelForm(stack));
                // Switch the void sand item model to core-top when BlockStateTag.has_core=true (for Jade/JEI icons).
                net.minecraft.client.renderer.item.ItemProperties.register(VOID_SAND_ITEM.get(),
                        new net.minecraft.resources.ResourceLocation(MODID, "has_core"),
                        (stack, level, entity, seed) ->
                                io.github.andrewnovkerllos.thekerllos.item.VoidSandBlockItem.hasEmbeddedCore(stack)
                                        ? 1.0F : 0.0F);
            });
        }

        @SubscribeEvent
        public static void onRegisterParticleProviders(
                final net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
            io.github.andrewnovkerllos.thekerllos.client.VoidEffectParticles.registerParticles(event);
            io.github.andrewnovkerllos.thekerllos.client.CurseSmokeParticles.registerProviders(event);
            io.github.andrewnovkerllos.thekerllos.client.DomainParticles.registerProviders(event);
            io.github.andrewnovkerllos.thekerllos.client.SourceAbsorptionParticles.registerProviders(event);
            event.registerSpriteSet(ASSEMBLY_FIELD.get(),
                    io.github.andrewnovkerllos.thekerllos.client.AssemblyEffects::provider);
            event.registerSpriteSet(VOID_CIRCLE_SPIRAL.get(),
                    team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType.Factory::new);
            event.registerSpriteSet(VOID_RITUAL_ARRAY_SIGIL.get(),
                    team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType.Factory::new);
            event.registerSpriteSet(SOURCE_RITUAL_ARRAY_VORTEX.get(),
                    team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType.Factory::new);
        }

        @SubscribeEvent
        public static void onRegisterRenderers(final net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(LINE_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.LineRenderer::new);
            event.registerBlockEntityRenderer(ASSEMBLY_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.AssemblyRenderer::new);
            event.registerBlockEntityRenderer(DISSOCIATOR_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.DissociatorRenderer::new);
            event.registerEntityRenderer(ICE_BOLT_ENTITY.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(THROWN_DISORDER_PEARL.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(USURPER_ORB_ENTITY.get(), ctx -> new ThrownItemRenderer<>(ctx, 1.3F, true));
            event.registerEntityRenderer(DAY_NIGHT_SLASH.get(),
                    io.github.andrewnovkerllos.thekerllos.client.DayNightSlashRenderer::new);
            event.registerEntityRenderer(FATE_ARROW.get(),
                    io.github.andrewnovkerllos.thekerllos.client.FateArrowRenderer::new);
            event.registerEntityRenderer(WIND_FIELD.get(),
                    io.github.andrewnovkerllos.thekerllos.client.WindFieldRenderer::new);
            event.registerEntityRenderer(SOUL_VORTEX.get(),
                    io.github.andrewnovkerllos.thekerllos.client.SoulVortexRenderer::new);
            event.registerEntityRenderer(TIDAL_WAVE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.TidalWaveRenderer::new);
            event.registerEntityRenderer(THROWN_TIDAL_OATH.get(),
                    io.github.andrewnovkerllos.thekerllos.client.ThrownTidalOathRenderer::new);
            event.registerEntityRenderer(VOID_MANA_BURST_ENTITY.get(), NoopRenderer::new);
            event.registerBlockEntityRenderer(SOURCE_ENRICHMENT_BASIN_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.SourceEnrichmentBasinRenderer::new);
            event.registerBlockEntityRenderer(VOID_MANA_TANK_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidManaTankRenderer::new);
            event.registerBlockEntityRenderer(CONSTRUCTION_TANK_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.ConstructionTankRenderer::new);
            event.registerBlockEntityRenderer(CONSTRUCT_ASSEMBLY_CORE_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.ConstructAssemblyCoreRenderer::new);
            event.registerBlockEntityRenderer(VOID_SACRIFICE_ALTAR_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidSacrificeAltarRenderer::new);
            event.registerBlockEntityRenderer(ETCHING_TABLE_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.EtchingTableRenderer::new);
            event.registerBlockEntityRenderer(VOID_RITUAL_PEDESTAL_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidRitualPedestalRenderer::new);
            event.registerBlockEntityRenderer(SOURCE_RITUAL_PEDESTAL_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidRitualPedestalRenderer::new);
            event.registerBlockEntityRenderer(io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry.SOURCE_BLOCK_ENTITY.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidRitualPedestalRenderer::table);
            event.registerBlockEntityRenderer(io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry.DEMO_BLOCK_ENTITY.get(),
                    io.github.andrewnovkerllos.thekerllos.client.VoidRitualPedestalRenderer::table);
            event.registerBlockEntityRenderer(REDGLOW_SUSPENSION_CAULDRON_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.SourceCrystalCauldronRenderer::new);
            event.registerBlockEntityRenderer(MANA_GATHERING_CRYSTAL_BE.get(),
                    io.github.andrewnovkerllos.thekerllos.client.ManaGatheringCrystalRenderer::new);
        }
    }

    /** Client game-bus hooks: plain events, not the mod setup bus. */
    @Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static final class ClientGameEvents {
        private ClientGameEvents() {
        }

        @SubscribeEvent
        public static void onLoggingIn(final net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
            io.github.andrewnovkerllos.thekerllos.client.ClientManaState.clear();
        }

        @SubscribeEvent
        public static void onLoggingOut(final net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            io.github.andrewnovkerllos.thekerllos.client.ClientManaState.clear();
        }
    }
}
