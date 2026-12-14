// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;

/**
 * 异构蜜脾掉落：
 * <ul>
 *   <li>仅针对自然生成的蜂巢（{@code minecraft:bee_nest}，不计人造蜂箱 {@code minecraft:beehive}）；</li>
 *   <li>经 {@link BlockEvent.EntityPlaceEvent} 放置的蜂巢会在方块实体持久化数据写入标记，破坏时不掉落；</li>
 *   <li>通过 Forge 全局战利品修改器（{@link Modifier}）在方块实际移除并生成掉落物时结算，
 *       彻底避免被其他模组同优先级取消破坏事件或 {@code ItemStack.onBlockStartBreak} 拦截后误发奖励/白吞保底；</li>
 *   <li>关闭 {@code doTileDrops}、创造模式或精准采集均不掉落且不消耗首次保底；</li>
 *   <li>每名真实玩家首次破坏自然蜂巢必定掉落 1 个异构蜜脾（标记随死亡/跨维克隆保留），后续每次破坏有
 *       {@value #NATURAL_DROP_CHANCE} 概率掉落 1 个；自动化 {@link FakePlayer} 跳过首次保底，直接按
 *       {@value #NATURAL_DROP_CHANCE} 概率掉落。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class IsomericHoneycombDrops {
    /** 首次保底之后（以及自动化 FakePlayer）破坏自然生成蜂巢的掉落概率（25%）。 */
    public static final float NATURAL_DROP_CHANCE = 0.25f;
    /** 蜂巢方块实体持久标记：true 表示非自然生成（由实体/玩家放置）。 */
    public static final String TAG_PLAYER_PLACED = "thekerllos:player_placed";
    /** 玩家持久标记：true 表示已领取首次破坏自然蜂巢的保底掉落。 */
    public static final String TAG_FIRST_CLAIMED = "thekerllos:isomeric_honeycomb_first_claimed";

    private IsomericHoneycombDrops() {
    }

    public static boolean hasClaimedFirstDrop(final Player player) {
        return player.getPersistentData().getBoolean(TAG_FIRST_CLAIMED);
    }

    public static void setClaimedFirstDrop(final Player player, final boolean claimed) {
        player.getPersistentData().putBoolean(TAG_FIRST_CLAIMED, claimed);
    }

    public static boolean winsNaturalRoll(final float roll) {
        return roll < NATURAL_DROP_CHANCE;
    }

    public static boolean isPlayerPlaced(final ServerLevel level, final BlockPos pos) {
        final BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.getPersistentData().getBoolean(TAG_PLAYER_PLACED);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlace(final BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!event.getPlacedBlock().is(Blocks.BEE_NEST)) {
            return;
        }
        final BlockEntity be = level.getBlockEntity(event.getPos());
        if (be != null) {
            be.getPersistentData().putBoolean(TAG_PLAYER_PLACED, true);
            be.setChanged();
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(final PlayerEvent.Clone event) {
        setClaimedFirstDrop(event.getEntity(), hasClaimedFirstDrop(event.getOriginal()));
    }

    /** 挂载于 {@code minecraft:blocks/bee_nest} 战利品表的全局战利品修改器。 */
    public static final class Modifier extends LootModifier {
        public static final Codec<Modifier> CODEC = RecordCodecBuilder.create(inst ->
                codecStart(inst).apply(inst, Modifier::new));

        public Modifier(final LootItemCondition[] conditionsIn) {
            super(conditionsIn);
        }

        @Override
        protected @NotNull ObjectArrayList<ItemStack> doApply(final ObjectArrayList<ItemStack> generatedLoot,
                                                              final LootContext context) {
            final BlockState state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
            if (state == null || !state.is(Blocks.BEE_NEST)) {
                return generatedLoot;
            }
            final ServerLevel level = context.getLevel();
            if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
                return generatedLoot;
            }
            final Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
            if (!(entity instanceof Player player) || player.isCreative()) {
                return generatedLoot;
            }
            final ItemStack tool = context.getParamOrNull(LootContextParams.TOOL);
            if (tool != null && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0) {
                return generatedLoot;
            }
            final BlockEntity be = context.getParamOrNull(LootContextParams.BLOCK_ENTITY);
            // /loot mine 和配方预览也会求值。真实采掘传入刚从这个世界移除的原蜂巢实体。
            final var origin = context.getParamOrNull(LootContextParams.ORIGIN);
            if (be == null || !be.isRemoved() || be.getLevel() != level || !be.getBlockState().is(Blocks.BEE_NEST)
                    || origin == null || !be.getBlockPos().equals(BlockPos.containing(origin))
                    || be.getPersistentData().getBoolean(TAG_PLAYER_PLACED)) {
                return generatedLoot;
            }
            // 自动化 FakePlayer 不享受首次必掉保底，也不污染其标记，直接按 25% 概率判定。
            if (!(player instanceof FakePlayer) && !hasClaimedFirstDrop(player)) {
                setClaimedFirstDrop(player, true);
                generatedLoot.add(new ItemStack(TheKerllos.ISOMERIC_HONEYCOMB.get()));
                return generatedLoot;
            }
            if (winsNaturalRoll(context.getRandom().nextFloat())) {
                generatedLoot.add(new ItemStack(TheKerllos.ISOMERIC_HONEYCOMB.get()));
            }
            return generatedLoot;
        }

        @Override
        public Codec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }
}
