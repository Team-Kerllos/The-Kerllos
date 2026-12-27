// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.DisorderCrystalDrops;
import io.github.andrewnovkerllos.thekerllos.DisorderPearlRecallManager;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.entity.ThrownDisorderPearl;
import io.github.andrewnovkerllos.thekerllos.item.DisorderStarItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** M3.5 回归测试：无序结晶掉率、无序之星（虚无仪式+右键获珍珠+创造法杖重置）、无序珍珠 5 秒回溯、聚魔水晶配方与任意放置守恒。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class M35CrystalGameTests {
    private M35CrystalGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name, final Vec3 rel) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        final Vec3 abs = helper.absoluteVec(rel);
        player.setPos(abs.x, abs.y, abs.z);
        player.setNoGravity(true);
        return player;
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void disorderDropsStarRecipeAndManaCrystalSuite(final GameTestHelper helper) {
        checkDisorderCrystalDropTable(helper);
        checkDisorderStarRitualAndCooldown(helper);
        checkManaGatheringCrystalCraftingAndPersistence(helper);
        helper.succeed();
    }

    private static void checkDisorderCrystalDropTable(final GameTestHelper helper) {
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.ENDERMAN, 0) - 0.010D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.ENDERMAN, 3) - 0.025D) < 1e-6,
                "末影人无序结晶掉率应为 1%～2.5%");
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.BLAZE, 0) - 0.015D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.BLAZE, 3) - 0.030D) < 1e-6,
                "烈焰人无序结晶掉率应为 1.5%～3%");
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.WITHER_SKELETON, 0) - 0.025D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.WITHER_SKELETON, 3) - 0.055D) < 1e-6,
                "凋零骷髅无序结晶掉率应为 2.5%～5.5%");
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.PHANTOM, 0) - 0.040D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.PHANTOM, 3) - 0.070D) < 1e-6,
                "幻翼无序结晶掉率应为 4%～7%");
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.WITCH, 0) - 0.050D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.WITCH, 3) - 0.095D) < 1e-6,
                "女巫无序结晶掉率应为 5%～9.5%");
        helper.assertTrue(Math.abs(DisorderCrystalDrops.dropChance(EntityType.EVOKER, 0) - 0.150D) < 1e-6
                        && Math.abs(DisorderCrystalDrops.dropChance(EntityType.EVOKER, 3) - 0.240D) < 1e-6,
                "唤魔者无序结晶掉率应为 15%～24%");
        helper.assertTrue(DisorderCrystalDrops.dropChance(EntityType.ELDER_GUARDIAN, 3) == 0.0D
                        && DisorderCrystalDrops.dropChance(EntityType.ZOMBIE, 3) == 0.0D,
                "远古守卫者与非名单生物不得掉落无序结晶");
    }

    private static void checkDisorderStarRitualAndCooldown(final GameTestHelper helper) {
        final RitualRecipe recipe = RitualRecipe.DISORDER_STAR;
        helper.assertTrue(!recipe.source() && recipe.cost() == 8000,
                "无序之星必须为虚无仪式且消耗 8 个满储罐（8000 mB 虚无）");
        final ItemStack baseStar = recipe.baseResult();
        final var manaTag = ManaStorage.peekItemTag(baseStar);
        helper.assertTrue(baseStar.is(TheKerllos.DISORDER_STAR.get())
                        && ManaStorage.get(manaTag, ManaAttribute.MANA1) == 3100
                        && ManaStorage.get(manaTag, ManaAttribute.MANA2) == 8000,
                "标准无序之星应守恒继承 3100 本源 + 8000 虚无，实际 本源="
                        + ManaStorage.get(manaTag, ManaAttribute.MANA1)
                        + " 虚无=" + ManaStorage.get(manaTag, ManaAttribute.MANA2));

        // 校验 3×3 核心支持 90°/180°/270° 旋转（相邻各放 2 同辉锭 + 2 魂焰锭），且拒绝相对错位摆放。
        final var obs = TheKerllos.VOID_OBSIDIAN_ITEM.get();
        final var conf = TheKerllos.CONFLUENCE_INGOT.get();
        final var soul = TheKerllos.SOUL_FLAME_INGOT.get();
        final var dc = TheKerllos.DISORDER_CRYSTAL.get();
        final List<ItemStack> outer = List.of(
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()),
                new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()),
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()),
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()),
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()),
                new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()));
        // 旋转 90°：上+右为同辉锭，左+下为魂焰锭
        final List<ItemStack> rotated90 = List.of(
                new ItemStack(obs), new ItemStack(conf), new ItemStack(obs),
                new ItemStack(soul), new ItemStack(dc), new ItemStack(conf),
                new ItemStack(obs), new ItemStack(soul), new ItemStack(obs));
        helper.assertTrue(recipe.matches(rotated90, outer), "无序之星核心必须支持旋转 90° 的相邻摆放");
        // 相对摆放：上+下为同辉锭，左+右为魂焰锭（不相邻，必须拒绝）
        final List<ItemStack> opposite = List.of(
                new ItemStack(obs), new ItemStack(conf), new ItemStack(obs),
                new ItemStack(soul), new ItemStack(dc), new ItemStack(soul),
                new ItemStack(obs), new ItemStack(conf), new ItemStack(obs));
        helper.assertFalse(recipe.matches(opposite, outer), "同辉锭与魂焰锭相对而非相邻摆放时不得匹配");

        final FakePlayer player = newPlayer(helper, "disorder-star-user", new Vec3(1.5, 1, 1.5));
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, baseStar.copy());
            final var first = player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(first.getResult().consumesAction(), "手持无序之星右键应成功获得无序珍珠");
            helper.assertTrue(player.getInventory().countItem(TheKerllos.DISORDER_PEARL.get()) == 1
                            && player.getMainHandItem().getCount() == 1,
                    "无序之星应无条件发放 1 枚无序珍珠且不消耗本体");
            helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_STAR.get()),
                    "使用无序之星后必须进入 60 秒冷却");
            final var blocked = player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(blocked.getResult().consumesAction(), "冷却期间不得再次发放无序珍珠");

            // 创造引力法杖可重置无序之星 60 秒冷却。
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get()));
            player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertFalse(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_STAR.get()),
                    "创造引力法杖右键必须能重置无序之星的冷却");

            // 核对精确 1200 刻（60 秒）冷却时长。
            player.setItemInHand(InteractionHand.MAIN_HAND, baseStar.copy());
            player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            for (int t = 0; t < DisorderStarItem.COOLDOWN_TICKS - 1; t++) {
                player.getCooldowns().tick();
            }
            helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_STAR.get()),
                    "第 1199 刻仍应处于冷却中");
            player.getCooldowns().tick();
            helper.assertFalse(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_STAR.get()),
                    "第 1200 刻（60 秒）后必须解除冷却");
        } finally {
            player.discard();
        }
    }

    private static void checkManaGatheringCrystalCraftingAndPersistence(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipeOpt = level.getRecipeManager()
                .byKey(new ResourceLocation(TheKerllos.MODID, "mana_gathering_crystal"));
        helper.assertTrue(recipeOpt.isPresent(), "必须注册聚魔水晶工作台配方（一圈玻璃围住无序之星）");

        final CraftingContainer grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(final Player p, final int idx) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final Player p) {
                return true;
            }
        }, 3, 3);
        final ItemStack star = RitualRecipe.DISORDER_STAR.baseResult();
        for (int i = 0; i < 9; i++) {
            grid.setItem(i, i == 4 ? star.copy() : new ItemStack(Items.GLASS));
        }
        final var matched = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
        helper.assertTrue(matched.isPresent(), "8 块玻璃围住 1 枚无序之星必须匹配聚魔水晶配方");
        final ItemStack crafted = matched.get().assemble(grid, level.registryAccess());
        helper.assertTrue(crafted.is(TheKerllos.MANA_GATHERING_CRYSTAL_ITEM.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(crafted), ManaAttribute.MANA1) == 3100
                        && ManaStorage.get(ManaStorage.peekItemTag(crafted), ManaAttribute.MANA2) == 8000,
                "聚魔水晶工作台合成必须守恒继承无序之星的全部魔力");

        // 任意方块（如泥土）上方直接放置无底座聚魔水晶，验证放置/克隆/挖回魔力全周期守恒。
        final BlockPos support = new BlockPos(1, 1, 1);
        final BlockPos crystalPos = support.above();
        helper.setBlock(support, Blocks.DIRT);
        final BlockState state = TheKerllos.MANA_GATHERING_CRYSTAL.get().defaultBlockState();
        helper.assertTrue(state.canSurvive(level, helper.absolutePos(crystalPos)),
                "无底座聚魔水晶在任意方块上都应可放置");
        helper.setBlock(crystalPos, state);
        final BlockPos absPos = helper.absolutePos(crystalPos);
        TheKerllos.MANA_GATHERING_CRYSTAL.get().setPlacedBy(level, absPos, state, null, crafted);
        final var be = level.getBlockEntity(absPos);
        helper.assertTrue(be instanceof ManaGatheringCrystalBlock.CrystalEntity,
                "聚魔水晶放置后必须生成轻量方块实体");
        final ItemStack cloned = state.getBlock().getCloneItemStack(level, absPos, state);
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(cloned), ManaAttribute.MANA1) == 3100
                        && ManaStorage.get(ManaStorage.peekItemTag(cloned), ManaAttribute.MANA2) == 8000,
                "中键克隆聚魔水晶必须完整保留魔力");

        final var lootTable = level.getServer().getLootData().getLootTable(state.getBlock().getLootTable());
        final LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.BLOCK_STATE, state)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(absPos))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_PICKAXE))
                .withParameter(LootContextParams.BLOCK_ENTITY, be)
                .create(LootContextParamSets.BLOCK);
        final List<ItemStack> drops = lootTable.getRandomItems(params, 1L);
        helper.assertTrue(drops.size() == 1
                        && drops.get(0).is(TheKerllos.MANA_GATHERING_CRYSTAL_ITEM.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(drops.get(0)), ManaAttribute.MANA1) == 3100
                        && ManaStorage.get(ManaStorage.peekItemTag(drops.get(0)), ManaAttribute.MANA2) == 8000,
                "挖掘聚魔水晶必须掉落本体并完整保留魔力");
    }

    @GameTest(template = "compact_arena", timeoutTicks = 130)
    public static void disorderPearlTeleportsThenRecallsAfterFiveSeconds(final GameTestHelper helper) {
        final float[] fallDamageTaken = {0.0F};
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "disorder-pearl-user")) {
            @Override
            public boolean hurt(final net.minecraft.world.damagesource.DamageSource source, final float amount) {
                if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) {
                    fallDamageTaken[0] += amount;
                    setHealth(Math.max(1.0F, getHealth() - amount));
                    return true;
                }
                return super.hurt(source, amount);
            }
        };
        final Vec3 origin = helper.absoluteVec(new Vec3(1.5, 2.0, 1.5));
        player.setPos(origin.x, origin.y, origin.z);
        player.setNoGravity(true);
        final Vec3 target = helper.absoluteVec(new Vec3(3.5, 2.0, 3.5));

        final ThrownDisorderPearl pearl = new ThrownDisorderPearl(helper.getLevel(), player);
        pearl.setPos(target.x, target.y, target.z);
        helper.getLevel().addFreshEntity(pearl);
        // 模拟珍珠命中落点
        pearl.onHit(new BlockHitResult(target, net.minecraft.core.Direction.UP,
                BlockPos.containing(target), false));

        helper.assertTrue(player.position().distanceTo(target) < 0.2D,
                "无序珍珠落地应立即将使用者传送至落点，实际 " + player.position());
        helper.assertTrue(Math.abs(fallDamageTaken[0] - 5.0F) < 1e-4F && player.getHealth() < 20.0F,
                "无序珍珠落地应同原版末影珍珠扣除 5 点摔落伤害，实际=" + fallDamageTaken[0]);
        helper.assertTrue(DisorderPearlRecallManager.hasPending(player.getUUID()),
                "传送成功后必须登记 5 秒回溯任务");
        helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_PEARL.get()),
                "落地触发回溯等待时，无序珍珠冷却必须同步对齐 5 秒（100 刻）");
        for (int t = 0; t < DisorderPearlRecallManager.RECALL_DELAY_TICKS - 1; t++) {
            player.getCooldowns().tick();
        }
        helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_PEARL.get()),
                "第 99 刻无序珍珠仍须处于冷却中");
        player.getCooldowns().tick();
        helper.assertFalse(player.getCooldowns().isOnCooldown(TheKerllos.DISORDER_PEARL.get()),
                "第 100 刻（与二次传送等待时长一致）无序珍珠冷却必须刚好结束");

        // 同时验证直接投掷也写入 100 刻冷却，且 P1-3 回归：二次落地不得覆写最早原点、下线重登保留待回溯。
        final FakePlayer thrower = newPlayer(helper, "disorder-pearl-thrower", new Vec3(2.5, 2.0, 2.5));
        try {
            thrower.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.DISORDER_PEARL.get(), 2));
            thrower.getMainHandItem().use(helper.getLevel(), thrower, InteractionHand.MAIN_HAND);
            for (int t = 0; t < DisorderPearlRecallManager.RECALL_DELAY_TICKS - 1; t++) {
                thrower.getCooldowns().tick();
            }
            helper.assertTrue(thrower.getCooldowns().isOnCooldown(TheKerllos.DISORDER_PEARL.get()),
                    "投掷无序珍珠后第 99 刻仍须处于冷却中");
            thrower.getCooldowns().tick();
            helper.assertFalse(thrower.getCooldowns().isOnCooldown(TheKerllos.DISORDER_PEARL.get()),
                    "投掷无序珍珠后第 100 刻冷却必须解除");
            final Vec3 firstOrigin = new Vec3(2.5, 2.0, 2.5);
            final Vec3 spoofOrigin = new Vec3(9.5, 2.0, 9.5);
            DisorderPearlRecallManager.schedule(thrower, helper.getLevel().dimension(), firstOrigin, 0F, 0F);
            DisorderPearlRecallManager.schedule(thrower, helper.getLevel().dimension(), spoofOrigin, 0F, 0F);
            DisorderPearlRecallManager.onLogout(thrower);
            helper.assertFalse(DisorderPearlRecallManager.hasPending(thrower.getUUID()),
                    "下线后内存待回溯应挂起至持久化标签");
            DisorderPearlRecallManager.onLogin(thrower);
            helper.assertTrue(DisorderPearlRecallManager.hasPending(thrower.getUUID()),
                    "重登录后必须恢复未完成的 5 秒强制回溯");
            final var savedRecall = thrower.getPersistentData().getCompound("thekerllos:disorder_pearl_recall");
            helper.assertTrue(Math.abs(savedRecall.getDouble("X") - firstOrigin.x) < 1e-4D,
                    "后续高抛珍珠落地不得覆写最早的初始回溯原点");
            DisorderPearlRecallManager.cancel(thrower);
        } finally {
            thrower.discard();
        }

        // 第 80 刻（4 秒）尚未回溯，仍在落点附近
        helper.runAfterDelay(80, () -> helper.assertTrue(player.position().distanceTo(target) < 0.5D
                        && DisorderPearlRecallManager.hasPending(player.getUUID()),
                "4 秒时不得提前回溯"));

        // 第 105 刻（>5 秒）必须已被传回初始位置
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(player.position().distanceTo(origin) < 0.2D
                            && !DisorderPearlRecallManager.hasPending(player.getUUID()),
                    "传送成功 5 秒后必须将使用者传回初始位置，期望=" + origin + " 实际=" + player.position());
            player.discard();
            helper.succeed();
        });
    }
}
