// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.WindField;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.WeakHashMap;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class WindPerchBowItem extends BowItem {
    private static final String READY = "thekerllos:wind_ready";
    private static final String HELD = "thekerllos:wind_ticks";
    private static final String CHARGED = "thekerllos:wind_charged";
    private static final String LIGHT = "thekerllos:wind_arrow";
    private static final UUID SPEED = UUID.fromString("886b5619-0e60-42c5-ab0f-88a3ad222aae");
    private static final Set<AbstractArrow> FLIGHT = Collections.newSetFromMap(new WeakHashMap<>());

    public WindPerchBowItem() {
        super(new Properties().durability(384));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide) return;
        var data = player.getPersistentData();
        boolean held = player.isAlive() && !player.isSpectator() && player.isHolding(TheKerllos.WIND_PERCH_BOW.get());
        if (!held && !data.contains(HELD)) return;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (!held) {
            data.remove(HELD);
            data.remove(CHARGED);
            if (speed != null) speed.removeModifier(SPEED);
            return;
        }
        int time = data.getInt(HELD) + 1;
        data.putInt(HELD, time == 800 ? 400 : time);
        if (time % 200 == 0 && !data.getBoolean(CHARGED)) {
            data.putBoolean(CHARGED, true);
            chime(player, 1.35F);
        }
        if (speed != null) {
            if (time >= 400 && time % 400 < 100) {
                if (speed.getModifier(SPEED) == null) {
                    speed.addTransientModifier(new AttributeModifier(SPEED, "顺风而行", 0.2,
                            AttributeModifier.Operation.MULTIPLY_TOTAL));
                    chime(player, 1F);
                }
            } else if (speed.getModifier(SPEED) != null) speed.removeModifier(SPEED);
        }
    }

    private static void chime(Player player, float pitch) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, pitch);
    }

    @Override public AbstractArrow customArrow(AbstractArrow arrow) {
        if(arrow.getOwner() instanceof Player shooter){
            ItemStack bow=shooter.getUseItem();
            if(!bow.is(this))bow=shooter.getMainHandItem().is(this)?shooter.getMainHandItem():shooter.getOffhandItem();
            CastStats.of(bow).attach(arrow);
            arrow.getPersistentData().putBoolean("thekerllos:launch_bow",true);
        }
        if (arrow.getOwner() instanceof Player player && player.getPersistentData().getBoolean(CHARGED)) {
            player.getPersistentData().remove(CHARGED);
            arrow.getPersistentData().putBoolean(LIGHT, true);
        }
        return arrow;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if(!event.getLevel().isClientSide && event.getEntity() instanceof AbstractArrow fresh
                && fresh.getPersistentData().getBoolean("thekerllos:launch_bow")){
            fresh.getPersistentData().remove("thekerllos:launch_bow");
            CastStats.from(fresh).launch(fresh,true);
            if (fresh.isRemoved()) {
                event.setCanceled(true);
                return;
            }
        }
        if (!event.getLevel().isClientSide && event.getEntity() instanceof AbstractArrow arrow
                && arrow.getPersistentData().getBoolean(LIGHT)) FLIGHT.add(arrow);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) FLIGHT.removeIf(arrow -> arrow.level() == event.getLevel());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        FLIGHT.clear();
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof AbstractArrow arrow) FLIGHT.remove(arrow);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event) {
        if (!event.getProjectile().level().isClientSide && event.getRayTraceResult() instanceof BlockHitResult
                && event.getProjectile() instanceof AbstractArrow arrow && FLIGHT.remove(arrow)) {
            arrow.getPersistentData().remove(LIGHT);
        }
    }

    @SubscribeEvent
    public static void gravity(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide || FLIGHT.isEmpty()) return;
        // 原版箭在阻力之后扣除 0.05，飞行刻末补回一半，不改变初速度、伤害或箭种。
        for (var it = FLIGHT.iterator(); it.hasNext();) {
            AbstractArrow arrow = it.next();
            if (arrow.level() != event.level) continue;
            // 后续监听器仍可能取消入场，此时不会收到离场事件。
            if (arrow.isRemoved() || !arrow.isAddedToWorld()) {
                it.remove();
                continue;
            }
            if (!arrow.isNoGravity()
                    && !arrow.isNoPhysics() && arrow.tickCount > 0 && arrow.getDeltaMovement().lengthSqr() > 0) {
                arrow.setDeltaMovement(arrow.getDeltaMovement().add(0, 0.025, 0));
                arrow.hurtMarked = true;
            }
        }
    }

    public static void syncCooldown(ServerPlayer player) {
        DomainNetwork.syncWind(player, player.getPersistentData().getLong(READY), cooldownDuration(player));
    }

    public static void setCooldownEnd(Player player, long end) {
        setCooldownEnd(player, end, cooldownDuration(player));
    }

    private static int cooldownDuration(Player player) {
        int duration = player.getPersistentData().getInt(READY + "_duration");
        return duration > 0 ? duration : 600;
    }

    public static void setCooldownEnd(Player player, long end, int duration) {
        player.getPersistentData().putInt(READY + "_duration", duration);
        player.getPersistentData().putLong(READY, end);
        if (player instanceof ServerPlayer server) syncCooldown(server);
    }

    public static float cooldownProgress(Player player, float partial) {
        return Mth.clamp((player.getPersistentData().getLong(READY) - player.level().getGameTime() - partial) / cooldownDuration(player), 0F, 1F);
    }

    private static WindField active(Player player) {
        return player.level().getEntitiesOfClass(WindField.class, player.getBoundingBox().inflate(8),
                field -> field.getOwner() == player).stream().findFirst().orElse(null);
    }

    public static void activate(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.isHolding(TheKerllos.WIND_PERCH_BOW.get())
                || cooldownProgress(player, 0) > 0 ) return;
        WindField previous=active(player);
        ItemStack bow = player.getMainHandItem().is(TheKerllos.WIND_PERCH_BOW.get())
                ? player.getMainHandItem() : player.getOffhandItem();
        if (!EquipmentManaService.canAfford(player, bow, EquipmentManaRegistry.WIND_PERCH_BOW)) {
            EquipmentManaService.notifyIfInsufficient(player, bow, EquipmentManaRegistry.WIND_PERCH_BOW);
            return;
        }
        ServerLevel level = player.serverLevel();
        WindField field = new WindField(player);
        var stats=CastStats.of(bow);
        field.configure(stats);
        if (!level.addFreshEntity(field)) return;
        if (!EquipmentManaService.tryConsume(player, bow, EquipmentManaRegistry.WIND_PERCH_BOW)) {
            field.discard();
            return;
        }
        if (player.getUseItem().is(TheKerllos.WIND_PERCH_BOW.get())) player.stopUsingItem();
        if(previous!=null)previous.dissipate();
        int duration = stats.ticks("cd", 600);
        setCooldownEnd(player, level.getGameTime() + duration, duration);
        DomainNetwork.flashWeapon(player, 0x22E2A2);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_2, SoundSource.PLAYERS, 1, 1.3F);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        WindField field = active(player);
        if (field == null) return super.use(level, player, hand);
        if (!level.isClientSide) field.release(player);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
