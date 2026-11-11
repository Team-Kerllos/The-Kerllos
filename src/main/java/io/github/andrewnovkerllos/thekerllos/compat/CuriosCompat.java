// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the Kerllos curio slot without compiling against Curios.
 *
 * <p>The mod only declares Curios as an optional dependency, so the API is reached through
 * reflection that is skipped entirely when Curios is absent. Method names were verified against
 * curios-forge 5.14.1: {@code CuriosApi.getCuriosInventory},
 * {@code ICuriosItemHandler.getCurios/setEquippedCurio}, {@code ICurioStacksHandler.getStacks},
 * {@code IDynamicStackHandler.getSlots/getStackInSlot}.</p>
 */
public final class CuriosCompat {
    private static final String SLOT = "kerllos";
    private static final Logger LOGGER = LogUtils.getLogger();

    private static Method getInventory;
    private static Method resolve;
    private static Method getCurios;
    private static Method getStacks;
    private static Method getSlots;
    private static Method getStackInSlot;
    private static Method setEquippedCurio;
    private static boolean failed;

    private CuriosCompat() {
    }

    /** True when the Kerllos curio slot holds an item carrying {@code tag}. */
    public static boolean hasInKerllosSlot(final Player player, final TagKey<Item> tag) {
        if (failed || !ModList.get().isLoaded("curios")) {
            return false;
        }
        try {
            ensureReflection();
            final Object lazy = getInventory.invoke(null, player);
            final Object resolved = resolve.invoke(lazy);
            if (!(resolved instanceof Optional<?> optional) || optional.isEmpty()) {
                return false;
            }
            final Object handler = optional.get();
            final Object curios = getCurios.invoke(handler);
            if (!(curios instanceof Map<?, ?> map)) {
                return false;
            }
            final Object stacksHandler = map.get(SLOT);
            if (stacksHandler == null) {
                return false;
            }
            final Object stacks = getStacks.invoke(stacksHandler);
            final int slots = (int) getSlots.invoke(stacks);
            for (int i = 0; i < slots; i++) {
                final Object stack = getStackInSlot.invoke(stacks, i);
                if (stack instanceof ItemStack item && item.is(tag)) {
                    return true;
                }
            }
        } catch (final Throwable throwable) {
            // Curios changed its API or is in a broken state: disable quietly instead of spamming.
            failed = true;
            LOGGER.warn("Curios lookup failed; the Kerllos curio slot will be ignored", throwable);
        }
        return false;
    }

    /** Outcome of a right-click equip attempt into the Kerllos curio slot. */
    public enum EquipResult {
        EQUIPPED,
        NO_CURIOS,
        SLOT_OCCUPIED,
        FAILED
    }

    /**
     * Puts {@code stack} into the first Kerllos curio slot. The slot is single-sized, so an
     * already occupied slot is reported instead of being silently overwritten.
     */
    public static EquipResult equipInKerllosSlot(final Player player, final ItemStack stack) {
        if (!ModList.get().isLoaded("curios")) {
            return EquipResult.NO_CURIOS;
        }
        // Distinguish "mod absent" from "reflection broke": the latter must not claim Curios is missing.
        if (failed) {
            return EquipResult.FAILED;
        }
        if (stack.isEmpty()) {
            return EquipResult.FAILED;
        }
        try {
            ensureReflection();
            final Object lazy = getInventory.invoke(null, player);
            final Object resolved = resolve.invoke(lazy);
            if (!(resolved instanceof Optional<?> optional) || optional.isEmpty()) {
                return EquipResult.NO_CURIOS;
            }
            final Object handler = optional.get();
            final Object curios = getCurios.invoke(handler);
            if (!(curios instanceof Map<?, ?> map)) {
                return EquipResult.FAILED;
            }
            final Object stacksHandler = map.get(SLOT);
            if (stacksHandler == null) {
                return EquipResult.FAILED;
            }
            final Object stacks = getStacks.invoke(stacksHandler);
            final int slots = (int) getSlots.invoke(stacks);
            if (slots <= 0) {
                return EquipResult.FAILED;
            }
            final Object existing = getStackInSlot.invoke(stacks, 0);
            if (existing instanceof ItemStack item && !item.isEmpty()) {
                return EquipResult.SLOT_OCCUPIED;
            }
            setEquippedCurio.invoke(handler, SLOT, 0, stack.copyWithCount(1));
            return EquipResult.EQUIPPED;
        } catch (final Throwable throwable) {
            // Curios changed its API or is in a broken state: disable quietly instead of spamming.
            failed = true;
            LOGGER.warn("Curios equip failed; the Kerllos curio slot will be ignored", throwable);
            return EquipResult.FAILED;
        }
    }

    private static void ensureReflection() throws ReflectiveOperationException {
        if (getInventory != null) {
            return;
        }
        final Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
        getInventory = api.getMethod("getCuriosInventory", net.minecraft.world.entity.LivingEntity.class);
        resolve = Class.forName("net.minecraftforge.common.util.LazyOptional").getMethod("resolve");
        final Class<?> handler = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
        getCurios = handler.getMethod("getCurios");
        setEquippedCurio = handler.getMethod("setEquippedCurio", String.class, int.class, ItemStack.class);
        final Class<?> stacksHandler = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
        getStacks = stacksHandler.getMethod("getStacks");
        final Class<?> stacks = Class.forName("top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler");
        getSlots = stacks.getMethod("getSlots");
        getStackInSlot = stacks.getMethod("getStackInSlot", int.class);
    }
}
