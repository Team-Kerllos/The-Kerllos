// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.ThrownTidalOath;
import io.github.andrewnovkerllos.thekerllos.entity.TidalWave;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class TidalOathItem extends TridentItem {
    private static final String TICKS = "thekerllos:tide_progress";
    private static final int COOLDOWN_TICKS = 120;
    private static final int LAYER_TICKS = 80;
    private static final String LEGACY_TICKS = "thekerllos:tide_ticks";
    private static final String READY = "thekerllos:undertow_ready";
    private static final UUID SPEED = UUID.fromString("b00e2e58-2248-4d77-997a-a7f34607ac13");
    private static final UUID RESIST = UUID.fromString("02b9087d-3179-4c18-b42c-d2d32dfcda6b");

    public TidalOathItem() {
        super(new Properties().durability(250));
    }

    public static void syncCooldown(ServerPlayer player) {
        DomainNetwork.syncUndertow(player, player.getPersistentData().getLong(READY), cooldownDuration(player));
    }

    public static void setCooldownEnd(Player player, long readyAt) {
        setCooldownEnd(player, readyAt, cooldownDuration(player));
    }

    private static int cooldownDuration(Player player) {
        int duration = player.getPersistentData().getInt(READY + "_duration");
        return duration > 0 ? duration : COOLDOWN_TICKS;
    }

    public static void setCooldownEnd(Player player, long readyAt, int duration) {
        player.getPersistentData().putInt(READY + "_duration", duration);
        if (readyAt == 0) player.getPersistentData().remove(READY);
        else player.getPersistentData().putLong(READY, readyAt);
        if (player instanceof ServerPlayer server) syncCooldown(server);
    }

    public static float cooldownProgress(Player player, float partial) {
        long remaining = player.getPersistentData().getLong(READY) - player.level().getGameTime();
        return net.minecraft.util.Mth.clamp((remaining - partial) / cooldownDuration(player), 0F, 1F);
    }

    // 内建忠诚只参与附魔判定，不写入可见的附魔列表。
    @Override
    public int getEnchantmentLevel(ItemStack stack, Enchantment enchantment) {
        if (enchantment == Enchantments.LOYALTY) return 3;
        if (enchantment == Enchantments.RIPTIDE) return 0;
        return super.getEnchantmentLevel(stack, enchantment);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment != Enchantments.LOYALTY && enchantment != Enchantments.RIPTIDE
                && super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    private static int ticks(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null) return 0;
        // 旧版每层 200 刻，按比例保留层数与零头。
        if (!tag.contains(TICKS)) return Math.min(1000, Math.max(0, tag.getInt(LEGACY_TICKS))) * LAYER_TICKS / 200;
        return Math.min(5 * LAYER_TICKS, Math.max(0, tag.getInt(TICKS)));
    }

    private static void setTicks(ItemStack stack, int ticks) {
        var tag = stack.getOrCreateTag();
        tag.remove(LEGACY_TICKS);
        tag.putInt(TICKS, ticks);
    }

    public static int layers(ItemStack stack) {
        return ticks(stack) / LAYER_TICKS;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide) return;
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof TidalOathItem)) held = player.getOffhandItem();
        int count = 0;
        if (held.getItem() instanceof TidalOathItem && player.isAlive() && !player.isSpectator()) {
            int time = ticks(held);
            if (time < 5 * LAYER_TICKS && player.isInWaterRainOrBubble()) {
                setTicks(held, ++time);
            }
            count = time / LAYER_TICKS;
        }
        update(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED, count * 0.04, AttributeModifier.Operation.MULTIPLY_TOTAL);
        update(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), RESIST, count * 0.05, AttributeModifier.Operation.ADDITION);
    }

    private static void update(AttributeInstance attribute, UUID id, double amount, AttributeModifier.Operation operation) {
        if (attribute == null) return;
        AttributeModifier old = attribute.getModifier(id);
        if (old != null && old.getAmount() == amount) return;
        if (old != null) attribute.removeModifier(id);
        if (amount > 0) attribute.addTransientModifier(new AttributeModifier(id, "纳潮", amount, operation));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isAlive()) return InteractionResultHolder.fail(stack);
        if (player.isShiftKeyDown()) return super.use(level, player, hand);
        // 只冷却逆流。原版物品冷却会在进入 use 前一并拦截潜行投掷。
        long now = level.getGameTime();
        if (player.getPersistentData().getLong(READY) > now) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide) {
            if (!EquipmentManaService.canAfford(player, stack, EquipmentManaRegistry.TIDAL_OATH)) {
                EquipmentManaService.notifyIfInsufficient(player, stack, EquipmentManaRegistry.TIDAL_OATH);
                return InteractionResultHolder.fail(stack);
            }
            TidalWave wave = new TidalWave(player, layers(stack));
            var stats=CastStats.of(stack);
            wave.configure(stats);
            if (!level.addFreshEntity(wave)) return InteractionResultHolder.fail(stack);
            if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.TIDAL_OATH)) {
                wave.discard();
                return InteractionResultHolder.fail(stack);
            }
            int duration = stats.ticks("cd", COOLDOWN_TICKS);
            setCooldownEnd(player, now + duration, duration);
            if (layers(stack) > 0) setTicks(stack, ticks(stack) % LAYER_TICKS);
            level.playSound(null, player, SoundEvents.TRIDENT_RIPTIDE_3, SoundSource.PLAYERS, 1F, 1F);
            if (player instanceof ServerPlayer server) DomainNetwork.flashWeapon(server, 0x22E2A2);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (level.isClientSide || !(user instanceof Player player) || !player.isAlive()
                || getUseDuration(stack) - remaining < THROW_THRESHOLD_TIME || stack.isEmpty()
                || stack.getDamageValue() >= stack.getMaxDamage() - 1) return;
        ItemStack thrown = stack.copy();
        if (!player.getAbilities().instabuild) thrown.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(user.getUsedItemHand()));
        ThrownTidalOath projectile = new ThrownTidalOath(player, thrown);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, SHOOT_POWER, 1F);
        CastStats.of(thrown).launch(projectile,false);
        if (!level.addFreshEntity(projectile)) return;
        if (!player.getAbilities().instabuild) player.getInventory().removeItem(stack);
        level.playSound(null, projectile, SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1F, 1F);
        player.awardStat(Stats.ITEM_USED.get(this));
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!victim.level().isClientSide && victim.getType() == EntityType.ELDER_GUARDIAN
                && victim.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            int count = 2 + victim.getRandom().nextInt(2)
                    + Math.round(victim.getRandom().nextFloat() * Math.max(0, event.getLootingLevel()));
            event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),
                    new ItemStack(TheKerllos.ABYSSAL_PEARL.get(), count)));
        }
        var source = event.getSource();
        if (victim.level().isClientSide || victim instanceof Player || !(source.getEntity() instanceof Player player)) return;
        var direct = source.getDirectEntity();
        boolean melee = direct == player && source.is(DamageTypes.PLAYER_ATTACK)
                && player.getMainHandItem().is(TheKerllos.TIDAL_OATH.get());
        if ((melee || direct instanceof ThrownTidalOath || direct instanceof TidalWave)
                && victim.getRandom().nextInt(100) == 0) {
            event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),
                    new ItemStack(Items.HEART_OF_THE_SEA)));
        }
    }
}
