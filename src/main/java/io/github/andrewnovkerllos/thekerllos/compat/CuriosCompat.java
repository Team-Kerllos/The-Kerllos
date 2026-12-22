// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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

    private static volatile Handles handles;
    private static volatile boolean failed;

    private CuriosCompat() {
    }

    /** True when the Kerllos curio slot holds an item carrying {@code tag}. */
    public static boolean hasInKerllosSlot(final Player player, final TagKey<Item> tag) {
        return !findInKerllosSlot(player, tag).isEmpty();
    }

    /** Returns the first stack carrying {@code tag} in the Kerllos curio slot, or {@link ItemStack#EMPTY}. */
    public static ItemStack findInKerllosSlot(final Player player, final TagKey<Item> tag) {
        if (failed || !ModList.get().isLoaded("curios")) {
            return ItemStack.EMPTY;
        }
        try {
            final Handles api = ensureReflection();
            final Object lazy = api.getInventory().invoke(null, player);
            final Object resolved = api.resolve().invoke(lazy);
            if (!(resolved instanceof Optional<?> optional) || optional.isEmpty()) {
                return ItemStack.EMPTY;
            }
            final Object handler = optional.get();
            final Object curios = api.getCurios().invoke(handler);
            if (!(curios instanceof Map<?, ?> map)) {
                return ItemStack.EMPTY;
            }
            final Object stacksHandler = map.get(SLOT);
            if (stacksHandler == null) {
                return ItemStack.EMPTY;
            }
            final Object stacks = api.getStacks().invoke(stacksHandler);
            final int slots = (int) api.getSlots().invoke(stacks);
            for (int i = 0; i < slots; i++) {
                final Object stack = api.getStackInSlot().invoke(stacks, i);
                if (stack instanceof ItemStack item && !item.isEmpty() && item.is(tag)) {
                    return item;
                }
            }
        } catch (final Throwable throwable) {
            // Curios changed its API or is in a broken state: disable quietly instead of spamming.
            failed = true;
            LOGGER.warn("Curios lookup failed; the Kerllos curio slot will be ignored", throwable);
        }
        return ItemStack.EMPTY;
    }

    /** Collects every non-empty ItemStack equipped in any Curios slot; empty when Curios is absent. */
    public static List<ItemStack> collectAllEquipped(final Player player) {
        if (failed || !ModList.get().isLoaded("curios")) {
            return Collections.emptyList();
        }
        try {
            final Handles api = ensureReflection();
            final Object lazy = api.getInventory().invoke(null, player);
            final Object resolved = api.resolve().invoke(lazy);
            if (!(resolved instanceof Optional<?> optional) || optional.isEmpty()) {
                return Collections.emptyList();
            }
            final Object handler = optional.get();
            final Object curios = api.getCurios().invoke(handler);
            if (!(curios instanceof Map<?, ?> map) || map.isEmpty()) {
                return Collections.emptyList();
            }
            final List<ItemStack> result = new ArrayList<>();
            for (final Object stacksHandler : map.values()) {
                if (stacksHandler == null) {
                    continue;
                }
                final Object stacks = api.getStacks().invoke(stacksHandler);
                final int slots = (int) api.getSlots().invoke(stacks);
                for (int i = 0; i < slots; i++) {
                    final Object stack = api.getStackInSlot().invoke(stacks, i);
                    if (stack instanceof ItemStack item && !item.isEmpty()) {
                        result.add(item);
                    }
                }
            }
            return result;
        } catch (final Throwable throwable) {
            failed = true;
            LOGGER.warn("Curios lookup failed; Curios slots will be ignored", throwable);
            return Collections.emptyList();
        }
    }

    /** Outcome of a right-click equip attempt into the Kerllos curio slot. */
    public enum EquipResult {
        EQUIPPED,
        NO_CURIOS,
        SLOT_OCCUPIED,
        FAILED
    }

    /**
     * Puts {@code stack} into the first empty Kerllos curio slot. If all slots are occupied,
     * reports {@link EquipResult#SLOT_OCCUPIED} instead of overwriting.
     */
    public static EquipResult equipInKerllosSlot(final Player player, final ItemStack stack) {
        if (!ModList.get().isLoaded("curios")) {
            return EquipResult.NO_CURIOS;
        }
        // Distinguish "mod absent" from "reflection broke": the latter must not claim Curios is missing.
        if (failed || stack.isEmpty()) {
            return EquipResult.FAILED;
        }
        try {
            final Handles api = ensureReflection();
            final Object lazy = api.getInventory().invoke(null, player);
            final Object resolved = api.resolve().invoke(lazy);
            if (!(resolved instanceof Optional<?> optional) || optional.isEmpty()) {
                return EquipResult.FAILED;
            }
            final Object handler = optional.get();
            final Object curios = api.getCurios().invoke(handler);
            if (!(curios instanceof Map<?, ?> map)) {
                return EquipResult.FAILED;
            }
            final Object stacksHandler = map.get(SLOT);
            if (stacksHandler == null) {
                return EquipResult.FAILED;
            }
            final Object stacks = api.getStacks().invoke(stacksHandler);
            final int slots = (int) api.getSlots().invoke(stacks);
            if (slots <= 0) {
                return EquipResult.FAILED;
            }
            final ItemStack single = stack.copyWithCount(1);
            for (int i = 0; i < slots; i++) {
                final Object existing = api.getStackInSlot().invoke(stacks, i);
                if (existing instanceof ItemStack item && !item.isEmpty()) {
                    continue;
                }
                final Object context = api.slotContextCtor().newInstance(SLOT, player, i, false, true);
                if (!Boolean.TRUE.equals(api.isStackValid().invoke(null, context, single))) {
                    return EquipResult.FAILED;
                }
                api.setEquippedCurio().invoke(handler, SLOT, i, single);
                return EquipResult.EQUIPPED;
            }
            return EquipResult.SLOT_OCCUPIED;
        } catch (final Throwable throwable) {
            // Curios changed its API or is in a broken state: disable quietly instead of spamming.
            failed = true;
            LOGGER.warn("Curios equip failed; the Kerllos curio slot will be ignored", throwable);
            return EquipResult.FAILED;
        }
    }

    private static Handles ensureReflection() throws ReflectiveOperationException {
        final Handles current = handles;
        if (current != null) {
            return current;
        }
        synchronized (CuriosCompat.class) {
            if (handles != null) {
                return handles;
            }
            final Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            final Class<?> slotContextClass = Class.forName("top.theillusivec4.curios.api.SlotContext");
            final Class<?> handler = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
            final Class<?> stacksHandler = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
            final Class<?> stacks = Class.forName("top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler");
            final Handles built = new Handles(
                    api.getMethod("getCuriosInventory", LivingEntity.class),
                    api.getMethod("isStackValid", slotContextClass, ItemStack.class),
                    slotContextClass.getConstructor(
                            String.class, LivingEntity.class, int.class, boolean.class, boolean.class),
                    Class.forName("net.minecraftforge.common.util.LazyOptional").getMethod("resolve"),
                    handler.getMethod("getCurios"),
                    handler.getMethod("setEquippedCurio", String.class, int.class, ItemStack.class),
                    stacksHandler.getMethod("getStacks"),
                    stacks.getMethod("getSlots"),
                    stacks.getMethod("getStackInSlot", int.class));
            handles = built;
            return built;
        }
    }

    private record Handles(
            Method getInventory,
            Method isStackValid,
            Constructor<?> slotContextCtor,
            Method resolve,
            Method getCurios,
            Method setEquippedCurio,
            Method getStacks,
            Method getSlots,
            Method getStackInSlot) {
    }
}
