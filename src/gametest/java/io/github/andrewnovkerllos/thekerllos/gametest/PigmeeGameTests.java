// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlock;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeRegistry;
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
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

/** 普通猪咪的穿戴、摆放、旋转、名称同步和出处提示。 */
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
        final ItemStack stack = new ItemStack(PigmeeRegistry.PIGMEE_FUMO_ITEM.get());
        final Equipable eq = Equipable.get(stack);
        helper.assertTrue(eq != null && eq.getEquipmentSlot() == EquipmentSlot.HEAD, "猪咪应可戴在头上");
        final var tooltip = new java.util.ArrayList<Component>();
        stack.getItem().appendHoverText(stack, level, tooltip, net.minecraft.world.item.TooltipFlag.NORMAL);
        helper.assertTrue(tooltip.size() == 5 && tooltip.get(4).getString().contains("Pigmee Craft"),
                "猪咪原有四行文案之后应标明出处");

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
}
