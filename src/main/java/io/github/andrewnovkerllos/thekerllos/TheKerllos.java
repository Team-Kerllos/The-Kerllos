// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

/** Entry point for The Kerllos. Content registrations will be added as features are developed. */
@Mod(TheKerllos.MODID)
public final class TheKerllos {
    public static final String MODID = "thekerllos";
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Items are registered under the "thekerllos" namespace. */
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    /**
     * Basic sword with no special behaviour. Total attack damage is the iron tier
     * bonus (2) plus the constructor value (4), giving the requested 6 damage.
     */
    public static final RegistryObject<Item> KERLLOS_BLADE = ITEMS.register("kerllos_blade",
            () -> new SwordItem(Tiers.IRON, 4, -2.4f, new Item.Properties()));

    public TheKerllos() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::addCreative);

        ITEMS.register(modEventBus);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("The Kerllos common setup complete");
    }

    /** Shows the blade in the vanilla combat creative tab so it is easy to find in game. */
    private void addCreative(final BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(KERLLOS_BLADE);
        }
    }

    /** Client-only lifecycle hooks are kept separate from the common mod entry point. */
    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientModEvents {
        private ClientModEvents() {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event) {
            LOGGER.info("The Kerllos client setup complete");
        }
    }
}
