// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import io.github.andrewnovkerllos.thekerllos.DomainExpansionManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Heart of Ancient Plants. Sneak-right-click a creature to store it as a
 * friendly unit in the item NBT (the user is always friendly themselves).
 * Right click unfolds a 20-block domain: friendly units keep Regeneration V
 * for ten seconds while every other creature inside gets Poison II and
 * Wither II for five seconds. Crops inside are also instantly grown. Green
 * particles expand to the boundary, then slowly revolve around it.
 * Fifteen-second cooldown.
 */
public class HeartOfAncientPlantsItem extends Item {
    /** Domain radius in blocks. */
    public static final double DOMAIN_RADIUS = 20.0d;
    /** Regeneration V duration (10 seconds). */
    private static final int REGEN_DURATION_TICKS = 200;
    /** Regeneration amplifier 4 = level V. */
    private static final int REGEN_AMPLIFIER = 4;
    /** Poison II / Wither II duration (5 seconds). */
    private static final int DEBUFF_DURATION_TICKS = 100;
    /** Amplifier 1 = level II. */
    private static final int DEBUFF_AMPLIFIER = 1;
    /** Item cooldown (15 seconds). */
    private static final int COOLDOWN_TICKS = 300;
    /** NBT key storing the friendly-unit UUID list. */
    private static final String TAG_ALLIES = "FriendlyUnits";
    /** Crop growth scan range below/above the user's feet. */
    private static final int CROP_SCAN_Y_DOWN = 3;
    private static final int CROP_SCAN_Y_UP = 6;

    public HeartOfAncientPlantsItem(final Properties properties) {
        super(properties);
    }

    /** Sneak-right-click a creature marks it as a friendly unit in the item NBT. */
    @Override
    public InteractionResult interactLivingEntity(final ItemStack stack, final Player player,
                                                  final LivingEntity target, final InteractionHand hand) {
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide && player.level() instanceof ServerLevel serverLevel) {
            final boolean added = addFriendlyUnit(stack, target);
            // NBT edits on the held stack do not auto-sync; force the inventory
            // change through so the client tooltip shows the new count.
            player.getInventory().setChanged();
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.containerMenu.broadcastChanges();
            }
            final int count = getFriendlyUuids(stack).size();
            final String message = added
                    ? "已标记友方单位：当前 " + count + " 个"
                    : "该单位已在友方列表：共 " + count + " 个";
            player.displayClientMessage(Component.literal(message)
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6d, target.getZ(),
                    8, 0.3d, 0.4d, 0.3d, 0.0d);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            unfoldDomain(serverLevel, player, stack);
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(final ItemStack stack, @Nullable final Level level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("item.thekerllos.heart_of_ancient_plants.allies",
                getFriendlyUuids(stack).size()).withStyle(ChatFormatting.GREEN));
    }

    /** Unfolds the domain: allies in the item's list are healed, everything else is debuffed. */
    private void unfoldDomain(final ServerLevel level, final Player player, final ItemStack stack) {
        final List<UUID> friendlyUuids = getFriendlyUuids(stack);
        final AABB area = player.getBoundingBox().inflate(DOMAIN_RADIUS);
        // The user is always a friendly unit.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_DURATION_TICKS, REGEN_AMPLIFIER));

        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                candidate -> candidate != player && candidate.isAlive())) {
            if (friendlyUuids.contains(target.getUUID())) {
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_DURATION_TICKS, REGEN_AMPLIFIER));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, DEBUFF_DURATION_TICKS, DEBUFF_AMPLIFIER));
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, DEBUFF_DURATION_TICKS, DEBUFF_AMPLIFIER));
            }
        }

        growCropsInRange(level, player.position());
        DomainExpansionManager.start(level, new Vec3(player.getX(), player.getY(), player.getZ()));
    }

    /** Instantly grows every non-max-age crop within the domain radius. */
    private void growCropsInRange(final ServerLevel level, final Vec3 center) {
        final net.minecraft.core.BlockPos centerPos = net.minecraft.core.BlockPos.containing(center);
        final Iterable<net.minecraft.core.BlockPos> positions = net.minecraft.core.BlockPos.betweenClosedStream(
                centerPos.offset(-(int) DOMAIN_RADIUS, -CROP_SCAN_Y_DOWN, -(int) DOMAIN_RADIUS),
                centerPos.offset((int) DOMAIN_RADIUS, CROP_SCAN_Y_UP, (int) DOMAIN_RADIUS))::iterator;
        for (final net.minecraft.core.BlockPos pos : positions) {
            final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop
                    && !crop.isMaxAge(state)) {
                crop.growCrops(level, pos.immutable(), state);
            }
        }
    }

    /** Reads the friendly-unit UUID list stored in the item NBT. */
    public static List<UUID> getFriendlyUuids(final ItemStack stack) {
        final List<UUID> result = new ArrayList<>();
        final CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_ALLIES, Tag.TAG_LIST)) {
            final ListTag allies = tag.getList(TAG_ALLIES, Tag.TAG_STRING);
            for (int i = 0; i < allies.size(); i++) {
                result.add(UUID.fromString(allies.getString(i)));
            }
        }
        return result;
    }

    /** Adds a creature to the friendly list if not present; returns whether it was newly added. */
    private static boolean addFriendlyUnit(final ItemStack stack, final LivingEntity entity) {
        final CompoundTag root = stack.getOrCreateTag();
        final ListTag allies = root.getList(TAG_ALLIES, Tag.TAG_STRING);
        final String id = entity.getStringUUID();
        for (int i = 0; i < allies.size(); i++) {
            if (allies.getString(i).equals(id)) {
                return false;
            }
        }
        allies.add(StringTag.valueOf(id));
        root.put(TAG_ALLIES, allies);
        return true;
    }
}
