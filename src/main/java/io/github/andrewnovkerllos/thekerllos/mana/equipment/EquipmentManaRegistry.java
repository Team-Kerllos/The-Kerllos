// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * 集中声明本模组已实装装备的主动技能魔力消耗基准，供服务端扣费与客户端悬浮窗共用。
 */
public final class EquipmentManaRegistry {
    public static final ManaCost DAY_NIGHT_CYCLE = new ManaCost(ManaAttribute.MANA1, 150);
    public static final ManaCost ICE_BLADE = new ManaCost(ManaAttribute.MANA1, 50);
    public static final ManaCost TIDAL_OATH = new ManaCost(ManaAttribute.MANA1, 80);
    public static final ManaCost WIND_PERCH_BOW = new ManaCost(ManaAttribute.MANA1, 150);
    public static final ManaCost HEART_OF_ANCIENT_PLANTS = new ManaCost(ManaAttribute.MANA1, 250);
    public static final ManaCost USURPER = new ManaCost(ManaAttribute.MANA2, 150);
    public static final ManaCost REAPER = new ManaCost(ManaAttribute.MANA2, 300);
    public static final ManaCost VOID_BLADE = new ManaCost(ManaAttribute.MANA2, 150);
    public static final ManaCost FATE_CROSSBOW = new ManaCost(ManaAttribute.MANA2, 100);
    public static final ManaCost CRUMB_PIE = new ManaCost(ManaAttribute.MANA1, 50);

    private EquipmentManaRegistry() {
    }

    /** 查询指定物品是否注册了主动技能魔力消耗。 */
    public static Optional<ManaCost> costOf(final ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        return costOf(stack.getItem());
    }

    public static Optional<ManaCost> costOf(final Item item) {
        if (item == TheKerllos.DAY_NIGHT_CYCLE.get()) return Optional.of(DAY_NIGHT_CYCLE);
        if (item == TheKerllos.KERLLOS_BLADE.get()) {
            return Optional.of(ICE_BLADE);
        }
        if (item == TheKerllos.TIDAL_OATH.get()) {
            return Optional.of(TIDAL_OATH);
        }
        if (item == TheKerllos.WIND_PERCH_BOW.get()) {
            return Optional.of(WIND_PERCH_BOW);
        }
        if (item == TheKerllos.HEART_OF_ANCIENT_PLANTS.get()) {
            return Optional.of(HEART_OF_ANCIENT_PLANTS);
        }
        if (item == TheKerllos.USURPER.get()) return Optional.of(USURPER);
        if (item == TheKerllos.REAPER.get()) return Optional.of(REAPER);
        if (item == TheKerllos.VOID_BLADE.get()) {
            return Optional.of(VOID_BLADE);
        }
        if (item == TheKerllos.FATE_CROSSBOW.get()) {
            return Optional.of(FATE_CROSSBOW);
        }
        if (item == TheKerllos.CRUMB_PIE.get()) {
            return Optional.of(CRUMB_PIE);
        }
        return Optional.empty();
    }
}
