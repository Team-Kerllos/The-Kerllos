// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;

/**
 * 装备单次技能的魔力消耗声明（归属属性与基础消耗值）。
 */
public record ManaCost(ManaAttribute attribute, int baseAmount) {
    public ManaCost {
        if (attribute == null) {
            throw new IllegalArgumentException("attribute must not be null");
        }
        if (baseAmount < 0) {
            throw new IllegalArgumentException("baseAmount must not be negative");
        }
    }
}
