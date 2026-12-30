// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.pigmee;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 猪咪方块、木棍翅膀与飞天猪咪注册入口。
 * 改编自 Pigmee Craft（从 AE2 Lightning Tech Reborn 拆分，GNU LGPL 3.0）。
 */
public final class PigmeeRegistry {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TheKerllos.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TheKerllos.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, TheKerllos.MODID);

    public static final RegistryObject<PigmeeFumoBlock> PIGMEE_FUMO =
            BLOCKS.register("pigmee_fumo", PigmeeFumoBlock::new);
    public static final RegistryObject<PigmeeFumoBlock> WINGED_PIGMEE_FUMO =
            BLOCKS.register("winged_pigmee_fumo", PigmeeFumoBlock::new);
    public static final RegistryObject<PigmeeFumoBlock> FLYING_PIGMEE_FUMO =
            BLOCKS.register("flying_pigmee_fumo", PigmeeFumoBlock::new);

    public static final RegistryObject<PigmeeFumoBlockItem> PIGMEE_FUMO_ITEM =
            ITEMS.register("pigmee_fumo", () -> new PigmeeFumoBlockItem(
                    PIGMEE_FUMO.get(),
                    new Item.Properties(),
                    "tooltip.thekerllos.pigmee_fumo"));

    public static final RegistryObject<WoodenPigmeeWingsItem> WOODEN_PIGMEE_WINGS =
            ITEMS.register("wooden_pigmee_wings", () -> new WoodenPigmeeWingsItem(new Item.Properties()));

    public static final RegistryObject<PigmeeFumoBlockItem> WINGED_PIGMEE_FUMO_ITEM =
            ITEMS.register("winged_pigmee_fumo", () -> new PigmeeFumoBlockItem(
                    WINGED_PIGMEE_FUMO.get(),
                    new Item.Properties().stacksTo(1),
                    "tooltip.thekerllos.winged_pigmee_fumo"));

    public static final RegistryObject<FlyingPigmeeBlockItem> FLYING_PIGMEE_FUMO_ITEM =
            ITEMS.register("flying_pigmee_fumo", () -> new FlyingPigmeeBlockItem(
                    FLYING_PIGMEE_FUMO.get(),
                    new Item.Properties().rarity(Rarity.EPIC),
                    "tooltip.thekerllos.flying_pigmee_fumo"));

    public static final RegistryObject<BlockEntityType<PigmeeFumoBlockEntity>> PIGMEE_FUMO_BE =
            BLOCK_ENTITY_TYPES.register("pigmee_fumo", () -> BlockEntityType.Builder.of(
                    PigmeeFumoBlockEntity::new,
                    PIGMEE_FUMO.get(),
                    WINGED_PIGMEE_FUMO.get(),
                    FLYING_PIGMEE_FUMO.get()).build(null));

    private PigmeeRegistry() {
    }

    public static void register(final IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
    }

    public static void appendToCreativeTab(final CreativeModeTab.Output output) {
        output.accept(PIGMEE_FUMO_ITEM.get());
        output.accept(WOODEN_PIGMEE_WINGS.get());
        output.accept(WINGED_PIGMEE_FUMO_ITEM.get());
        output.accept(FLYING_PIGMEE_FUMO_ITEM.get());
    }
}
