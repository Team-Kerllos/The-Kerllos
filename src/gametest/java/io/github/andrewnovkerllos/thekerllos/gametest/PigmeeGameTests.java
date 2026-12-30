// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.pigmee.FlyingPigmeeHandler;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeEquipment;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFlightSpeed;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlock;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeWingActivation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * 猪咪方块与猪蜻蜓 / 飞天猪咪回归测试：
 * 覆盖放置与碰撞箱、空手右键原地旋转、头盔槽穿戴与头顶旋转配置开关、
 * 木棍翅膀安装、高空坠落试炼（成功与中断边界）及飞天猪咪权限与 1/4 限速。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class PigmeeGameTests {
    private PigmeeGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name, final Vec3 rel) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        final Vec3 abs = helper.absoluteVec(rel);
        player.setPos(abs.x, abs.y, abs.z);
        player.setNoGravity(true);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void pigmeePlacementSpinAndWearSuite(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos relPos = new BlockPos(1, 2, 1);
        final BlockPos absPos = helper.absolutePos(relPos);

        // 1. 头盔槽穿戴能力与碰撞箱贴合模型
        for (final ItemStack stack : new ItemStack[]{
                new ItemStack(PigmeeRegistry.PIGMEE_FUMO_ITEM.get()),
                new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get()),
                new ItemStack(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get())
        }) {
            final Equipable eq = Equipable.get(stack);
            if (eq == null || eq.getEquipmentSlot() != EquipmentSlot.HEAD) {
                helper.fail("猪咪物品必须支持原版头盔槽穿戴: " + stack.getItem());
            }
        }

        final BlockState north = PigmeeRegistry.PIGMEE_FUMO.get().defaultBlockState()
                .setValue(PigmeeFumoBlock.FACING, Direction.NORTH);
        final BlockState east = north.setValue(PigmeeFumoBlock.FACING, Direction.EAST);
        final VoxelShape northShape = north.getShape(level, absPos);
        final VoxelShape eastShape = east.getShape(level, absPos);
        if (northShape.bounds().getXsize() >= 0.99d || northShape.equals(eastShape)) {
            helper.fail("猪咪碰撞箱应贴合模型且随朝向旋转");
        }

        // 2. 放置、空手右键切换原地旋转、手持物品右键不触发旋转
        level.setBlock(absPos, north, Block.UPDATE_ALL);
        if (!(level.getBlockEntity(absPos) instanceof PigmeeFumoBlockEntity fumo)) {
            helper.fail("放置猪咪后未创建 PigmeeFumoBlockEntity");
            return;
        }
        final FakePlayer player = newPlayer(helper, "pigmee_spinner", new Vec3(1.5, 2.0, 2.5));
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.NORTH, absPos, false);

        // 手持物品右键不切换旋转
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        final InteractionResult heldRes = north.use(level, player, InteractionHand.MAIN_HAND, hit);
        if (heldRes != InteractionResult.PASS || fumo.isSpinning()) {
            helper.fail("手持非空物品右键不应切换猪咪旋转状态");
        }

        // 空手右键开启旋转
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        final InteractionResult emptyRes = north.use(level, player, InteractionHand.MAIN_HAND, hit);
        if (!emptyRes.consumesAction() || !fumo.isSpinning()) {
            helper.fail("空手右键应开启猪咪原地旋转");
        }

        // 3. NBT 持久化与 getUpdateTag 全字段同步
        fumo.setCustomName(Component.literal("凯尔洛斯小猪"));
        final CompoundTag saved = fumo.saveWithFullMetadata();
        final PigmeeFumoBlockEntity reloaded = new PigmeeFumoBlockEntity(absPos, north);
        reloaded.load(saved);
        if (!reloaded.isSpinning() || reloaded.getCustomName() == null
                || !"凯尔洛斯小猪".equals(reloaded.getCustomName().getString())) {
            helper.fail("猪咪旋转状态与自定义名称 NBT 重载不一致");
        }

        // 再次空手右键停止旋转并清空名称，验证 getUpdateTag 显式写出
        north.use(level, player, InteractionHand.MAIN_HAND, hit);
        fumo.setCustomName(null);
        final CompoundTag syncTag = fumo.getUpdateTag();
        if (fumo.isSpinning() || syncTag.getBoolean("Spinning") || !syncTag.getString("CustomName").isEmpty()) {
            helper.fail("停转与清名后 getUpdateTag 应显式同步关闭与空名称");
        }

        // 4. 头顶猪咪旋转（猪蜻蜓）开关切换与复原
        final boolean initialHeadSpin = TheKerllosConfig.headPigmeeSpin();
        final boolean toggled = TheKerllosConfig.toggleHeadPigmeeSpin();
        if (toggled == initialHeadSpin || TheKerllosConfig.headPigmeeSpin() != toggled) {
            helper.fail("头顶猪咪旋转配置开关未正确切换");
        }
        TheKerllosConfig.toggleHeadPigmeeSpin();
        if (TheKerllosConfig.headPigmeeSpin() != initialHeadSpin) {
            helper.fail("头顶猪咪旋转配置开关未能正确还原");
        }

        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void woodenWingsAttachmentPreservesState(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos absPos = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockState placed = PigmeeRegistry.PIGMEE_FUMO.get().defaultBlockState()
                .setValue(PigmeeFumoBlock.FACING, Direction.WEST)
                .setValue(PigmeeFumoBlock.WATERLOGGED, true);
        level.setBlock(absPos, placed, Block.UPDATE_ALL);
        final PigmeeFumoBlockEntity fumo = (PigmeeFumoBlockEntity) level.getBlockEntity(absPos);
        if (fumo == null) {
            helper.fail("缺少猪咪方块实体");
            return;
        }
        fumo.setCustomName(Component.literal("带翅膀的小猪"));
        fumo.setSpinning(true);

        final FakePlayer player = newPlayer(helper, "pigmee_winger", new Vec3(1.5, 2.0, 2.5));
        final ItemStack wings = new ItemStack(PigmeeRegistry.WOODEN_PIGMEE_WINGS.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, wings);
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        final UseOnContext ctx = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);

        final InteractionResult res = wings.getItem().onItemUseFirst(wings, ctx);
        final BlockState after = level.getBlockState(absPos);
        if (res != InteractionResult.CONSUME || !after.is(PigmeeRegistry.WINGED_PIGMEE_FUMO.get())) {
            helper.fail("木棍翅膀右键普通猪咪应转化为装着木棍翅膀的猪咪");
        }
        if (after.getValue(PigmeeFumoBlock.FACING) != Direction.WEST
                || !after.getValue(PigmeeFumoBlock.WATERLOGGED)) {
            helper.fail("装翅后应保留原朝向与含水状态");
        }
        if (wings.getCount() != 1) {
            helper.fail("生存模式下安装木棍翅膀应消耗 1 个，当前剩余: " + wings.getCount());
        }
        if (!(level.getBlockEntity(absPos) instanceof PigmeeFumoBlockEntity wingedBe)
                || !wingedBe.isSpinning()
                || wingedBe.getCustomName() == null
                || !"带翅膀的小猪".equals(wingedBe.getCustomName().getString())) {
            helper.fail("装翅后应保留旋转状态与自定义名称");
        }

        // 对已经装翅的猪咪再次使用木棍翅膀不应重复消耗
        final InteractionResult second = wings.getItem().onItemUseFirst(wings, ctx);
        if (second != InteractionResult.PASS || wings.getCount() != 1) {
            helper.fail("对已装翅猪咪重复使用木棍翅膀应返回 PASS 且不消耗");
        }

        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void wingDropTrialActivationAndInterrupts(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final FakePlayer player = newPlayer(helper, "pigmee_trialer", new Vec3(1.5, 2.0, 1.5));
        final double x = helper.absolutePos(new BlockPos(1, 2, 1)).getX() + 0.5d;
        final double z = helper.absolutePos(new BlockPos(1, 2, 1)).getZ() + 0.5d;
        final double topY = level.getMaxBuildHeight() - 1.0d;
        final double bottomY = level.getMinBuildHeight() + 1.0d;

        // 1. 低高度丢出不启动试炼
        final ItemEntity lowDrop = new ItemEntity(level, x, 100.0d, z,
                new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get()));
        if (PigmeeWingActivation.startTrialIfEligible(lowDrop, player)
                || PigmeeWingActivation.hasActiveTrial(lowDrop)) {
            helper.fail("低于建筑上限丢出不应启动高空坠落试炼");
        }

        // 2. 高空启动后被传送（moveTo）立即中断试炼
        final ItemEntity teleported = new ItemEntity(level, x, topY, z,
                new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get()));
        if (!PigmeeWingActivation.startTrialIfEligible(teleported, player)
                || !PigmeeWingActivation.hasActiveTrial(teleported)) {
            helper.fail("建筑上限丢出单个装翅猪咪应启动试炼");
        }
        teleported.moveTo(x, topY - 10.0d, z, 0.0f, 0.0f);
        if (PigmeeWingActivation.hasActiveTrial(teleported)) {
            helper.fail("试炼期间发生传送应立即取消试炼");
        }

        // 3. 中途落地立即中断试炼
        final ItemEntity grounded = new ItemEntity(level, x, topY, z,
                new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get()));
        if (!PigmeeWingActivation.startTrialIfEligible(grounded, player)) {
            helper.fail("高空掉落物应启动试炼（落地中断用例）");
        }
        grounded.setPosRaw(x, topY - 4.0d, z);
        grounded.setOnGround(true);
        PigmeeWingActivation.onItemTick(grounded);
        if (PigmeeWingActivation.hasActiveTrial(grounded)) {
            helper.fail("试炼途中落地停下应立即取消试炼");
        }

        // 4. 连续平稳下落至最底层激活为飞天猪咪（离线悬停保护 + 上线交付返还，保留自定义名称）
        final ItemStack namedWinged = new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get());
        namedWinged.setHoverName(Component.literal("飞天小猪"));
        final ItemEntity falling = new ItemEntity(level, x, topY, z, namedWinged);
        falling.setNoGravity(true);
        level.addFreshEntity(falling);
        if (!PigmeeWingActivation.startTrialIfEligible(falling, player)) {
            helper.fail("高空掉落物应成功进入试炼");
        }

        // 按每刻不超过 8 格（距离平方 <= 64）连续下落至底界，直接经 onItemTick 推进验证
        double curY = topY;
        while (curY > bottomY) {
            curY = Math.max(bottomY, curY - 7.5d);
            falling.setPosRaw(x, curY, z);
            falling.setOnGround(false);
            PigmeeWingActivation.onItemTick(falling);
        }

        // FakePlayer 不在 PlayerList 中，此时应先处于离线保护悬停态并已完成转化为飞天猪咪
        if (!falling.getItem().is(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get())
                || !falling.isNoGravity()
                || !falling.isInvulnerable()) {
            helper.fail("抵达世界最底层后应立即转化为无敌悬停的飞天猪咪");
        }
        if (!PigmeeWingActivation.deliverCompletedTrial(falling, player) || !falling.isRemoved()) {
            helper.fail("玩家在线后应完成交付并销毁原掉落物实体");
        }
        boolean receivedFlying = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            final ItemStack inv = player.getInventory().getItem(i);
            if (inv.is(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get())
                    && inv.hasCustomHoverName()
                    && "飞天小猪".equals(inv.getHoverName().getString())) {
                receivedFlying = true;
                break;
            }
        }
        if (!receivedFlying) {
            helper.fail("玩家背包未收到激活后且保留名称的飞天猪咪");
        }

        helper.succeed();
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void flyingPigmeeFlightPermissionAndQuarterSpeed(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "pigmee_flier", new Vec3(1.5, 2.0, 1.5));

        // 1. 普通猪咪与装翅猪咪佩戴不授予飞行
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(PigmeeRegistry.PIGMEE_FUMO_ITEM.get()));
        FlyingPigmeeHandler.syncPlayerFlight(player);
        if (player.getAbilities().mayfly || PigmeeEquipment.isWearingFlyingPigmee(player)) {
            helper.fail("佩戴普通猪咪不应授予飞行能力");
        }
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(PigmeeRegistry.WINGED_PIGMEE_FUMO_ITEM.get()));
        FlyingPigmeeHandler.syncPlayerFlight(player);
        if (player.getAbilities().mayfly) {
            helper.fail("佩戴未激活的装翅猪咪不应授予飞行能力");
        }

        // 2. 佩戴飞天猪咪授予飞行且速度缩为 1/4
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get()));
        FlyingPigmeeHandler.syncPlayerFlight(player);
        if (!player.getAbilities().mayfly) {
            helper.fail("佩戴飞天猪咪应授予生存飞行能力");
        }
        player.getAbilities().flying = true;
        final float baseSpeed = player.getAbilities().getFlyingSpeed();
        final float scaled = PigmeeFlightSpeed.scale(player, baseSpeed);
        if (Math.abs(scaled - baseSpeed * 0.25f) > 1.0e-6f) {
            helper.fail("生存佩戴飞天猪咪飞行速度应为正常 1/4，实际: " + scaled + " / 期望: " + (baseSpeed * 0.25f));
        }

        // 3. 摘下后立即回收飞行权限与飞行状态
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        FlyingPigmeeHandler.syncPlayerFlight(player);
        if (player.getAbilities().mayfly || player.getAbilities().flying) {
            helper.fail("摘下飞天猪咪后应回收飞行权限并停止飞行");
        }

        // 4. 若玩家原本已由其他途径拥有 mayfly，摘下后保留原有权限
        player.getAbilities().mayfly = true;
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get()));
        FlyingPigmeeHandler.syncPlayerFlight(player);
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        FlyingPigmeeHandler.syncPlayerFlight(player);
        if (!player.getAbilities().mayfly) {
            helper.fail("摘下飞天猪咪不应移除玩家原本已有的飞行权限");
        }

        // 5. 创造模式下佩戴飞天猪咪不受 1/4 限速影响
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(PigmeeRegistry.FLYING_PIGMEE_FUMO_ITEM.get()));
        player.getAbilities().flying = true;
        if (Math.abs(PigmeeFlightSpeed.scale(player, baseSpeed) - baseSpeed) > 1.0e-6f) {
            helper.fail("创造模式飞行速度不应被飞天猪咪限制");
        }

        helper.succeed();
    }
}
