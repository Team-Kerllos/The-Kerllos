// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.recipe.SoulSacrificeRecipe;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** 献祭台第一条件：范围内生物死亡 + 台面有虚无反应核心 → 给储罐注入虚无魔力。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class AltarSacrificeGameTests {
    private AltarSacrificeGameTests() {
    }

    @GameTest(template = "medium_arena", timeoutTicks = 30)
    public static void soulSacrificeConvertsAllFourPedestalsInAFormedCircle(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(4, 3, 4));
        helper.assertTrue(VoidSacrificeCircleMultiblock.buildInWorld(level, center).success(),
                "测试献祭法阵应能搭建");
        final BlockPos obsidianPos = center.offset(1, -1, 0);
        helper.assertTrue(level.getBlockState(obsidianPos).is(TheKerllos.VOID_OBSIDIAN.get())
                        && VoidSacrificeCircleMultiblock.isFormed(level, center)
                        && AltarSacrificeEvents.effectiveAltarRadius(level, center) == 7.5,
                "虚无黑曜石侧边应组成完整献祭法阵");
        helper.assertTrue(VoidSacrificeCircleMultiblock.ingredients().stream()
                        .anyMatch(stack -> stack.is(TheKerllos.VOID_OBSIDIAN_ITEM.get()) && stack.getCount() == 4)
                        && VoidSacrificeCircleMultiblock.ingredients().stream()
                        .noneMatch(stack -> stack.is(TheKerllos.VOID_SAND_ITEM.get())),
                "小法阵 JEI 材料应显示四块虚无黑曜石，不列虚无沙");

        final var altar = (VoidSacrificeAltarBlockEntity) level.getBlockEntity(center);
        final var offsets = VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS;
        final BlockPos nearPos = center.offset(offsets[0]);
        final BlockPos farPos = center.offset(offsets[3]);
        for (final var offset : offsets) {
            final var pedestal = (VoidRitualPedestalBlockEntity) level.getBlockEntity(center.offset(offset));
            pedestal.setHeld(new ItemStack(Items.SAND));
        }
        final var near = (VoidRitualPedestalBlockEntity) level.getBlockEntity(nearPos);
        final var far = (VoidRitualPedestalBlockEntity) level.getBlockEntity(farPos);
        final var sand = new ItemStack(Items.SAND);
        ManaStorage.set(ManaStorage.itemTag(sand), ManaAttribute.MANA2, 7);
        near.setHeld(sand);

        final var zombie = EntityType.ZOMBIE.create(level);
        zombie.setPos(nearPos.getX() + 0.5, nearPos.getY() + 0.5, nearPos.getZ() + 0.5);
        final var death = new LivingDeathEvent(zombie, level.damageSources().generic());
        AltarSacrificeEvents.onLivingDeath(death);
        helper.assertTrue(near.getHeld().is(Items.SAND), "主台缺核心时不得转化");
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
        level.setBlockAndUpdate(obsidianPos, Blocks.SAND.defaultBlockState());
        AltarSacrificeEvents.onLivingDeath(death);
        helper.assertTrue(near.getHeld().is(Items.SAND), "底座四边有错误方块时不得转化");
        level.setBlockAndUpdate(obsidianPos, TheKerllos.VOID_OBSIDIAN.get().defaultBlockState());
        death.setCanceled(true);
        AltarSacrificeEvents.onLivingDeath(death);
        helper.assertTrue(near.getHeld().is(Items.SAND), "死亡事件被取消时不得转化");
        zombie.setPos(nearPos.getX() - 4.51, nearPos.getY() + 0.5, nearPos.getZ() + 0.5);
        AltarSacrificeEvents.onLivingDeath(new LivingDeathEvent(zombie, level.damageSources().generic()));
        helper.assertTrue(near.getHeld().is(Items.SAND) && far.getHeld().is(Items.SAND), "超过基座五格时不得转化");

        final var pig = EntityType.PIG.create(level);
        pig.setPos(Vec3.atCenterOf(nearPos));
        level.addFreshEntity(pig);
        pig.kill();
        helper.assertTrue(near.getHeld().is(Items.SAND), "普通生物死亡不得转化");
        pig.discard();

        // 最近的基座恰好在五格边界，另外三座都在边界以外。
        zombie.setPos(nearPos.getX() - 4.5, nearPos.getY() + 0.5, nearPos.getZ() + 0.5);
        level.addFreshEntity(zombie);
        zombie.kill();
        for (final var offset : offsets) {
            final var pedestal = (VoidRitualPedestalBlockEntity) level.getBlockEntity(center.offset(offset));
            helper.assertTrue(pedestal.getHeld().is(TheKerllos.VOID_SAND_ITEM.get())
                            && pedestal.getHeld().getCount() == 1,
                    "一次亡灵死亡应同时转化同一法阵四座基座上的沙子");
        }
        helper.assertTrue(ManaStorage.get(ManaStorage.peekItemTag(near.getHeld()), ManaAttribute.MANA2) == 7,
                "批量转化应逐件继承原魔力");
        zombie.discard();

        near.setHeld(new ItemStack(Items.DIAMOND));
        far.setHeld(new ItemStack(Items.SAND));
        final var villager = EntityType.VILLAGER.create(level);
        villager.setPos(Vec3.atCenterOf(farPos));
        level.addFreshEntity(villager);
        villager.kill();
        helper.assertTrue(far.getHeld().is(TheKerllos.VOID_SAND_ITEM.get()) && altar.hasCore()
                        && near.getHeld().is(Items.DIAMOND),
                "只有沙子参与转化，其他物品与主台核心保留");
        villager.discard();

        final var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "soul-recipe-player"));
        helper.assertTrue(SoulSacrificeRecipe.VOID_SAND.matchesSoul(player), "玩家属于有效献祭对象");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void deathNearAltarWithCoreFeedsTheTank(final GameTestHelper helper) {
        final BlockPos altarPos = helper.absolutePos(new BlockPos(4, 3, 4));
        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(5.0d))) {
            stale.discard();
        }
        helper.setBlock(new BlockPos(4, 3, 4), TheKerllos.VOID_SACRIFICE_ALTAR.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        final BlockPos tankPos = altarPos.offset(1, 0, 0);
        helper.setBlock(new BlockPos(5, 3, 4), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankPos);
        helper.assertTrue(tank.getFluid().isEmpty(), "The tank starts empty");

        final Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.moveTo(altarPos.getX() + 0.5d, altarPos.getY() + 1.0d, altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(pig);
        pig.kill();

        // 物理化传输：死亡当刻只发射脉冲实体，储罐尚未瞬时到账。
        helper.assertTrue(tank.getFluid().isEmpty(),
                "Physicalized mana transfer must not fill the tank instantaneously on death tick");
        final List<VoidManaBurstEntity> bursts = helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(3.0d));
        helper.assertTrue(bursts.size() == 1
                        && bursts.get(0).getManaAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE
                        && tankPos.equals(bursts.get(0).getTargetTankPos()),
                "Altar must launch exactly one 50 mB physical mana burst toward the tank");
        final VoidManaBurstEntity burst = bursts.get(0);

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(burst.isRemoved(), "Mana burst must dissipate upon arriving at the tank");
            helper.assertTrue(tank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                    "Tank must receive 50 mB once the physical mana burst arrives, got "
                            + tank.getFluid().getAmount());
            helper.assertTrue(tank.getFluid().getFluid().isSame(ManaFluids.VOID.source.get()),
                    "The tank must receive void mana");
            helper.succeed();
        });
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void deathWithoutCoreDoesNotFeedTheTank(final GameTestHelper helper) {
        final BlockPos altarPos = helper.absolutePos(new BlockPos(4, 3, 4));
        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(5.0d))) {
            stale.discard();
        }
        helper.setBlock(new BlockPos(4, 3, 4), TheKerllos.VOID_SACRIFICE_ALTAR.get());

        final BlockPos tankPos = altarPos.offset(1, 0, 0);
        helper.setBlock(new BlockPos(5, 3, 4), TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankPos);

        final Pig pig = EntityType.PIG.create(helper.getLevel());
        pig.moveTo(altarPos.getX() + 0.5d, altarPos.getY() + 1.0d, altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(pig);
        pig.kill();

        final List<VoidManaBurstEntity> bursts = helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(3.0d));
        helper.assertTrue(bursts.isEmpty() && tank.getFluid().isEmpty(),
                "Without a void core on the altar no mana burst may launch and tank stays empty");
        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 70)
    public static void altarDetectsTanksInNineByNineRangeAndIgnoresBeyond(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(7, 3, 7);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(8.0d))) {
            stale.discard();
        }
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        // 距离献祭台 5 格（超出以献祭台为中心的 9×9 范围）：不得被判定。
        final BlockPos farRel = new BlockPos(12, 3, 7);
        final BlockPos farPos = helper.absolutePos(farRel);
        helper.setBlock(farRel, TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity farTank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(farPos);

        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);
        helper.assertTrue(altar.getTargetTank() == null,
                "Tank at dx=+5 (outside 9x9) must not be locked as target");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(
                        VoidManaBurstEntity.class, new AABB(altarPos).inflate(8.0d)).isEmpty(),
                "No mana burst may launch when only an out-of-range tank exists");

        // 9×9 范围内最远水平角（dx=+4, dz=+4）：应当被判定、同步 TargetTank 给客户端绘制线型轨迹，并由脉冲注魔。
        final BlockPos cornerRel = new BlockPos(11, 3, 11);
        final BlockPos cornerPos = helper.absolutePos(cornerRel);
        helper.setBlock(cornerRel, TheKerllos.VOID_MANA_TANK.get());
        final VoidManaTankBlockEntity cornerTank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(cornerPos);

        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);
        helper.assertTrue(cornerPos.equals(altar.getTargetTank()),
                "Tank at (+4, 0, +4) corner of 9x9 range must be locked as target");
        final CompoundTag syncTag = altar.getUpdateTag();
        helper.assertTrue(syncTag.contains("TargetTank")
                        && BlockPos.of(syncTag.getLong("TargetTank")).equals(cornerPos),
                "Altar update tag must sync TargetTank to client for point-to-point linear trajectory");
        helper.assertTrue(cornerTank.getFluid().isEmpty(),
                "Corner tank must still be empty before the burst arrives");

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(cornerTank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                    "Physical mana burst must deliver 50 mB to the 9x9 corner tank, got "
                            + cornerTank.getFluid().getAmount());
            helper.assertTrue(farTank.getFluid().isEmpty(),
                    "Out-of-range tank at dx=+5 must remain empty");
            altar.setHeld(ItemStack.EMPTY);
            helper.assertFalse(altar.getUpdateTag().contains("TargetTank"),
                    "Removing core must clear TargetTank in update tag so linear trajectory stops");
            helper.succeed();
        });
    }

    @GameTest(template = "medium_arena", timeoutTicks = 80)
    public static void physicalManaBurstBlockedByObstacleAndInterceptedByCloserTank(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(3, 3, 4);
        // 起点为献祭台物品位置（y+1.37=4.37）、终点为储罐盖子（y+14.9/16≈3.93），中段射线穿过 y=4 层（midRel）。
        final BlockPos midRel = new BlockPos(4, 4, 4);
        final BlockPos targetRel = new BlockPos(5, 3, 4);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        final BlockPos midPos = helper.absolutePos(midRel);
        final BlockPos targetPos = helper.absolutePos(targetRel);

        helper.assertTrue(Math.abs(VoidManaBurstEntity.launchOrigin(altarPos).y - (altarPos.getY() + 1.37d)) < 1.0E-6d
                        && Math.abs(VoidManaBurstEntity.tankTarget(targetPos).y
                        - (targetPos.getY() + VoidManaBurstEntity.TANK_TARGET_Y_OFFSET)) < 1.0E-6d,
                "Linear trajectory endpoints must align with altar held item and tank lid");

        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(6.0d))) {
            stale.discard();
        }
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(midRel, Blocks.STONE);
        helper.setBlock(targetRel, TheKerllos.VOID_MANA_TANK.get());

        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        final VoidManaTankBlockEntity targetTank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(targetPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        // 验证 NBT 序列化往返：区块重载不会丢失飞行中脉冲携带的魔力量与源/目标坐标。
        final VoidManaBurstEntity sample = new VoidManaBurstEntity(
                helper.getLevel(), altarPos, targetPos, AltarSacrificeEvents.VOID_MB_PER_SACRIFICE);
        final CompoundTag savedBurst = sample.saveWithoutId(new CompoundTag());
        final VoidManaBurstEntity restored = new VoidManaBurstEntity(
                TheKerllos.VOID_MANA_BURST_ENTITY.get(), helper.getLevel());
        restored.load(savedBurst);
        helper.assertTrue(restored.getManaAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE
                        && altarPos.equals(restored.getSourceAltarPos())
                        && targetPos.equals(restored.getTargetTankPos()),
                "VoidManaBurstEntity must preserve mana, sourceAltar, and targetTank across NBT round-trip");

        // 1. 中间放置石头：线型轨迹截断在石头表面，且脉冲撞石消散、储罐收不到魔力。
        final Vec3 blockedEnd = VoidManaBurstEntity.traceVisualEnd(helper.getLevel(),
                VoidManaBurstEntity.launchOrigin(altarPos),
                VoidManaBurstEntity.tankTarget(targetPos), altarPos);
        helper.assertTrue(blockedEnd.x < targetPos.getX(),
                "Linear trajectory visual endpoint must stop at the blocking stone before targetTank");
        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);
        final List<VoidManaBurstEntity> blockedBursts = helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(4.0d));
        helper.assertTrue(blockedBursts.size() == 1,
                "Altar must still fire a burst toward the obstructed tank for physical block feedback");
        final VoidManaBurstEntity blockedBurst = blockedBursts.get(0);

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(blockedBurst.isRemoved(),
                    "Obstructed burst must dissipate on hitting the stone block");
            helper.assertTrue(targetTank.getFluid().isEmpty(),
                    "Solid stone block in the path must physically block mana delivery");

            // 2. 移除障碍物后再次献祭：线型轨迹直达目标储罐，脉冲顺利穿透抵达。
            helper.setBlock(midRel, Blocks.AIR);
            final Vec3 clearEnd = VoidManaBurstEntity.traceVisualEnd(helper.getLevel(),
                    VoidManaBurstEntity.launchOrigin(altarPos),
                    VoidManaBurstEntity.tankTarget(targetPos), altarPos);
            helper.assertTrue(clearEnd.x >= targetPos.getX(),
                    "Unobstructed linear trajectory must reach the target tank");
            AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);

            helper.runAfterDelay(15, () -> {
                helper.assertTrue(targetTank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                        "After removing the obstacle, the burst must deliver 50 mB to targetTank");

                // 3. 在锁定路径中间放一座更近的储罐：脉冲应物理命中近端储罐并由其截获吸收。
                helper.setBlock(midRel, TheKerllos.VOID_MANA_TANK.get());
                final VoidManaTankBlockEntity closerTank =
                        (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(midPos);
                helper.assertTrue(targetPos.equals(altar.getTargetTank()),
                        "Altar remains locked onto the far tank until it fills");
                AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);

                helper.runAfterDelay(15, () -> {
                    helper.assertTrue(closerTank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                            "Closer tank placed in the beam path must physically intercept the 50 mB burst");
                    helper.assertTrue(targetTank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                            "Far tank behind the closer tank must not receive the intercepted burst");
                    helper.succeed();
                });
            });
        });
    }

    /**
     * 碰撞箱必须贴合模型：底座 12×12（y0..4）、颈部 10×10（y4..5）→ 8×8（y5..10）、
     * 十字臂在 y10..16。断言：整体 X/Z 被十字臂撑到 0..1（底座段收进 2/16），
     * 且不存在全高 12×12 或 10×10 的整柱——那是旧版颈部隐形墙的几何来源。
     */
    private static void clearCompactArena(final GameTestHelper helper) {
        final AABB box = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(5, 6, 5))).inflate(2);
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box,
                e -> !(e instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = 0; x < 5; x++) {
            for (int y = 1; y < 6; y++) {
                for (int z = 0; z < 5; z++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    @GameTest(template = "tiny", timeoutTicks = 40)
    public static void altarTinySuite(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(0, 1, 0);
        checkAltarCollisionFollowsTheModel(helper); helper.setBlock(rel, Blocks.AIR);
        checkVoidObsidianCraftingTransformsSoulBlocksAndKitRecipesMatchVanilla(helper);
        checkVoidSacrificeCircleIngredientsAndCompatGuards(helper);
        helper.succeed();
    }

    @GameTest(template = "compact_arena", timeoutTicks = 40)
    public static void altarCompactSyncSuite(final GameTestHelper helper) {
        checkRitualPedestalCollisionAndHeldItemWorkflow(helper); clearCompactArena(helper);
        checkVoidSandEmbedsAndReturnsVoidCoreOnUseFallAndBreak(helper); clearCompactArena(helper);
        checkVoidSandPistonMoveDoesNotDuplicateVoidCore(helper); clearCompactArena(helper);
        checkVoidSacrificeCircleLodestoneParticleLifecycle(helper); clearCompactArena(helper);
        helper.succeed();
    }

    private static void checkAltarCollisionFollowsTheModel(final GameTestHelper helper) {
        final BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        helper.setBlock(new BlockPos(0, 1, 0), TheKerllos.VOID_SACRIFICE_ALTAR.get());
        final VoxelShape shape = helper.getBlockState(new BlockPos(0, 1, 0))
                .getShape(helper.getLevel(), pos);

        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.Y) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.Y) == 1.0d,
                "Collision must span the full block height");
        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.X) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.X) == 1.0d,
                "The cross arms must reach the full block width");
        helper.assertTrue(shape.min(net.minecraft.core.Direction.Axis.Z) == 0.0d
                        && shape.max(net.minecraft.core.Direction.Axis.Z) == 1.0d,
                "The arm slab must reach the full block depth");
        helper.assertTrue(!shape.isEmpty(), "The altar must have a non-empty collision shape");

        for (final AABB box : shape.toAabbs()) {
            final boolean fullHeight = box.minY == 0.0d && box.maxY == 1.0d;
            final boolean twelveWide = box.minX == 2.0d / 16.0d && box.maxX == 14.0d / 16.0d
                    && box.minZ == 2.0d / 16.0d && box.maxZ == 14.0d / 16.0d;
            final boolean tenWide = box.minX == 3.0d / 16.0d && box.maxX == 13.0d / 16.0d
                    && box.minZ == 3.0d / 16.0d && box.maxZ == 13.0d / 16.0d;
            helper.assertFalse(fullHeight && (twelveWide || tenWide),
                    "No full-height 12x12 or 10x10 pillar may exist: the neck narrows like the model");
        }
    }

    private static void checkRitualPedestalCollisionAndHeldItemWorkflow(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 2, 2);
        final BlockPos pos = helper.absolutePos(rel);
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(2.0d))) {
            stale.discard();
        }
        helper.setBlock(rel, TheKerllos.VOID_RITUAL_PEDESTAL.get());
        final VoxelShape shape = helper.getBlockState(rel).getShape(helper.getLevel(), pos);
        helper.assertTrue(shape.min(Direction.Axis.X) == 2.0d / 16.0d
                        && shape.max(Direction.Axis.X) == 14.0d / 16.0d
                        && shape.min(Direction.Axis.Z) == 2.0d / 16.0d
                        && shape.max(Direction.Axis.Z) == 14.0d / 16.0d
                        && shape.min(Direction.Axis.Y) == 0.0d
                        && shape.max(Direction.Axis.Y) == 1.0d,
                "Pedestal bounds must match 2..14 on X/Z and 0..16 on Y");
        final VoxelShape expected = net.minecraft.world.phys.shapes.Shapes.or(
                net.minecraft.world.level.block.Block.box(2.0d, 0.0d, 2.0d, 14.0d, 2.0d, 14.0d),
                net.minecraft.world.level.block.Block.box(4.0d, 2.0d, 4.0d, 12.0d, 14.0d, 12.0d),
                net.minecraft.world.level.block.Block.box(2.0d, 14.0d, 2.0d, 14.0d, 16.0d, 14.0d));
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        shape, expected, net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Pedestal collision must exactly match the 3-tier geometry");
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        shape, net.minecraft.world.phys.shapes.Shapes.create(
                                new AABB(2.5d / 16.0d, 6.0d / 16.0d, 2.5d / 16.0d,
                                        3.5d / 16.0d, 10.0d / 16.0d, 3.5d / 16.0d)),
                        net.minecraft.world.phys.shapes.BooleanOp.AND),
                "Middle section outside 4..12 must be empty air around the pillar");

        final VoidRitualPedestalBlockEntity pedestal =
                (VoidRitualPedestalBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(pedestal != null && pedestal.getHeld().isEmpty(),
                "New pedestal must start empty");

        // Place item on pedestal, verify persistence, offhand-safe sneak take, and break drop.
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "pedestal-test"));
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.VOID_REACTION_CORE.get(), 2));
        player.setShiftKeyDown(false);
        helper.getBlockState(rel).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(pedestal.getHeld().is(TheKerllos.VOID_REACTION_CORE.get())
                        && pedestal.getHeld().getCount() == 1,
                "Right-clicking must place exactly 1 item onto the pedestal");
        helper.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1,
                "Non-creative placement must consume 1 item");

        final CompoundTag saved = pedestal.saveWithoutMetadata();
        final VoidRitualPedestalBlockEntity restored =
                new VoidRitualPedestalBlockEntity(pos, helper.getBlockState(rel));
        restored.load(saved);
        helper.assertTrue(restored.getHeld().is(TheKerllos.VOID_REACTION_CORE.get()),
                "Held item must persist through NBT save/load");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        player.setShiftKeyDown(true);
        final var rightClick = new PlayerInteractEvent.RightClickBlock(
                player, InteractionHand.MAIN_HAND, pos, hit);
        MinecraftForge.EVENT_BUS.post(rightClick);
        helper.assertTrue(rightClick.getUseBlock() == Event.Result.ALLOW,
                "Offhand shield must not block sneak-taking from pedestal");
        helper.getBlockState(rel).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(pedestal.getHeld().isEmpty(), "Sneak-use must clear the pedestal");

        // Breaking a populated pedestal must drop its held item.
        pedestal.setHeld(new ItemStack(Items.DIAMOND));
        helper.setBlock(rel, Blocks.AIR);
        final List<ItemEntity> popped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(2.0d), entity -> entity.getItem().is(Items.DIAMOND));
        helper.assertTrue(popped.size() == 1, "Removing pedestal must drop the held item");
        popped.forEach(ItemEntity::discard);
        player.discard();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void voidObsidianBuildingBlocksMatchVanillaShapesAndWallConnections(final GameTestHelper helper) {
        final BlockPos fullRel = new BlockPos(2, 3, 2);
        final BlockPos stairRel = new BlockPos(4, 3, 2);
        final BlockPos slabRel = new BlockPos(6, 3, 2);
        final BlockPos wallARel = new BlockPos(8, 3, 2);
        final BlockPos wallBRel = new BlockPos(9, 3, 2);

        helper.setBlock(fullRel, TheKerllos.VOID_OBSIDIAN.get());
        helper.setBlock(stairRel, TheKerllos.VOID_OBSIDIAN_STAIRS.get());
        helper.setBlock(slabRel, TheKerllos.VOID_OBSIDIAN_SLAB.get());
        helper.setBlock(wallARel, TheKerllos.VOID_OBSIDIAN_WALL.get());
        helper.setBlock(wallBRel, TheKerllos.VOID_OBSIDIAN_WALL.get());

        final BlockPos fullPos = helper.absolutePos(fullRel);
        final BlockPos stairPos = helper.absolutePos(stairRel);
        final BlockPos slabPos = helper.absolutePos(slabRel);
        final BlockPos wallAPos = helper.absolutePos(wallARel);

        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        helper.getBlockState(fullRel).getShape(helper.getLevel(), fullPos),
                        Blocks.OBSIDIAN.defaultBlockState().getShape(helper.getLevel(), fullPos),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Void obsidian shape must match vanilla obsidian");
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        helper.getBlockState(stairRel).getShape(helper.getLevel(), stairPos),
                        Blocks.STONE_BRICK_STAIRS.defaultBlockState().getShape(helper.getLevel(), stairPos),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Void obsidian stairs shape must match vanilla stairs");
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        helper.getBlockState(slabRel).getShape(helper.getLevel(), slabPos),
                        Blocks.STONE_BRICK_SLAB.defaultBlockState().getShape(helper.getLevel(), slabPos),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Void obsidian slab shape must match vanilla slab");

        // Adjacent void obsidian walls must connect via the minecraft:walls block tag.
        final var wallAState = helper.getBlockState(wallARel);
        helper.assertTrue(wallAState.is(net.minecraft.tags.BlockTags.WALLS),
                "Void obsidian wall must be tagged in #minecraft:walls");
        helper.assertTrue(wallAState.getValue(net.minecraft.world.level.block.WallBlock.EAST_WALL)
                        == net.minecraft.world.level.block.state.properties.WallSide.LOW,
                "Adjacent void obsidian walls must connect to each other");
        final var vanillaWallState = Blocks.STONE_BRICK_WALL.defaultBlockState()
                .setValue(net.minecraft.world.level.block.WallBlock.EAST_WALL,
                        net.minecraft.world.level.block.state.properties.WallSide.LOW);
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        wallAState.getShape(helper.getLevel(), wallAPos),
                        vanillaWallState.getShape(helper.getLevel(), wallAPos),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Void obsidian wall shape must match vanilla wall");

        // Polished void obsidian uses RotatedPillarBlock (axis=x/y/z) with full-block collision.
        final BlockPos polishedRel = new BlockPos(11, 3, 2);
        final BlockPos polishedPos = helper.absolutePos(polishedRel);
        helper.setBlock(polishedRel, TheKerllos.POLISHED_VOID_OBSIDIAN.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
        helper.assertTrue(helper.getBlockState(polishedRel)
                        .getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) == Direction.Axis.X,
                "Polished void obsidian must support X/Y/Z pillar axis");
        helper.assertFalse(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        helper.getBlockState(polishedRel).getShape(helper.getLevel(), polishedPos),
                        Blocks.OBSIDIAN.defaultBlockState().getShape(helper.getLevel(), polishedPos),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                "Polished void obsidian shape must match a full obsidian block");

        // All void-obsidian-based blocks (including bricks & brick derivatives) must match vanilla obsidian mining time and diamond-pickaxe tier.
        final float obsidianSpeed = Blocks.OBSIDIAN.defaultBlockState().getDestroySpeed(helper.getLevel(), fullPos);
        final float obsidianResistance = Blocks.OBSIDIAN.getExplosionResistance();
        final net.minecraft.world.level.block.Block[] obsidianFamily = {
                TheKerllos.VOID_OBSIDIAN.get(),
                TheKerllos.POLISHED_VOID_OBSIDIAN.get(),
                TheKerllos.VOID_OBSIDIAN_STAIRS.get(),
                TheKerllos.VOID_OBSIDIAN_SLAB.get(),
                TheKerllos.VOID_OBSIDIAN_WALL.get(),
                TheKerllos.VOID_OBSIDIAN_BRICKS.get(),
                TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS.get(),
                TheKerllos.VOID_OBSIDIAN_BRICK_SLAB.get(),
                TheKerllos.VOID_OBSIDIAN_BRICK_WALL.get(),
                TheKerllos.VOID_RITUAL_PEDESTAL.get(),
                io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry.DEMO_BLOCK.get()
        };
        for (final net.minecraft.world.level.block.Block block : obsidianFamily) {
            final var state = block.defaultBlockState();
            helper.assertTrue(state.getDestroySpeed(helper.getLevel(), fullPos) == obsidianSpeed,
                    block + " must match vanilla obsidian destroy speed (50.0)");
            helper.assertTrue(block.getExplosionResistance() == obsidianResistance,
                    block + " must match vanilla obsidian explosion resistance (1200.0)");
            helper.assertTrue(state.requiresCorrectToolForDrops(),
                    block + " must require the correct tool for drops");
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE),
                    block + " must be mineable with pickaxe");
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL),
                    block + " must require a diamond tool like vanilla obsidian");
        }
        helper.assertTrue(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS.get().defaultBlockState().is(net.minecraft.tags.BlockTags.STAIRS)
                        && TheKerllos.VOID_OBSIDIAN_BRICK_SLAB.get().defaultBlockState().is(net.minecraft.tags.BlockTags.SLABS)
                        && TheKerllos.VOID_OBSIDIAN_BRICK_WALL.get().defaultBlockState().is(net.minecraft.tags.BlockTags.WALLS)
                        && new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS_ITEM.get()).is(net.minecraft.tags.ItemTags.STAIRS)
                        && new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB_ITEM.get()).is(net.minecraft.tags.ItemTags.SLABS)
                        && new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICK_WALL_ITEM.get()).is(net.minecraft.tags.ItemTags.WALLS),
                "Void obsidian brick stairs/slab/wall must carry block & item tags");
        final var diamondPick = new ItemStack(Items.DIAMOND_PICKAXE);
        final var doubledBrickSlab = TheKerllos.VOID_OBSIDIAN_BRICK_SLAB.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                        net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
        final var brickSlabDrops = net.minecraft.world.level.block.Block.getDrops(
                doubledBrickSlab, helper.getLevel(), slabPos, null, null, diamondPick);
        helper.assertTrue(brickSlabDrops.size() == 1
                        && brickSlabDrops.get(0).is(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB_ITEM.get())
                        && brickSlabDrops.get(0).getCount() == 2,
                "Double void obsidian brick slab must drop 2 slabs");
        helper.succeed();
    }

    private static void checkVoidSandEmbedsAndReturnsVoidCoreOnUseFallAndBreak(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 3, 2);
        final BlockPos pos = helper.absolutePos(rel);
        final AABB scanBox = new AABB(pos).inflate(2.5d);
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox)) {
            stale.discard();
        }
        // Place solid support beneath so the sand does not fall during the use-interaction check.
        helper.setBlock(rel.below(), Blocks.STONE);
        helper.setBlock(rel, TheKerllos.VOID_SAND.get());

        final var sandState = helper.getBlockState(rel);
        helper.assertTrue(sandState.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL),
                "Void sand must be mineable with shovel");
        helper.assertTrue(sandState.getDestroySpeed(helper.getLevel(), pos)
                        == Blocks.SAND.defaultBlockState().getDestroySpeed(helper.getLevel(), pos),
                "Void sand destroy speed must match vanilla sand");
        helper.assertFalse(sandState.getValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE),
                "Fresh void sand must not have an embedded core");
        helper.assertTrue(sandState.getExplosionResistance(helper.getLevel(), pos, null)
                        == Blocks.SAND.defaultBlockState().getExplosionResistance(helper.getLevel(), pos, null),
                "Plain void sand explosion resistance must match vanilla sand");

        // 1. Right-click with void reaction core consumes 1 core and toggles has_core=true.
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "void-sand-test"));
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.VOID_REACTION_CORE.get(), 2));
        helper.getBlockState(rel).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(helper.getBlockState(rel)
                        .getValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE),
                "Using a void reaction core on void sand must embed it");
        helper.assertTrue(helper.getBlockState(rel).getExplosionResistance(helper.getLevel(), pos, null)
                        == Blocks.OBSIDIAN.getExplosionResistance(),
                "Embedded void sand explosion resistance must match vanilla obsidian (1200.0)");
        helper.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1,
                "Embedding a core must consume 1 void reaction core");

        // 2. Empty-hand right-click returns exactly 1 core as a world drop and clears has_core.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.getBlockState(rel).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        helper.assertFalse(helper.getBlockState(rel)
                        .getValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE),
                "Empty-hand right-click must clear has_core");
        final List<ItemEntity> returnedByUse = helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox,
                e -> e.getItem().is(TheKerllos.VOID_REACTION_CORE.get()));
        helper.assertTrue(returnedByUse.size() == 1 && returnedByUse.get(0).getItem().getCount() == 1,
                "Empty-hand right-click must drop exactly 1 void reaction core");
        returnedByUse.forEach(ItemEntity::discard);

        // 3. Falling returns exactly 1 core and spawns a plain (has_core=false) falling sand entity.
        helper.setBlock(rel, TheKerllos.VOID_SAND.get().defaultBlockState()
                .setValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE, Boolean.TRUE));
        helper.setBlock(rel.below(), Blocks.AIR);
        helper.getBlockState(rel).tick(helper.getLevel(), pos, helper.getLevel().random);
        final List<ItemEntity> returnedByFall = helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox,
                e -> e.getItem().is(TheKerllos.VOID_REACTION_CORE.get()));
        helper.assertTrue(returnedByFall.size() == 1 && returnedByFall.get(0).getItem().getCount() == 1,
                "Falling void sand must drop exactly 1 void reaction core without duplication");
        returnedByFall.forEach(ItemEntity::discard);
        final var fallingEntities = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.FallingBlockEntity.class, scanBox);
        helper.assertTrue(fallingEntities.size() == 1
                        && fallingEntities.get(0).getBlockState().is(TheKerllos.VOID_SAND.get())
                        && !fallingEntities.get(0).getBlockState()
                        .getValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE),
                "Falling void sand entity must have has_core=false");
        fallingEntities.forEach(net.minecraft.world.entity.Entity::discard);

        // 4. Breaking/removing embedded void sand drops exactly 1 core.
        helper.setBlock(rel.below(), Blocks.STONE);
        helper.setBlock(rel, TheKerllos.VOID_SAND.get().defaultBlockState()
                .setValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE, Boolean.TRUE));
        helper.setBlock(rel, Blocks.AIR);
        final List<ItemEntity> returnedByBreak = helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox,
                e -> e.getItem().is(TheKerllos.VOID_REACTION_CORE.get()));
        helper.assertTrue(returnedByBreak.size() == 1 && returnedByBreak.get(0).getItem().getCount() == 1,
                "Breaking embedded void sand must drop exactly 1 void reaction core");
        returnedByBreak.forEach(ItemEntity::discard);

        // 5. BlockItem with BlockStateTag.has_core=true resolves to the embedded translation key.
        final ItemStack embeddedItem = new ItemStack(TheKerllos.VOID_SAND_ITEM.get());
        final CompoundTag stateTag = new CompoundTag();
        stateTag.putString("has_core", "true");
        embeddedItem.getOrCreateTag().put("BlockStateTag", stateTag);
        helper.assertTrue(embeddedItem.getHoverName().getContents()
                        instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && "block.thekerllos.void_sand.with_core".equals(tc.getKey()),
                "Void sand item with has_core=true must use block.thekerllos.void_sand.with_core");

        player.discard();
    }

    private static void checkVoidSandPistonMoveDoesNotDuplicateVoidCore(final GameTestHelper helper) {
        final BlockPos rel = new BlockPos(2, 3, 2);
        final BlockPos pos = helper.absolutePos(rel);
        final AABB scanBox = new AABB(pos).inflate(2.5d);
        for (final ItemEntity stale : helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox)) {
            stale.discard();
        }
        helper.setBlock(rel.below(), Blocks.STONE);
        final var embedded = TheKerllos.VOID_SAND.get().defaultBlockState()
                .setValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE, Boolean.TRUE);

        // 1. 模拟活塞推动清除源格（flags = 82 含 Block.UPDATE_MOVE_BY_PISTON）：不得弹出额外核心。
        helper.setBlock(rel, embedded);
        helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 82);
        final List<ItemEntity> afterPistonMove = helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox,
                e -> e.getItem().is(TheKerllos.VOID_REACTION_CORE.get()));
        helper.assertTrue(afterPistonMove.isEmpty(),
                "Piston-moved embedded void sand must not drop an extra void reaction core");

        // 2. 普通方块移除（flags = 3）仍应恰好弹出 1 个核心。
        helper.setBlock(rel, embedded);
        helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        final List<ItemEntity> afterNormalBreak = helper.getLevel().getEntitiesOfClass(ItemEntity.class, scanBox,
                e -> e.getItem().is(TheKerllos.VOID_REACTION_CORE.get()));
        helper.assertTrue(afterNormalBreak.size() == 1 && afterNormalBreak.get(0).getItem().getCount() == 1,
                "Normal removal of embedded void sand must still drop exactly 1 void reaction core");
        afterNormalBreak.forEach(ItemEntity::discard);
    }

    private static void checkVoidObsidianCraftingTransformsSoulBlocksAndKitRecipesMatchVanilla(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var recipeManager = level.getRecipeManager();
        final var registryAccess = level.registryAccess();
        final var dummyMenu = new net.minecraft.world.inventory.AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(final net.minecraft.world.entity.player.Player player, final int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(final net.minecraft.world.entity.player.Player player) {
                return false;
            }
        };

        // 1. Void obsidian recipe: mixed soul sand / soul soil corners + lapis + center obsidian.
        final var grid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        grid.setItem(0, new ItemStack(Items.SOUL_SAND));
        grid.setItem(1, new ItemStack(Items.LAPIS_LAZULI));
        grid.setItem(2, new ItemStack(Items.SOUL_SOIL));
        grid.setItem(3, new ItemStack(Items.LAPIS_LAZULI));
        grid.setItem(4, new ItemStack(Items.OBSIDIAN));
        grid.setItem(5, new ItemStack(Items.LAPIS_LAZULI));
        grid.setItem(6, new ItemStack(Items.SOUL_SOIL));
        grid.setItem(7, new ItemStack(Items.LAPIS_LAZULI));
        grid.setItem(8, new ItemStack(Items.SOUL_SAND));

        final var found = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level);
        helper.assertTrue(found.isPresent(), "Void obsidian crafting recipe must match");
        final var recipe = found.get();
        final ItemStack result = recipe.assemble(grid, registryAccess);
        helper.assertTrue(result.is(TheKerllos.VOID_OBSIDIAN_ITEM.get()) && result.getCount() == 1,
                "Void obsidian recipe must produce 1 void obsidian");
        final var remaining = recipe.getRemainingItems(grid);
        helper.assertTrue(remaining.get(0).is(Items.SAND) && remaining.get(0).getCount() == 1,
                "Soul sand at slot 0 must convert to sand in-place");
        helper.assertTrue(remaining.get(2).is(Items.DIRT) && remaining.get(2).getCount() == 1,
                "Soul soil at slot 2 must convert to dirt in-place");
        helper.assertTrue(remaining.get(6).is(Items.DIRT) && remaining.get(6).getCount() == 1,
                "Soul soil at slot 6 must convert to dirt in-place");
        helper.assertTrue(remaining.get(8).is(Items.SAND) && remaining.get(8).getCount() == 1,
                "Soul sand at slot 8 must convert to sand in-place");
        for (final int consumed : new int[]{1, 3, 4, 5, 7}) {
            helper.assertTrue(remaining.get(consumed).isEmpty(),
                    "Lapis and obsidian slots must leave no remainder");
        }

        // 2. Stairs (6 -> 4), slab (3 -> 6), wall (6 -> 6).
        final var stairsGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 3, 4, 6, 7, 8}) {
            stairsGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        }
        final var stairsRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, stairsGrid, level);
        helper.assertTrue(stairsRecipe.isPresent()
                        && stairsRecipe.get().assemble(stairsGrid, registryAccess).is(TheKerllos.VOID_OBSIDIAN_STAIRS_ITEM.get())
                        && stairsRecipe.get().assemble(stairsGrid, registryAccess).getCount() == 4,
                "Void obsidian stairs recipe must match vanilla pattern and output 4");

        final var slabGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 2}) {
            slabGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        }
        final var slabRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, slabGrid, level);
        helper.assertTrue(slabRecipe.isPresent()
                        && slabRecipe.get().assemble(slabGrid, registryAccess).is(TheKerllos.VOID_OBSIDIAN_SLAB_ITEM.get())
                        && slabRecipe.get().assemble(slabGrid, registryAccess).getCount() == 6,
                "Void obsidian slab recipe must match vanilla pattern and output 6");

        final var wallGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 2, 3, 4, 5}) {
            wallGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        }
        final var wallRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, wallGrid, level);
        helper.assertTrue(wallRecipe.isPresent()
                        && wallRecipe.get().assemble(wallGrid, registryAccess).is(TheKerllos.VOID_OBSIDIAN_WALL_ITEM.get())
                        && wallRecipe.get().assemble(wallGrid, registryAccess).getCount() == 6,
                "Void obsidian wall recipe must match vanilla pattern and output 6");

        // 3. Polished void obsidian: 2x2 void obsidian -> 4 polished void obsidian (matches vanilla polished basalt).
        final var polishedGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 3, 4}) {
            polishedGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_ITEM.get()));
        }
        final var polishedRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, polishedGrid, level);
        helper.assertTrue(polishedRecipe.isPresent()
                        && polishedRecipe.get().assemble(polishedGrid, registryAccess)
                                .is(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get())
                        && polishedRecipe.get().assemble(polishedGrid, registryAccess).getCount() == 4,
                "Polished void obsidian recipe must match vanilla polished basalt (2x2 -> 4)");

        // 3b. Void obsidian bricks: 2x2 polished void obsidian -> 4 bricks, plus brick stairs/slab/wall.
        final var bricksGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 3, 4}) {
            bricksGrid.setItem(idx, new ItemStack(TheKerllos.POLISHED_VOID_OBSIDIAN_ITEM.get()));
        }
        final var bricksRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, bricksGrid, level);
        helper.assertTrue(bricksRecipe.isPresent()
                        && bricksRecipe.get().assemble(bricksGrid, registryAccess).is(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get())
                        && bricksRecipe.get().assemble(bricksGrid, registryAccess).getCount() == 4,
                "Void obsidian bricks recipe must accept 2x2 polished void obsidian and output 4");

        final var brickStairsGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 3, 4, 6, 7, 8}) {
            brickStairsGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()));
        }
        final var brickStairsRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, brickStairsGrid, level);
        helper.assertTrue(brickStairsRecipe.isPresent()
                        && brickStairsRecipe.get().assemble(brickStairsGrid, registryAccess)
                                .is(TheKerllos.VOID_OBSIDIAN_BRICK_STAIRS_ITEM.get())
                        && brickStairsRecipe.get().assemble(brickStairsGrid, registryAccess).getCount() == 4,
                "Void obsidian brick stairs recipe must output 4");

        final var brickSlabGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 2}) {
            brickSlabGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()));
        }
        final var brickSlabRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, brickSlabGrid, level);
        helper.assertTrue(brickSlabRecipe.isPresent()
                        && brickSlabRecipe.get().assemble(brickSlabGrid, registryAccess)
                                .is(TheKerllos.VOID_OBSIDIAN_BRICK_SLAB_ITEM.get())
                        && brickSlabRecipe.get().assemble(brickSlabGrid, registryAccess).getCount() == 6,
                "Void obsidian brick slab recipe must output 6");

        final var brickWallGrid = new net.minecraft.world.inventory.TransientCraftingContainer(dummyMenu, 3, 3);
        for (final int idx : new int[]{0, 1, 2, 3, 4, 5}) {
            brickWallGrid.setItem(idx, new ItemStack(TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()));
        }
        final var brickWallRecipe = recipeManager.getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, brickWallGrid, level);
        helper.assertTrue(brickWallRecipe.isPresent()
                        && brickWallRecipe.get().assemble(brickWallGrid, registryAccess)
                                .is(TheKerllos.VOID_OBSIDIAN_BRICK_WALL_ITEM.get())
                        && brickWallRecipe.get().assemble(brickWallGrid, registryAccess).getCount() == 6,
                "Void obsidian brick wall recipe must output 6");

        // 4. Still no stonecutter recipes.
        final boolean hasStonecutting = recipeManager
                .getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.STONECUTTING).stream()
                .anyMatch(r -> r.getId().getNamespace().equals(TheKerllos.MODID));
        helper.assertFalse(hasStonecutting, "No stonecutter recipes should exist for void obsidian");
    }

    @GameTest(template = "small_arena", timeoutTicks = 80)
    public static void voidSacrificeCircleFormationOptionalPedestalsAndExpandedRadius(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(5, 4, 7);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        final BlockPos tankRel = new BlockPos(5, 4, 5);
        final BlockPos tankPos = helper.absolutePos(tankRel);

        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(10.0d))) {
            stale.discard();
        }
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(tankRel, TheKerllos.VOID_MANA_TANK.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        final VoidManaTankBlockEntity tank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        // 1. 未成型时：有效死亡半径为 5 格，距离 7 格的生物死亡不触发献祭。
        helper.assertFalse(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Bare altar must not be formed as void_sacrifice_circle");
        helper.assertTrue(Math.abs(AltarSacrificeEvents.effectiveAltarRadius(helper.getLevel(), altarPos) - 5.0d) < 1.0E-6d,
                "Unformed altar must keep base 5.0 block death radius");
        final Pig unformedPig = EntityType.PIG.create(helper.getLevel());
        unformedPig.moveTo(altarPos.getX() + 7.5d, altarPos.getY(), altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(unformedPig);
        unformedPig.kill();
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(
                        VoidManaBurstEntity.class, new AABB(altarPos).inflate(10.0d)).isEmpty(),
                "Unformed altar must ignore a mob death at distance 7");

        // 2. 通过创造引力法杖潜行右键献祭台直接搭建完整法阵，且保留台面反应核心。
        final FakePlayer builder = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "circle-builder-test"));
        builder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TheKerllos.CREATIVE_GRAVITY_STAFF.get()));
        builder.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);
        builder.setShiftKeyDown(true);
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(altarPos), Direction.UP, altarPos, false);
        final var debugUse = builder.gameMode.useItemOn(builder, helper.getLevel(),
                builder.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(debugUse.consumesAction(), "Debug tool sneak-right-click on altar must build the circle");
        helper.assertTrue(altar.hasCore(), "Using debug tool on altar must preserve its held void reaction core");
        builder.discard();

        final var fullCheck = VoidSacrificeCircleMultiblock.check(helper.getLevel(), altarPos);
        helper.assertTrue(fullCheck.formed() && fullCheck.pedestalCount() == 4,
                "Built void_sacrifice_circle must be formed with 4 optional pedestals");
        helper.assertTrue(Math.abs(AltarSacrificeEvents.effectiveAltarRadius(helper.getLevel(), altarPos) - 7.5d) < 1.0E-6d,
                "Formed void_sacrifice_circle must expand death radius to 1.5x (7.5 blocks)");

        // 3. 仪式基座为可选项（0~4 座均视为成型）。
        for (final BlockPos offset : VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS) {
            helper.setBlock(altarRel.offset(offset), Blocks.AIR);
        }
        final var zeroPedestalCheck = VoidSacrificeCircleMultiblock.check(helper.getLevel(), altarPos);
        helper.assertTrue(zeroPedestalCheck.formed() && zeroPedestalCheck.pedestalCount() == 0,
                "Circle with 0 pedestals must still be formed");
        helper.setBlock(altarRel.offset(VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS[0]),
                TheKerllos.VOID_RITUAL_PEDESTAL.get());
        helper.setBlock(altarRel.offset(VoidSacrificeCircleMultiblock.PEDESTAL_OFFSETS[1]),
                TheKerllos.VOID_RITUAL_PEDESTAL.get());
        helper.assertTrue(VoidSacrificeCircleMultiblock.check(helper.getLevel(), altarPos).pedestalCount() == 2,
                "Circle must accurately report 2 optional pedestals");

        // 4. 结构内空气格全部忽略：填入任意方块不影响成型。
        final BlockPos[] airSlots = {
                altarRel.offset(1, 0, 0), altarRel.offset(-1, 0, 0),
                altarRel.offset(0, 0, 1), altarRel.offset(0, 0, -1)
        };
        for (final BlockPos airSlot : airSlots) {
            helper.setBlock(airSlot, Blocks.COBBLESTONE);
        }
        helper.assertTrue(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Air slots in void_sacrifice_circle must be completely ignored");
        for (final BlockPos airSlot : airSlots) {
            helper.setBlock(airSlot, Blocks.AIR);
        }

        // 5. 严格校验磨制虚无黑曜石轴向及底部四边的普通虚无黑曜石。
        helper.setBlock(altarRel.below(), TheKerllos.POLISHED_VOID_OBSIDIAN.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
        helper.assertFalse(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Rotating polished void obsidian to axis=x must break formation");
        helper.setBlock(altarRel.below(), TheKerllos.POLISHED_VOID_OBSIDIAN.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Y));
        helper.assertTrue(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Restoring axis=y must re-form the circle");

        helper.setBlock(altarRel.offset(1, -1, 0), TheKerllos.VOID_SAND.get().defaultBlockState()
                .setValue(io.github.andrewnovkerllos.thekerllos.block.VoidSandBlock.HAS_CORE, Boolean.TRUE));
        helper.assertFalse(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Legacy embedded void sand must not count in the updated circle");
        helper.setBlock(altarRel.offset(1, -1, 0), TheKerllos.VOID_OBSIDIAN.get());
        helper.assertTrue(VoidSacrificeCircleMultiblock.isFormed(helper.getLevel(), altarPos),
                "Restoring void obsidian must re-form the circle");

        // 6. 成型后：距离 8 格（> 7.5）不触发；距离 7 格（<= 7.5）成功触发并发射物理魔力脉冲注满 50 mB。
        final Pig tooFarPig = EntityType.PIG.create(helper.getLevel());
        tooFarPig.moveTo(altarPos.getX() + 8.5d, altarPos.getY(), altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(tooFarPig);
        tooFarPig.kill();
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(
                        VoidManaBurstEntity.class, new AABB(altarPos).inflate(10.0d)).isEmpty(),
                "Formed circle must still ignore deaths at distance 8 (beyond 7.5)");

        final Pig formedPig = EntityType.PIG.create(helper.getLevel());
        formedPig.moveTo(altarPos.getX() + 7.5d, altarPos.getY(), altarPos.getZ() + 0.5d);
        helper.getLevel().addFreshEntity(formedPig);
        formedPig.kill();
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(
                        VoidManaBurstEntity.class, new AABB(altarPos).inflate(10.0d)).size() == 1,
                "Formed circle must detect a mob death at distance 7 (within 1.5x = 7.5) and launch a burst");

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(tank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                    "Burst triggered by 1.5x formed radius must deliver 50 mB to the tank, got "
                            + tank.getFluid().getAmount());
            helper.succeed();
        });
    }

    private static void checkVoidSacrificeCircleLodestoneParticleLifecycle(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(2, 3, 2);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());

        // 1. 粒子类型已注册为 LodestoneWorldParticleType，且参数校验：顶部 6 格处、半径 3.0 格。
        helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES
                        .containsKey(new net.minecraft.resources.ResourceLocation(TheKerllos.MODID, "void_circle_spiral")),
                "void_circle_spiral Lodestone particle type must be registered");
        helper.assertTrue(TheKerllos.VOID_CIRCLE_SPIRAL.get()
                        instanceof team.lodestar.lodestone.systems.particle.world.type.LodestoneWorldParticleType,
                "VOID_CIRCLE_SPIRAL must be a LodestoneWorldParticleType");
        helper.assertTrue(Math.abs(VoidSacrificeCircleMultiblock.PARTICLE_TOP_OFFSET_Y - 6.0d) < 1.0E-6d
                        && Math.abs(VoidSacrificeCircleMultiblock.PARTICLE_RADIUS - 3.0f) < 1.0E-6f,
                "Circle particle offset must be 6 blocks above top and radius 3.0 blocks");
        final Vec3 crown = VoidSacrificeCircleMultiblock.crownCenter(altarPos);
        helper.assertTrue(Math.abs(crown.x - (altarPos.getX() + 0.5d)) < 1.0E-6d
                        && Math.abs(crown.y - (altarPos.getY() + 7.0d)) < 1.0E-6d
                        && Math.abs(crown.z - (altarPos.getZ() + 0.5d)) < 1.0E-6d,
                "Crown particle center must be 6 blocks above multiblock top (y+7.0)");

        // 2. 未成型时即使台面空置也不激活粒子。
        helper.assertFalse(VoidSacrificeCircleMultiblock.shouldEmitCrownParticles(helper.getLevel(), altarPos),
                "Unformed circle must not activate crown Lodestone particles");

        // 3. 成型后立即激活（不依赖台面放物）；破坏任意必选结构方块后立刻停止激活。
        VoidSacrificeCircleMultiblock.buildInWorld(helper.getLevel(), altarPos);
        helper.assertTrue(VoidSacrificeCircleMultiblock.shouldEmitCrownParticles(helper.getLevel(), altarPos),
                "Formed circle must activate crown Lodestone particles even when altar is empty");

        helper.setBlock(altarRel.below(), Blocks.AIR);
        helper.assertFalse(VoidSacrificeCircleMultiblock.shouldEmitCrownParticles(helper.getLevel(), altarPos),
                "Breaking a required multiblock piece must immediately deactivate crown particles");
    }

    @GameTest(template = "small_arena", timeoutTicks = 60)
    public static void sharedTankCountsBurstsFromBothAltars(final GameTestHelper helper) {
        final BlockPos left = new BlockPos(4, 3, 7);
        final BlockPos right = new BlockPos(12, 3, 7);
        final BlockPos shared = new BlockPos(8, 3, 7);
        final BlockPos spare = right.south(3);
        final var level = helper.getLevel();
        helper.setBlock(left, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(right, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(shared, TheKerllos.VOID_MANA_TANK.get());
        helper.setBlock(spare, TheKerllos.VOID_MANA_TANK.get());
        final var second = (VoidSacrificeAltarBlockEntity) level.getBlockEntity(helper.absolutePos(right));
        final var full = (VoidManaTankBlockEntity) level.getBlockEntity(helper.absolutePos(shared));
        full.fill(new net.minecraftforge.fluids.FluidStack(ManaFluids.VOID.source.get(), 950),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        second.setTargetTank(full.getBlockPos());
        final var burst = new VoidManaBurstEntity(level, helper.absolutePos(left), full.getBlockPos(), 50);
        helper.assertTrue(level.addFreshEntity(burst), "The first altar's burst must be present");
        try {
            final var choice = AltarSacrificeEvents.resolveTarget(level, second.getBlockPos(), second);
            helper.assertTrue(choice != null && choice.getBlockPos().equals(helper.absolutePos(spare)),
                    "The second altar must count the reservation from the opposite end");
        } finally {
            burst.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "medium_arena", timeoutTicks = 40)
    public static void pulsePathChecksTheFenceAboveItsBlock(final GameTestHelper helper) {
        final BlockPos altar = new BlockPos(2, 3, 4);
        final BlockPos tank = altar.east(4);
        helper.setBlock(altar, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(tank, TheKerllos.VOID_MANA_TANK.get());
        final BlockPos start = helper.absolutePos(altar);
        final BlockPos end = helper.absolutePos(tank);
        helper.assertTrue(VoidManaBurstEntity.hasClearPath(helper.getLevel(), start, end),
                "The empty lane must reach the tank");
        helper.setBlock(altar.east(2), Blocks.OAK_FENCE);
        helper.assertFalse(VoidManaBurstEntity.hasClearPath(helper.getLevel(), start, end),
                "The extended collision shape of the fence must block the lane above it");
        helper.succeed();
    }

    @GameTest(template = "medium_arena", timeoutTicks = 60)
    public static void lockedBlockedTankSwitchesToClearTank(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(3, 3, 4);
        final BlockPos wallRel = new BlockPos(4, 4, 4);
        final BlockPos blockedTankRel = new BlockPos(5, 3, 4);
        final BlockPos clearTankRel = new BlockPos(3, 3, 2);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        final BlockPos blockedTankPos = helper.absolutePos(blockedTankRel);
        final BlockPos clearTankPos = helper.absolutePos(clearTankRel);

        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(8.0d))) {
            stale.discard();
        }
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(blockedTankRel, TheKerllos.VOID_MANA_TANK.get());
        helper.setBlock(clearTankRel, TheKerllos.VOID_MANA_TANK.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        final VoidManaTankBlockEntity blockedTank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(blockedTankPos);
        final VoidManaTankBlockEntity clearTank =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(clearTankPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
        altar.setTargetTank(blockedTankPos);

        // 在已锁定的储罐路径上建墙：resolveTarget 应立即切换到同范围内另一座无阻挡储罐，不再永久撞墙死锁。
        helper.setBlock(wallRel, Blocks.STONE);
        final VoidManaTankBlockEntity resolved = AltarSacrificeEvents.resolveTarget(helper.getLevel(), altarPos, altar);
        helper.assertTrue(resolved != null && clearTankPos.equals(resolved.getBlockPos()),
                "Blocked locked tank must immediately switch to an unobstructed tank in 9x9 range");
        helper.assertTrue(clearTankPos.equals(altar.getTargetTank()),
                "Altar targetTank must update to the unobstructed tank");

        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(clearTank.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                    "Switched clear tank must receive 50 mB, got " + clearTank.getFluid().getAmount());
            helper.assertTrue(blockedTank.getFluid().isEmpty(),
                    "Obstructed tank must remain empty after switching to clear tank");
            helper.succeed();
        });
    }

    @GameTest(template = "medium_arena", timeoutTicks = 100)
    public static void concurrentDeathsAndPartialTankOverflowPreserveAllMana(final GameTestHelper helper) {
        final BlockPos altarRel = new BlockPos(3, 3, 4);
        final BlockPos tankARel = new BlockPos(5, 3, 4);
        final BlockPos tankBRel = new BlockPos(3, 3, 2);
        final BlockPos altarPos = helper.absolutePos(altarRel);
        final BlockPos tankAPos = helper.absolutePos(tankARel);
        final BlockPos tankBPos = helper.absolutePos(tankBRel);

        for (final VoidManaBurstEntity stale : helper.getLevel().getEntitiesOfClass(
                VoidManaBurstEntity.class, new AABB(altarPos).inflate(8.0d))) {
            stale.discard();
        }
        helper.setBlock(altarRel, TheKerllos.VOID_SACRIFICE_ALTAR.get());
        helper.setBlock(tankARel, TheKerllos.VOID_MANA_TANK.get());
        helper.setBlock(tankBRel, TheKerllos.VOID_MANA_TANK.get());
        final VoidSacrificeAltarBlockEntity altar =
                (VoidSacrificeAltarBlockEntity) helper.getLevel().getBlockEntity(altarPos);
        final VoidManaTankBlockEntity tankA =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankAPos);
        final VoidManaTankBlockEntity tankB =
                (VoidManaTankBlockEntity) helper.getLevel().getBlockEntity(tankBPos);
        altar.setHeld(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));

        // 1. 并发同刻两连献祭：Tank A 仅剩 50 mB 空间（950/1000），第二发应计入在途魔力并直接分流给 Tank B。
        tankA.fill(new net.minecraftforge.fluids.FluidStack(ManaFluids.VOID.source.get(), 950),
                net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        altar.setTargetTank(tankAPos);
        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);
        AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);

        helper.runAfterDelay(25, () -> {
            helper.assertTrue(tankA.getFluid().getAmount() == VoidManaTankBlockEntity.CAPACITY,
                    "Tank A must reach exact 1000 mB, got " + tankA.getFluid().getAmount());
            helper.assertTrue(tankB.getFluid().getAmount() == AltarSacrificeEvents.VOID_MB_PER_SACRIFICE,
                    "Second concurrent burst must be routed to Tank B (50 mB), got " + tankB.getFluid().getAmount());

            // 2. 单发部分溢出改道：Tank A 仅剩 20 mB（980/1000），单发 50 mB 撞满 Tank A 后将剩余 30 mB 改道送达 Tank B。
            tankA.drain(20, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            tankB.drain(Integer.MAX_VALUE, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            altar.setTargetTank(tankAPos);
            AltarSacrificeEvents.sacrifice(helper.getLevel(), altarPos, altar);

            helper.runAfterDelay(35, () -> {
                helper.assertTrue(tankA.getFluid().getAmount() == VoidManaTankBlockEntity.CAPACITY,
                        "Tank A must top off to 1000 mB, got " + tankA.getFluid().getAmount());
                helper.assertTrue(tankB.getFluid().getAmount() == 30,
                        "Remaining 30 mB overflow must redirect to Tank B without loss, got "
                                + tankB.getFluid().getAmount());

                // 3. 命中已满储罐且无备选空罐：脉冲应消散且不抛异常。
                tankB.fill(new net.minecraftforge.fluids.FluidStack(ManaFluids.VOID.source.get(), 1000),
                        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                final VoidManaBurstEntity overflowBurst = new VoidManaBurstEntity(
                        helper.getLevel(), altarPos, tankAPos, AltarSacrificeEvents.VOID_MB_PER_SACRIFICE);
                helper.getLevel().addFreshEntity(overflowBurst);

                helper.runAfterDelay(20, () -> {
                    helper.assertTrue(overflowBurst.isRemoved(),
                            "Burst hitting full tank with no alternate tank must discard cleanly");
                    helper.assertTrue(tankA.getFluid().getAmount() == VoidManaTankBlockEntity.CAPACITY
                                    && tankB.getFluid().getAmount() == VoidManaTankBlockEntity.CAPACITY,
                            "Full tanks must stay at 1000 mB");
                    helper.succeed();
                });
            });
        });
    }

    private static void checkVoidSacrificeCircleIngredientsAndCompatGuards(final GameTestHelper helper) {
        // 1. 虚无献祭法阵 JEI 最低成型材料列表不含可选仪式基座（与虚无仪式阵口径一致）。
        final List<ItemStack> ingredients = VoidSacrificeCircleMultiblock.ingredients();
        helper.assertTrue(ingredients.size() == 3,
                "VoidSacrificeCircle ingredients must list 3 required materials, got " + ingredients.size());
        helper.assertTrue(ingredients.stream().noneMatch(s -> s.is(TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get())),
                "Optional void ritual pedestals must not be listed as required ingredients");

        // 2. VoidAbsorptionOptions 网络反序列化兼容不含 scale 的旧 24 字节数据包。
        final net.minecraft.network.FriendlyByteBuf legacyBuf =
                new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            legacyBuf.writeDouble(1.5d);
            legacyBuf.writeDouble(2.5d);
            legacyBuf.writeDouble(3.5d);
            final var parsed = io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions.Deserializer.INSTANCE
                    .fromNetwork(TheKerllos.VOID_ABSORPTION.get(), legacyBuf);
            helper.assertTrue(Math.abs(parsed.scale()
                            - io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions.DEFAULT_SCALE) < 1.0E-5f,
                    "Legacy 24-byte VoidAbsorptionOptions packet must fall back to DEFAULT_SCALE");
        } finally {
            legacyBuf.release();
        }

        // 3. VoidManaBurstEntity 缺省零速度 NBT 加载兜底：按 TargetTank 重算速度。
        final BlockPos originPos = helper.absolutePos(BlockPos.ZERO);
        final BlockPos targetPos = originPos.offset(3, 0, 0);
        final CompoundTag zeroVelTag = new CompoundTag();
        zeroVelTag.putInt("Mana", 50);
        zeroVelTag.putLong("SourceAltar", originPos.asLong());
        zeroVelTag.putLong("TargetTank", targetPos.asLong());
        final VoidManaBurstEntity loaded = new VoidManaBurstEntity(
                TheKerllos.VOID_MANA_BURST_ENTITY.get(), helper.getLevel());
        loaded.setPos(originPos.getX() + 0.5d, originPos.getY() + 1.37d, originPos.getZ() + 0.5d);
        loaded.load(zeroVelTag);
        helper.assertTrue(loaded.getDeltaMovement().lengthSqr() > 0.05d,
                "VoidManaBurstEntity loaded without Motion must recompute velocity toward TargetTank");

        // 4. en_us.json 补齐 3 个新增键且值非空。
        try (var stream = TheKerllos.class.getResourceAsStream("/assets/thekerllos/lang/en_us.json")) {
            helper.assertTrue(stream != null, "en_us.json resource must exist");
            final var json = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (final String key : new String[]{
                    "entity.thekerllos.void_mana_burst",
                    "jei.thekerllos.void_sacrifice_circle",
                    "message.thekerllos.void_sacrifice_circle.incomplete"
            }) {
                helper.assertTrue(json.has(key) && !json.get(key).getAsString().isBlank(),
                        "en_us.json must define non-blank key: " + key);
            }
        } catch (final java.io.IOException e) {
            helper.fail("Failed to read en_us.json: " + e.getMessage());
            return;
        }
    }
}
