// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * LDLib2 演示内容：只在实例装有 ldlib2 时由 {@link TheKerllos} 调用注册，
 * 这样没装 LDLib2 的开发端 / 专用服务器不会加载相关类。
 */
public final class DemoRegistry {
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TheKerllos.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TheKerllos.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, TheKerllos.MODID);

    public static final RegistryObject<Block> DEMO_BLOCK = BLOCKS.register("demo_crafting_table",
            () -> new DemoCraftingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.5F)
                    .noOcclusion()));
    public static final RegistryObject<Item> DEMO_ITEM = ITEMS.register("demo_crafting_table",
            () -> new BlockItem(DEMO_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<DemoCraftingBlockEntity>> DEMO_BLOCK_ENTITY =
            BLOCK_ENTITY_TYPES.register("demo_crafting_table",
                    () -> BlockEntityType.Builder.of(DemoCraftingBlockEntity::new, DEMO_BLOCK.get()).build(null));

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
        }
    }
}
