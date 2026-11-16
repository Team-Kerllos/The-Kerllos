// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.fluid;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 四种魔力流体：本源、虚无、衍构、第四态各一套 source/flowing 与流体方块（不含桶）。
 * 每种魔力使用专属动态贴图（textures/block/mana_&lt;属性&gt;_still|flow），无需染色。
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
    /** 专属流体贴图已经按主题色画好，渲染时不再额外染色。 */
    private static final int NO_TINT = 0xFFFFFFFF;

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, TheKerllos.MODID);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(ForgeRegistries.FLUIDS, TheKerllos.MODID);
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, TheKerllos.MODID);

    public static final ManaFluidSet SOURCE = create("mana1", "source", SOURCE_COLOR);
    public static final ManaFluidSet VOID = create("mana2", "void", VOID_COLOR);
    public static final ManaFluidSet CONSTRUCT = create("mana3", "construct", CONSTRUCT_COLOR);
    public static final ManaFluidSet FOURTH = create("mana4", "fourth", FOURTH_COLOR);

    /** 荧红悬浊液（材料流体）：贴图 textures/block/redglow_suspension_still|flow，不参与魔力属性。 */
    public static final int REDGLOW_SUSPENSION_COLOR = 0xFFF2D078;
    public static final ManaFluidSet REDGLOW_SUSPENSION =
            createRaw("redglow_suspension", REDGLOW_SUSPENSION_COLOR,
                    () -> TheKerllos.REDGLOW_SUSPENSION_BUCKET.get());

    private ManaFluids() {
    }

    public static void register(final IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
    }

    /**
     * @param id      注册 id（mana1..mana4）
     * @param texture 贴图名后缀（source/void/construct/fourth），对应 textures/block/mana_&lt;texture&gt;_still|flow
     */
    private static ManaFluidSet create(final String id, final String texture, final int tint) {
        final ResourceLocation still = new ResourceLocation(TheKerllos.MODID, "block/mana_" + texture + "_still");
        final ResourceLocation flowing = new ResourceLocation(TheKerllos.MODID, "block/mana_" + texture + "_flow");
        final ManaFluidSet set = new ManaFluidSet(id, tint,
                FLUID_TYPES.register(id, () -> new ManaFluidType(NO_TINT, still, flowing)));
        set.source = FLUIDS.register(id, () -> new ForgeFlowingFluid.Source(set.properties()));
        set.flowing = FLUIDS.register("flowing_" + id, () -> new ForgeFlowingFluid.Flowing(set.properties()));
        set.block = BLOCKS.register(id, () -> new LiquidBlock(
                () -> (FlowingFluid) set.source.get(),
                BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));
        return set;
    }

    /**
     * 独立流体：贴图直接取 textures/block/&lt;id&gt;_still|flow，不套 mana&lt;n&gt; 命名。
     *
     * @param id     注册 id（如 redglow_suspension）
     * @param color  主题色，供 JEI 等其他 UI 取用（渲染贴图本身已带色）
     * @param bucket 该流体对应的桶物品；null 表示没有桶
     */
    private static ManaFluidSet createRaw(final String id, final int color,
                                          final java.util.function.Supplier<Item> bucket) {
        final ResourceLocation still = new ResourceLocation(TheKerllos.MODID, "block/" + id + "_still");
        final ResourceLocation flowing = new ResourceLocation(TheKerllos.MODID, "block/" + id + "_flow");
        final ManaFluidSet set = new ManaFluidSet(id, color,
                FLUID_TYPES.register(id, () -> new ManaFluidType(NO_TINT, still, flowing)));
        set.bucket = bucket;
        set.source = FLUIDS.register(id, () -> new ForgeFlowingFluid.Source(set.properties()));
        set.flowing = FLUIDS.register("flowing_" + id, () -> new ForgeFlowingFluid.Flowing(set.properties()));
        set.block = BLOCKS.register(id, () -> new LiquidBlock(
                () -> (FlowingFluid) set.source.get(),
                BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));
        return set;
    }

    /** One registered mana fluid: type, both fluid states and the liquid block. */
    public static final class ManaFluidSet {
        public final String id;
        /** 主题色，供 JEI 等其他 UI 取用；渲染贴图本身已带色。 */
        public final int color;
        public final RegistryObject<FluidType> type;
        public RegistryObject<Fluid> source;
        public RegistryObject<Fluid> flowing;
        public RegistryObject<LiquidBlock> block;
        /** 对应的桶物品，可为 null（魔力流体没有桶）。 */
        public java.util.function.Supplier<Item> bucket;

        private ManaFluidSet(final String id, final int color, final RegistryObject<FluidType> type) {
            this.id = id;
            this.color = color;
            this.type = type;
        }

        /** Built lazily: the suppliers are only queried once the registry objects exist. */
        private ForgeFlowingFluid.Properties properties() {
            final ForgeFlowingFluid.Properties props =
                    new ForgeFlowingFluid.Properties(type, () -> source.get(), () -> flowing.get())
                            .slopeFindDistance(4)
                            .levelDecreasePerBlock(1)
                            .block(() -> block.get());
            if (bucket != null) {
                props.bucket(bucket);
            }
            return props;
        }
    }
}
