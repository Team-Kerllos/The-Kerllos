// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.compat.CuriosCompat;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 穿戴型装备（护甲槽与 Curios 饰品槽）的固定魔力上限汇总服务。
 *
 * <p>规则：
 * <ul>
 *     <li>仅护甲与 Curios 槽位的穿戴装备生效，手持武器、背包与本源魔力透镜不提供上限加成；</li>
 *     <li>上限加成为按物品类型写死的固定值，与物品 NBT 携带的 {@code thekerllos:mana} 无关；</li>
 *     <li>基础上限优先占用 {@link ManaStorage#playerMax()} 总额度，装备加成按属性顺序累加，超出总上限的溢出值直接抹除；</li>
 *     <li>未解锁第四态的玩家不生效第四态固定上限加成。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class EquipmentManaBonusService {
    private static final int ATTR_COUNT = ManaAttribute.values().length;
    private static final Map<Item, int[]> FIXED_BONUSES = new ConcurrentHashMap<>();

    private EquipmentManaBonusService() {
    }

    /** 注册一件穿戴型装备的固定四系魔力上限加成（非负整数）。 */
    public static void registerFixedBonus(final Item item, final int mana1, final int mana2,
                                          final int mana3, final int mana4) {
        final int[] bonus = {
                Math.max(0, mana1),
                Math.max(0, mana2),
                Math.max(0, mana3),
                Math.max(0, mana4)
        };
        if (bonus[0] == 0 && bonus[1] == 0 && bonus[2] == 0 && bonus[3] == 0) {
            FIXED_BONUSES.remove(item);
            return;
        }
        FIXED_BONUSES.put(item, bonus);
    }

    /** 移除指定物品的固定上限加成（主要用于测试清理）。 */
    public static void unregisterFixedBonus(final Item item) {
        FIXED_BONUSES.remove(item);
    }

    /** 查询单件装备声明的固定上限加成副本；无加成返回 null。 */
    public static int[] fixedBonusOf(final Item item) {
        final int[] bonus = FIXED_BONUSES.get(item);
        return bonus == null ? null : bonus.clone();
    }

    /** 计算玩家当前的四项有效上限（基础上限 + 穿戴装备固定上限，超出总上限的溢出值直接抹除）。 */
    public static int[] effectiveCapacities(final Player player) {
        final CompoundTag baseTag = ManaStorage.peekPlayerMaxTag(player);
        final int[] base = new int[ATTR_COUNT];
        for (int i = 0; i < ATTR_COUNT; i++) {
            base[i] = Math.max(0, ManaStorage.get(baseTag, ManaAttribute.values()[i]));
        }
        if (FIXED_BONUSES.isEmpty()) {
            return base;
        }
        final long[] rawBonus = new long[ATTR_COUNT];
        for (final ItemStack armor : player.getArmorSlots()) {
            accumulateFixedBonus(rawBonus, armor);
        }
        for (final ItemStack curio : CuriosCompat.collectAllEquipped(player)) {
            accumulateFixedBonus(rawBonus, curio);
        }
        return combineWithOverflowErasure(base, rawBonus, FourthState.isKnown(player), ManaStorage.playerMax());
    }

    /** 返回玩家单项魔力的当前有效上限。 */
    public static int effectiveCapacityOf(final Player player, final ManaAttribute attribute) {
        return effectiveCapacities(player)[attribute.ordinal()];
    }

    /** 返回穿戴装备实际生效的四项上限加成（已扣除溢出抹除部分）。 */
    public static int[] appliedBonuses(final Player player) {
        final CompoundTag baseTag = ManaStorage.peekPlayerMaxTag(player);
        final int[] effective = effectiveCapacities(player);
        final int[] applied = new int[ATTR_COUNT];
        for (int i = 0; i < ATTR_COUNT; i++) {
            final int base = Math.max(0, ManaStorage.get(baseTag, ManaAttribute.values()[i]));
            applied[i] = Math.max(0, effective[i] - base);
        }
        return applied;
    }

    /** 纯计算方法：基础上限优先占额，装备加成按顺序累加，超出 {@code poolMax} 直接抹除溢出。 */
    public static int[] combineWithOverflowErasure(final int[] base, final long[] rawBonus,
                                                   final boolean fourthKnown, final int poolMax) {
        final int[] effective = new int[ATTR_COUNT];
        long used = 0L;
        for (int i = 0; i < ATTR_COUNT; i++) {
            effective[i] = Math.max(0, base[i]);
            used += effective[i];
        }
        long remaining = Math.max(0L, (long) poolMax - used);
        for (int i = 0; i < ATTR_COUNT; i++) {
            if (remaining <= 0L) {
                break;
            }
            if (i == ManaAttribute.MANA4.ordinal() && !fourthKnown) {
                continue;
            }
            final long wanted = Math.max(0L, rawBonus[i]);
            if (wanted <= 0L) {
                continue;
            }
            final long added = Math.min(wanted, remaining);
            effective[i] = (int) Math.min(Integer.MAX_VALUE, (long) effective[i] + added);
            remaining -= added;
        }
        return effective;
    }

    private static void accumulateFixedBonus(final long[] rawBonus, final ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        final int[] bonus = FIXED_BONUSES.get(stack.getItem());
        if (bonus == null) {
            return;
        }
        for (int i = 0; i < ATTR_COUNT; i++) {
            rawBonus[i] += bonus[i];
        }
    }

    @SubscribeEvent
    public static void onEquipmentChange(final LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().isArmor()) {
            ManaStorage.clampToCapacity(player);
            ManaSyncService.sendIfChanged(player);
        }
    }
}
