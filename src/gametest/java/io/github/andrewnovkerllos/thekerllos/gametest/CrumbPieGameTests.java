// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.CrumbEffects;
import io.github.andrewnovkerllos.thekerllos.item.CrumbPieItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 屑派、切块屑派、屑脆/眩晕效果、铁砧修补与魔力值动态悬浮窗回归测试。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class CrumbPieGameTests {
    private CrumbPieGameTests() {
    }

    private static CraftingContainer grid() {
        return new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(final Player player, final int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final Player player) {
                return true;
            }
        }, 3, 3);
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name, final Vec3 rel) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        final Vec3 abs = helper.absoluteVec(rel);
        player.setPos(abs.x, abs.y, abs.z);
        player.setNoGravity(true);
        return player;
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void crumbPieSuite(final GameTestHelper helper) {
        checkCrumbPieAndSliceRecipesAndProperties(helper);
        checkCrumbPieEatingManaPulseCooldownAndExhaustion(helper);
        checkCrumbFragileScalesDamageWithSameDamageType(helper);
        checkCrumbPieAnvilRepairUsesExact35PerCrumb(helper);
        checkDynamicManaTooltipCoversAllManaWeapons(helper);
        helper.succeed();
    }

    private static void checkCrumbPieAndSliceRecipesAndProperties(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var input = grid();
        final var slice = TheKerllos.BRAVE_FRUIT_SLICE.get();
        final var crumb = TheKerllos.FRUIT_CRUMB.get();
        final var items = List.of(
                slice, Items.SUGAR, slice,
                crumb, slice, crumb,
                Items.APPLE, Items.NETHER_STAR, Items.APPLE);
        for (int i = 0; i < items.size(); i++) {
            input.setItem(i, new ItemStack(items.get(i)));
        }
        final var pieRecipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        final ItemStack pie = pieRecipe.assemble(input, level.registryAccess());
        helper.assertTrue("thekerllos:xie_pie".equals(
                        String.valueOf(ForgeRegistries.ITEMS.getKey(TheKerllos.CRUMB_PIE.get())))
                        && "thekerllos:xie_pie_slice".equals(
                        String.valueOf(ForgeRegistries.ITEMS.getKey(TheKerllos.CRUMB_PIE_SLICE.get()))),
                "屑派与切块屑派物品注册 ID 必须为 thekerllos:xie_pie 与 thekerllos:xie_pie_slice");
        helper.assertTrue(pie.is(TheKerllos.CRUMB_PIE.get())
                        && pie.getMaxDamage() == 114
                        && CrumbPieItem.remaining(pie) == 114
                        && pie.getMaxStackSize() == 1,
                "屑派合成产物与 114 耐久默认值错误");

        // 表层悬浮窗必须包含「！？爆馅？！」。
        final List<Component> hover = new ArrayList<>();
        pie.getItem().appendHoverText(pie, level, hover, TooltipFlag.Default.NORMAL);
        helper.assertTrue(hover.stream().anyMatch(line -> line.getString().equals("！？爆馅？！")),
                "屑派表层 tooltip 必须包含「！？爆馅？！」");

        // 1 个屑派直接合成 4 个切块屑派，且切块屑派不可食用。
        final var sliceInput = grid();
        ManaStorage.set(ManaStorage.itemTag(pie), ManaAttribute.MANA1, 40);
        sliceInput.setItem(0, pie);
        final var sliceRecipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, sliceInput, level).orElseThrow();
        final ItemStack sliced = sliceRecipe.assemble(sliceInput, level.registryAccess());
        helper.assertTrue(sliced.is(TheKerllos.CRUMB_PIE_SLICE.get()) && sliced.getCount() == 4,
                "1 个屑派必须直接合成 4 个切块屑派");
        helper.assertTrue(!sliced.isEdible() && sliced.getFoodProperties(null) == null,
                "切块屑派必须不可食用");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(sliced), ManaAttribute.MANA1) == 10,
                "切块屑派合成应按魔力守恒均分魔力");
    }

    private static void checkCrumbPieEatingManaPulseCooldownAndExhaustion(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final FakePlayer player = newPlayer(helper, "crumb-pie-eater", new Vec3(3.5, 2, 3.5));
        final Zombie hostile = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(5.5, 2, 3.5));
        final Pig friendly = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 3.5));
        try {
            // 1) 本源魔力不足时：仅恢复 8 饱食度与 6 饱和度，不击退也不施加减益。
            ManaStorage.set(ManaStorage.playerMaxTag(player), ManaAttribute.MANA1, 200);
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 30);
            player.getFoodData().setFoodLevel(4);
            player.getFoodData().setSaturation(0.0F);

            ItemStack pie = new ItemStack(TheKerllos.CRUMB_PIE.get());
            final double hostileStartX = hostile.getX();
            pie = pie.finishUsingItem(level, player);
            helper.assertTrue(player.getFoodData().getFoodLevel() == 12
                            && Math.abs(player.getFoodData().getSaturationLevel() - 6.0F) < 0.01F,
                    "每次食用屑派必须恢复 8 饱食度与 6 饱和度");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 30,
                    "本源魔力不足时不得扣除魔力");
            helper.assertTrue(!hostile.hasEffect(CrumbEffects.STUN.get())
                            && !hostile.hasEffect(MobEffects.WEAKNESS)
                            && !hostile.hasEffect(CrumbEffects.CRUMB_FRAGILE.get()),
                    "本源魔力不足时不得触发击退或减益");
            helper.assertTrue(CrumbPieItem.remaining(pie) == 113, "食用 1 次后应扣除 1 点耐久");
            helper.assertTrue(player.getCooldowns().isOnCooldown(TheKerllos.CRUMB_PIE.get()),
                    "食用后必须进入 10 秒冷却");
            player.setItemInHand(InteractionHand.MAIN_HAND, pie);
            helper.assertTrue(!pie.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "冷却期间不得再次食用屑派");

            // 2) 本源魔力充足时：消耗 50 点本源，击退周围敌对生物并施加 4s 眩晕、10s 虚弱 II 与屑脆 II。
            player.getCooldowns().removeCooldown(TheKerllos.CRUMB_PIE.get());
            ManaStorage.set(ManaStorage.playerTag(player), ManaAttribute.MANA1, 120);
            pie = pie.finishUsingItem(level, player);
            helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(player), ManaAttribute.MANA1) == 70,
                    "本源充足时应消耗 50 点本源魔力");
            helper.assertTrue(hostile.getDeltaMovement().x > 0.1D || hostile.getX() > hostileStartX,
                    "本源充足时应击退周围敌对生物");
            final MobEffectInstance stun = hostile.getEffect(CrumbEffects.STUN.get());
            final MobEffectInstance weakness = hostile.getEffect(MobEffects.WEAKNESS);
            final MobEffectInstance fragile = hostile.getEffect(CrumbEffects.CRUMB_FRAGILE.get());
            helper.assertTrue(stun != null && stun.getDuration() == 80, "敌对生物应获得 4 秒眩晕");
            helper.assertTrue(weakness != null && weakness.getDuration() == 200 && weakness.getAmplifier() == 1,
                    "敌对生物应获得 10 秒虚弱 II");
            helper.assertTrue(fragile != null && fragile.getDuration() == 200 && fragile.getAmplifier() == 1,
                    "敌对生物应获得 10 秒屑脆 II");
            helper.assertTrue(!friendly.hasEffect(CrumbEffects.STUN.get())
                            && !friendly.hasEffect(CrumbEffects.CRUMB_FRAGILE.get()),
                    "非敌对生物不得受到屑派负面效果影响");

            // 眩晕期间移速归零且无法发起攻击。
            helper.assertTrue(hostile.getAttributeValue(Attributes.MOVEMENT_SPEED) < 0.001D,
                    "眩晕生物移动速度必须归零");
            final float beforeAttack = friendly.getHealth();
            friendly.hurt(level.damageSources().mobAttack(hostile), 4.0F);
            helper.assertTrue(friendly.getHealth() == beforeAttack, "眩晕中的生物不得造成主动攻击伤害");

            // 3) 创造模式不扣耐久，生存模式第 114 次耗尽销毁。
            player.setGameMode(GameType.CREATIVE);
            final int beforeCreative = CrumbPieItem.remaining(pie);
            pie = pie.finishUsingItem(level, player);
            helper.assertTrue(CrumbPieItem.remaining(pie) == beforeCreative, "创造模式不得消耗屑派耐久");

            player.setGameMode(GameType.SURVIVAL);
            pie.setDamageValue(113);
            final ItemStack finished = pie.finishUsingItem(level, player);
            helper.assertTrue(finished.isEmpty(), "第 114 次食用后屑派应耗尽");
        } finally {
            hostile.discard();
            friendly.discard();
            player.discard();
        }
    }

    private static void checkCrumbFragileScalesDamageWithSameDamageType(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final Pig target = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2, 2.5));
        final List<DamageSource> seenSources = new ArrayList<>();
        final List<Float> seenAmounts = new ArrayList<>();
        final Object listener = new Object() {
            @SubscribeEvent
            public void onDamage(final LivingDamageEvent event) {
                if (event.getEntity() == target) {
                    seenSources.add(event.getSource());
                    seenAmounts.add(event.getAmount());
                }
            }
        };
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0D);
            target.setHealth(200.0F);

            // I 级（+15%），火焰伤害类型保持一致。
            target.addEffect(new MobEffectInstance(CrumbEffects.CRUMB_FRAGILE.get(), 200, 0));
            final DamageSource fireSource = level.damageSources().onFire();
            target.hurt(fireSource, 10.0F);
            helper.assertTrue(seenAmounts.size() == 1 && Math.abs(seenAmounts.get(0) - 11.5F) < 0.01F,
                    "屑脆 I 应使伤害提高 15%（10 -> 11.5）");
            helper.assertTrue(seenSources.get(0).typeHolder().equals(fireSource.typeHolder()),
                    "增伤后的伤害类型必须与原火焰伤害类型一致");

            // II 级（+25%），魔法伤害类型保持一致。
            target.invulnerableTime = 0;
            target.addEffect(new MobEffectInstance(CrumbEffects.CRUMB_FRAGILE.get(), 200, 1));
            final DamageSource magicSource = level.damageSources().magic();
            target.hurt(magicSource, 20.0F);
            helper.assertTrue(seenAmounts.size() == 2 && Math.abs(seenAmounts.get(1) - 25.0F) < 0.01F,
                    "屑脆 II 应使伤害提高 25%（20 -> 25）");
            helper.assertTrue(seenSources.get(1).typeHolder().equals(magicSource.typeHolder()),
                    "增伤后的伤害类型必须与原魔法伤害类型一致");

            // III 级（+35%），摔落伤害类型保持一致。
            target.invulnerableTime = 0;
            target.addEffect(new MobEffectInstance(CrumbEffects.CRUMB_FRAGILE.get(), 200, 2));
            final DamageSource fallSource = level.damageSources().fall();
            target.hurt(fallSource, 10.0F);
            helper.assertTrue(seenAmounts.size() == 3 && Math.abs(seenAmounts.get(2) - 13.5F) < 0.01F,
                    "屑脆 III 应使伤害提高 35%（10 -> 13.5）");
            helper.assertTrue(seenSources.get(2).typeHolder().equals(fallSource.typeHolder()),
                    "增伤后的伤害类型必须与原摔落伤害类型一致");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            target.discard();
        }
    }

    private static void checkCrumbPieAnvilRepairUsesExact35PerCrumb(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "anvil-tester", new Vec3(0.5, 1, 0.5));
        try {
            final ItemStack pie = new ItemStack(TheKerllos.CRUMB_PIE.get());
            ManaStorage.set(ManaStorage.itemTag(pie), ManaAttribute.MANA1, 88);
            pie.setDamageValue(80);

            // 1 个果屑精确修复 35 点耐久（80 -> 45）。
            final AnvilUpdateEvent oneCrumb = new AnvilUpdateEvent(
                    pie.copy(), new ItemStack(TheKerllos.FRUIT_CRUMB.get(), 1), "", 0, player);
            MinecraftForge.EVENT_BUS.post(oneCrumb);
            helper.assertTrue(!oneCrumb.getOutput().isEmpty()
                            && oneCrumb.getOutput().getDamageValue() == 45
                            && oneCrumb.getMaterialCost() == 1,
                    "铁砧 1 个果屑必须精确恢复 35 点耐久");
            helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(oneCrumb.getOutput()), ManaAttribute.MANA1) == 88,
                    "铁砧修补后必须保留屑派原有魔力 NBT");

            // 5 个果屑修 80 点损毁时，仅消耗 3 个果屑（3×35=105 >= 80）并回满耐久。
            final AnvilUpdateEvent manyCrumbs = new AnvilUpdateEvent(
                    pie.copy(), new ItemStack(TheKerllos.FRUIT_CRUMB.get(), 5), "", 0, player);
            MinecraftForge.EVENT_BUS.post(manyCrumbs);
            helper.assertTrue(!manyCrumbs.getOutput().isEmpty()
                            && manyCrumbs.getOutput().getDamageValue() == 0
                            && manyCrumbs.getMaterialCost() == 3,
                    "铁砧修满 80 损毁应仅消耗 3 个果屑并修至满耐久");

            pie.setDamageValue(113);
            pie.setRepairCost(39);
            var costly = new AnvilUpdateEvent(pie, new ItemStack(TheKerllos.FRUIT_CRUMB.get(), 4), "新名字", 0, player);
            MinecraftForge.EVENT_BUS.post(costly);
            helper.assertTrue(costly.getCost() == 39 && costly.getMaterialCost() == 4
                    && !costly.getOutput().isEmpty() && costly.getOutput().getBaseRepairCost() == 34
                    && costly.getOutput().getDamageValue() == 0, "旧高惩罚屑派修满并改名不应超过 39 级");

            // 满耐久时不触发修补。
            final AnvilUpdateEvent fullPie = new AnvilUpdateEvent(
                    new ItemStack(TheKerllos.CRUMB_PIE.get()), new ItemStack(TheKerllos.FRUIT_CRUMB.get(), 2), "", 0, player);
            MinecraftForge.EVENT_BUS.post(fullPie);
            helper.assertTrue(fullPie.getOutput().isEmpty(), "满耐久屑派不应触发铁砧果屑修补");
        } finally {
            player.discard();
        }
    }

    private static void checkDynamicManaTooltipCoversAllManaWeapons(final GameTestHelper helper) {
        // 所有带魔力的模组与原版武器均应启用动态流光边框，非武器材料不启用。
        for (final ItemStack weapon : List.of(
                new ItemStack(TheKerllos.KERLLOS_BLADE.get()),
                new ItemStack(TheKerllos.VOID_BLADE.get()),
                new ItemStack(TheKerllos.TIDAL_OATH.get()),
                new ItemStack(TheKerllos.WIND_PERCH_BOW.get()),
                new ItemStack(TheKerllos.FATE_CROSSBOW.get()),
                new ItemStack(TheKerllos.HEART_OF_ANCIENT_PLANTS.get()),
                new ItemStack(Items.DIAMOND_SWORD),
                new ItemStack(Items.BOW),
                new ItemStack(Items.CROSSBOW),
                new ItemStack(Items.NETHERITE_AXE),
                new ItemStack(Items.TRIDENT))) {
            helper.assertTrue(ManaTooltipText.isManaFrameWeapon(weapon),
                    "武器 " + weapon.getItem() + " 必须启用魔力值动态边框特效");
        }
        helper.assertTrue(!ManaTooltipText.isManaFrameWeapon(new ItemStack(TheKerllos.ICE_SHARD.get()))
                        && !ManaTooltipText.isManaFrameWeapon(new ItemStack(TheKerllos.CRUMB_PIE_SLICE.get())),
                "普通材料不应启用武器动态边框");

        final CompoundTag tag = new CompoundTag();
        ManaStorage.set(tag, ManaAttribute.MANA1, 100);
        ManaStorage.set(tag, ManaAttribute.MANA2, 50);
        ManaStorage.set(tag, ManaAttribute.MANA4, 25);

        final List<Component> hidden = ManaTooltipText.buildAnimatedLines(tag, false, 0L);
        helper.assertTrue(hidden.size() == 2
                        && hidden.get(0).getString().equals("本源之力:100")
                        && hidden.get(1).getString().equals("虚无之力:50"),
                "未解锁第四态时动态魔力行必须隐藏第四态并保留准确文本");

        final List<Component> t0 = ManaTooltipText.buildAnimatedLines(tag, true, 0L);
        final List<Component> t1 = ManaTooltipText.buildAnimatedLines(tag, true, 900L);
        helper.assertTrue(t0.size() == 3 && t0.get(2).getString().equals("第四态之力:25"),
                "解锁第四态后动态魔力行应包含第四态文本");
        final TextColor c0 = t0.get(0).getSiblings().get(0).getStyle().getColor();
        final TextColor c1 = t1.get(0).getSiblings().get(0).getStyle().getColor();
        helper.assertTrue(c0 != null && c1 != null && c0.getValue() != c1.getValue(),
                "动态魔力文本在不同时间戳下应产生颜色流光变化");
        helper.assertTrue(t0.get(0).getSiblings().stream().allMatch(s -> s.getStyle().isBold()),
                "动态魔力文本所有字符均应保持加粗");
        helper.assertTrue(ManaTooltipText.buildAnimatedLines(new CompoundTag(), true, 0L).isEmpty(),
                "无魔力物品不得生成动态魔力行");
    }
}
