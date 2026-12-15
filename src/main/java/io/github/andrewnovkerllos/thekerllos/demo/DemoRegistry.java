// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 两种仪式台内容：方块/物品/方块实体**无条件注册**（标签与战利品表引用它们，条件注册
 * 会让无 ldlib2 的环境每次世界加载刷缺失引用错误）。本包内只有 {@link DemoGuiBridge}
 * 引用 LDLib2 类型，未装 ldlib2 时该桥接类不会被加载。
 */
public final class DemoRegistry {
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TheKerllos.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TheKerllos.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, TheKerllos.MODID);

    private static Block table(final Block material) {
        final BlockBehaviour.Properties properties = BlockBehaviour.Properties.copy(material).noOcclusion();
        return net.minecraftforge.fml.ModList.get().isLoaded("ldlib2")
                ? DemoGuiBridge.createBlock(properties) : new DemoCraftingBlock(properties);
    }

    public static final RegistryObject<Block> DEMO_BLOCK = BLOCKS.register("void_ritual_table",
            () -> table(Blocks.OBSIDIAN));
    public static final RegistryObject<Item> DEMO_ITEM = ITEMS.register("void_ritual_table",
            () -> new BlockItem(DEMO_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<DemoCraftingBlockEntity>> DEMO_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register("void_ritual_table",
                    () -> BlockEntityType.Builder.of(DemoCraftingBlockEntity::new, DEMO_BLOCK.get()).build(null));

    public static final RegistryObject<Block> SOURCE_TABLE = BLOCKS.register("source_ritual_table",
            () -> table(Blocks.POLISHED_DIORITE));
    public static final RegistryObject<Item> SOURCE_ITEM = ITEMS.register("source_ritual_table",
            () -> new BlockItem(SOURCE_TABLE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<DemoCraftingBlockEntity>> SOURCE_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register("source_ritual_table",
                    () -> BlockEntityType.Builder.of(DemoCraftingBlockEntity::new, SOURCE_TABLE.get()).build(null));

    private DemoRegistry() {
    }

    public static void register(final IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
        modBus.addListener(DemoRegistry::addToCreativeTab);
    }

    private static void addToCreativeTab(final BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(TheKerllos.KERLLOS_TAB.getKey())) {
            event.accept(DEMO_ITEM.get());
            event.accept(SOURCE_ITEM.get());
        }
    }
}
