// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class ThrownTidalOath extends ThrownTrident {
    public ThrownTidalOath(EntityType<? extends ThrownTidalOath> type, Level level) {
        super(type, level);
    }

    public ThrownTidalOath(Player player, ItemStack stack) {
        this(TheKerllos.THROWN_TIDAL_OATH.get(), player.level());
        // 原版带物品的构造器固定为原版实体类型。经原版读档路径设置投掷物与忠诚同步值。
        CompoundTag data = new CompoundTag();
        addAdditionalSaveData(data);
        data.put("Trident", stack.save(new CompoundTag()));
        readAdditionalSaveData(data);
        setOwner(player);
        setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        pickup = player.getAbilities().instabuild ? Pickup.CREATIVE_ONLY : Pickup.ALLOWED;
    }
}
