// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.fluid;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.function.Supplier;

/**
 * 四种魔力流体：本源、虚无、衍构、第四态各一套 source/flowing + 流体方块 + 桶。
 * 贴图暂时复用原版水贴图并按主题色染色。
 */
public final class ManaFluids {
    /** 本源 #22E2A2 */
    public static final int SOURCE_COLOR = 0xFF22E2A2;
    /** 虚无 #000080 */
    public static final int VOID_COLOR = 0xFF000080;
    /** 衍构 #E33D3D */
    public static final int CONSTRUCT_COLOR = 0xFFE33D3D;
    /** 第四态 #FFFFFF */
    public static final int FOURTH_COLOR = 0xFFFFFFFF;

    private static final ResourceLocation WATER_STILL = new ResourceLocation("minecraft", "block/water_still");
    private static final ResourceLocation WATER_FLOW = new ResourceLocation("minecraft", "block/water_flow");

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, TheKerllos.MODID);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(ForgeRegistries.FLUIDS, TheKerllos.MODID);
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TheKerllos.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TheKerllos.MODID);

    public static final ManaFluidSet SOURCE = create("mana1", SOURCE_COLOR);
    public static final ManaFluidSet VOID = create("mana2", VOID_COLOR);
    public static final ManaFluidSet CONSTRUCT = create("mana3", CONSTRUCT_COLOR);
    public static final ManaFluidSet FOURTH = create("mana4", FOURTH_COLOR);

    private ManaFluids() {
    }

    public static void register(final IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    /** All four fluid buckets, in display order. */
    public static List<Supplier<Item>> buckets() {
        return List.of(SOURCE.bucket, VOID.bucket, CONSTRUCT.bucket, FOURTH.bucket);
    }

    private static ManaFluidSet create(final String id, final int tint) {
        final ManaFluidSet set = new ManaFluidSet(id,
                FLUID_TYPES.register(id, () -> new ManaFluidType(tint, WATER_STILL, WATER_FLOW)));
        set.source = FLUIDS.register(id, () -> new ForgeFlowingFluid.Source(set.properties()));
        set.flowing = FLUIDS.register("flowing_" + id, () -> new ForgeFlowingFluid.Flowing(set.properties()));
        set.block = BLOCKS.register(id, () -> new LiquidBlock(
                () -> (FlowingFluid) set.source.get(),
                BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));
        set.bucket = ITEMS.register(id + "_bucket", () -> new BucketItem(set.source,
                new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
        return set;
    }

    /** One registered mana fluid: type, both fluid states, liquid block and bucket. */
    public static final class ManaFluidSet {
        public final String id;
        public final RegistryObject<FluidType> type;
        public RegistryObject<Fluid> source;
        public RegistryObject<Fluid> flowing;
        public RegistryObject<LiquidBlock> block;
        public RegistryObject<Item> bucket;

        private ManaFluidSet(final String id, final RegistryObject<FluidType> type) {
            this.id = id;
            this.type = type;
        }

        /** Built lazily: the suppliers are only queried once the registry objects exist. */
        private ForgeFlowingFluid.Properties properties() {
            return new ForgeFlowingFluid.Properties(type, () -> source.get(), () -> flowing.get())
                    .slopeFindDistance(4)
                    .levelDecreasePerBlock(1)
                    .block(() -> block.get())
                    .bucket(() -> bucket.get());
        }
    }
}
