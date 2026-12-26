// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.entity.FateArrow;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

public final class FateCrossbowItem extends CrossbowItem {
    private static final String STAKE = "thekerllos:fate_stake";
    private static final String CASTER = "thekerllos:fate_caster";
    private static final String READY = "thekerllos:fate_ready";
    public static final int CHARGE_TICKS = 10;
    private static final int COOLDOWN_TICKS = 600;
    private static final float LOAD = 4;

    public FateCrossbowItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment != Enchantments.MULTISHOT && enchantment != Enchantments.PIERCING
                && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isCharged(stack)) {
            if (!level.isClientSide) fire(player, stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.getHealth() <= LOAD) {
            if (!level.isClientSide) failure(player, "health");
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static void failure(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.thekerllos.fate_crossbow." + key), true);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return CHARGE_TICKS + 3;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!level.isClientSide && getUseDuration(stack) - remaining == CHARGE_TICKS / 5) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(),
                    SoundEvents.CROSSBOW_QUICK_CHARGE_3, SoundSource.PLAYERS, 0.5F, 1F);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        if (level.isClientSide || !(user instanceof Player player) || !player.isAlive()
                || getUseDuration(stack) - left < CHARGE_TICKS) return;
        if (isCharged(stack)) return;
        if (player.getHealth() <= LOAD) {
            failure(player, "health");
            return;
        }
        player.setHealth(player.getHealth() - LOAD);
        setCharged(stack, true);
        level.playSound(null, player, SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS, 1, 0.8F);
    }

    public static void activate(ServerPlayer player, ItemStack stack) {
        if (!player.isAlive() || player.isSpectator() || !(stack.getItem() instanceof FateCrossbowItem)
                || (stack != player.getMainHandItem() && stack != player.getOffhandItem())) return;
        if (!isCharged(stack)) {
            failure(player, "empty");
            return;
        }
        if (isArmed(stack, player) || cooldownProgress(player, 0) > 0) return;
        float stake = player.getHealth() / 2;
        if (stake <= 0) return;
        var stats=CastStats.of(stack);
        if(stake<=stats.get("hpCost")){
            EquipmentManaService.notifyFailure(player,"message.thekerllos.etching.health");
            return;
        }
        if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.FATE_CROSSBOW)) return;
        player.setHealth(player.getHealth() - stake);
        stack.getOrCreateTag().putFloat(STAKE, stake);
        stack.getOrCreateTag().putUUID(CASTER, player.getUUID());
        int duration = stats.ticks("cd", COOLDOWN_TICKS);
        setCooldownEnd(player, player.level().getGameTime() + duration, duration);
        player.level().playSound(null, player, SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS, 1, 0.5F);
    }

    public static void syncCooldown(ServerPlayer player) {
        DomainNetwork.syncFate(player, player.getPersistentData().getLong(READY), cooldownDuration(player));
    }

    public static void setCooldownEnd(Player player, long end) {
        setCooldownEnd(player, end, cooldownDuration(player));
    }

    private static int cooldownDuration(Player player) {
        int duration = player.getPersistentData().getInt(READY + "_duration");
        return duration > 0 ? duration : COOLDOWN_TICKS;
    }

    public static void setCooldownEnd(Player player, long end, int duration) {
        player.getPersistentData().putInt(READY + "_duration", duration);
        player.getPersistentData().putLong(READY, end);
        if (player instanceof ServerPlayer server) syncCooldown(server);
    }

    public static float cooldownProgress(Player player, float partialTick) {
        long remaining = player.getPersistentData().getLong(READY) - player.level().getGameTime();
        return Mth.clamp((remaining - partialTick) / cooldownDuration(player), 0F, 1F);
    }

    public static boolean isArmed(ItemStack stack, Player player) {
        if (!(stack.getItem() instanceof FateCrossbowItem) || !isCharged(stack)) return false;
        var tag = stack.getTag();
        return tag != null && tag.hasUUID(CASTER) && player.getUUID().equals(tag.getUUID(CASTER))
                && tag.getFloat(STAKE) > 0;
    }

    private static void fire(Player player, ItemStack stack) {
        // 献祭随装填保存，转手后不能借用别人的生命结算。
        float stake = isArmed(stack, player) ? stack.getTag().getFloat(STAKE) : 0;
        var arrow=new FateArrow(player,stake);
        CastStats.of(stack).launch(arrow,false);
        if (!player.level().addFreshEntity(arrow)) return;
        setCharged(stack, false);
        stack.removeTagKey(STAKE);
        stack.removeTagKey(CASTER);
        player.level().playSound(null, player, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1, 0.7F);
    }
}
