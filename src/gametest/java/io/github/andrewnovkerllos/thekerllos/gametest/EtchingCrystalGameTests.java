// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock;
import io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * M3.6 回归测试：蚀刻基座前置校验、9×9 独占链接、0～16 座容量挡位（满配 66000）、
 * 单拆与拆台静默截断（不可复活）、1 秒批量供能，以及按魔力属性严格匹配的粒子连线配色与第四态脱敏。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class EtchingCrystalGameTests {
    private EtchingCrystalGameTests() {
    }

    private static void placeCrystalOnPedestal(final GameTestHelper helper, final BlockPos pedestalRel) {
        helper.setBlock(pedestalRel, TheKerllos.ETCHING_PEDESTAL.get());
        helper.setBlock(pedestalRel.above(), TheKerllos.MANA_GATHERING_CRYSTAL.get());
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void pedestalRequirement9x9RangeCapacityTiersAndSilentTruncation(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos tableRel = new BlockPos(7, 2, 7);
        final BlockPos tableAbs = helper.absolutePos(tableRel);
        helper.setBlock(tableRel, TheKerllos.FOUR_PHASE_ETCHING_TABLE.get());
        final var table = EtchingTableBlock.TableEntity.at(level, tableAbs);
        helper.assertTrue(table != null && table.getTotalCapacity() == 2000 && table.getLinkedCrystalCount() == 0,
                "无聚魔水晶时蚀刻台基础总容量必须为 2000");

        // 1. 直接放在普通方块上的聚魔水晶不得链接；换成蚀刻基座后立即生效，再拆基座立即解绑。
        final BlockPos testPedRel = new BlockPos(5, 2, 7);
        helper.setBlock(testPedRel, Blocks.STONE);
        helper.setBlock(testPedRel.above(), TheKerllos.MANA_GATHERING_CRYSTAL.get());
        final var sampleCrystal = ManaGatheringCrystalBlock.sampleItem();
        TheKerllos.MANA_GATHERING_CRYSTAL.get().setPlacedBy(
                level, helper.absolutePos(testPedRel.above()),
                TheKerllos.MANA_GATHERING_CRYSTAL.get().defaultBlockState(), null, sampleCrystal);
        helper.assertTrue(table.getLinkedCrystalCount() == 0 && table.getTotalCapacity() == 2000
                        && table.getTotalMana() == 0,
                "放在非蚀刻基座上的聚魔水晶不得链接，且自身魔力绝不得计入台内余额");

        helper.setBlock(testPedRel, TheKerllos.ETCHING_PEDESTAL.get());
        helper.assertTrue(table.getLinkedCrystalCount() == 1 && table.getTotalCapacity() == 6000
                        && table.getTotalMana() == 0,
                "下方替换为蚀刻基座后必须立即链接并扩容至 6000（仍不计入水晶自身魔力）");

        // 2. 9×9 边界（dx=4, dz=4）应有效，超界（dx=5）不得链接。
        final BlockPos corner9x9 = new BlockPos(11, 2, 11);
        final BlockPos outside9x9 = new BlockPos(12, 2, 7);
        placeCrystalOnPedestal(helper, outside9x9);
        helper.assertTrue(table.getLinkedCrystalCount() == 1 && table.getTotalCapacity() == 6000,
                "超出 9×9 范围（dx=5）的聚魔水晶不得链接");
        placeCrystalOnPedestal(helper, corner9x9);
        helper.assertTrue(table.getLinkedCrystalCount() == 2 && table.getTotalCapacity() == 10000,
                "9×9 边缘角（dx=4, dz=4）的聚魔水晶必须有效链接（2 座→10000）");

        // 清理前两处测试点，系统校验 0、1、2、5、10、16 与第 17 座备选水晶。
        helper.setBlock(testPedRel.above(), Blocks.AIR);
        helper.setBlock(testPedRel, Blocks.AIR);
        helper.setBlock(corner9x9.above(), Blocks.AIR);
        helper.setBlock(corner9x9, Blocks.AIR);
        helper.setBlock(outside9x9.above(), Blocks.AIR);
        helper.setBlock(outside9x9, Blocks.AIR);
        helper.assertTrue(table.getLinkedCrystalCount() == 0 && table.getTotalCapacity() == 2000,
                "拆光后应恢复基础 2000 容量");

        // 在 9×9 内布置 17 个不共列位置（覆盖 dy=0/1/2 三种高度），验证 1/2/5/10/16 挡位与 66000 满配上限。
        final List<BlockPos> spots = new ArrayList<>();
        final int[][] offsets = {
                {-4, 0, -4}, {-2, 0, -4}, {0, 0, -4}, {2, 0, -4}, {4, 0, -4},
                {-4, 0, -2}, {4, 0, -2},
                {-4, -1, 0}, {4, 1, 0}, // 分别测试下沉基座(水晶 dy=0)与抬高基座(水晶 dy=2)
                {-4, 0, 2}, {4, 0, 2},
                {-4, 0, 4}, {-2, 0, 4}, {0, 0, 4}, {2, 0, 4}, {4, 0, 4},
                {2, 0, 2} // 第 17 座备选
        };
        for (int i = 0; i < offsets.length; i++) {
            final BlockPos pedRel = tableRel.offset(offsets[i][0], offsets[i][1], offsets[i][2]);
            spots.add(pedRel);
            placeCrystalOnPedestal(helper, pedRel);
            final int n = i + 1;
            if (n == 1) helper.assertTrue(table.getTotalCapacity() == 6000, "1 座应为 6000");
            if (n == 2) helper.assertTrue(table.getTotalCapacity() == 10000, "2 座应为 10000");
            if (n == 5) helper.assertTrue(table.getTotalCapacity() == 22000, "5 座应为 22000");
            if (n == 10) helper.assertTrue(table.getTotalCapacity() == 42000, "10 座应为 42000");
            if (n == 16) helper.assertTrue(table.getTotalCapacity() == 66000, "16 座满配应为 66000");
            if (n == 17) {
                helper.assertTrue(table.getLinkedCrystalCount() == 16 && table.getTotalCapacity() == 66000,
                        "第 17 座超出满配上限时总容量必须封顶在 66000");
            }
        }

        // 拆掉其中 1 座已链接水晶：应自动吸纳第 17 座备选，保持 16 座 / 66000！
        helper.setBlock(spots.get(0).above(), Blocks.AIR);
        helper.assertTrue(table.getLinkedCrystalCount() == 16 && table.getTotalCapacity() == 66000,
                "拆掉 1 座后范围内仍有第 17 座未绑定水晶时应自动补位维持 66000");

        // 3. 充入 60000 本源魔力，再拆掉 2 座（16→14 座，上限 66000→58000）：必须静默截断为 58000。
        helper.assertTrue(table.injectMana(ManaAttribute.MANA1, 60000) == 60000
                        && table.getTotalMana() == 60000,
                "满配蚀刻台应能注入 60000 本源魔力");
        // 拆水晶 1 座 + 拆基座 1 座，同时覆盖两种缩容路径
        helper.setBlock(spots.get(1).above(), Blocks.AIR);
        helper.setBlock(spots.get(2), Blocks.AIR);
        helper.assertTrue(table.getLinkedCrystalCount() == 14
                        && table.getTotalCapacity() == 58000
                        && table.getTotalMana() == 58000,
                "16 座缩至 14 座（含单拆水晶与单拆基座）应静默截断为 58000，实际=" + table.getTotalMana());

        // 4. 拆台：解除全部 14 座链接，掉落物仅保留基础 2000 余额（56000 永久消失），重放重连后不复活。
        final var tableState = level.getBlockState(tableAbs);
        final LootParams.Builder lootBuilder = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(tableAbs))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.DIAMOND_PICKAXE))
                .withParameter(LootContextParams.BLOCK_ENTITY, table);
        final List<ItemStack> drops = tableState.getDrops(lootBuilder);
        helper.setBlock(tableRel, Blocks.AIR);
        for (int i = 3; i < spots.size(); i++) {
            final var ce = (ManaGatheringCrystalBlock.CrystalEntity) level.getBlockEntity(
                    helper.absolutePos(spots.get(i).above()));
            helper.assertTrue(ce != null && ce.getLinkedTable() == null,
                    "拆台后原属聚魔水晶必须全部解绑");
        }
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(TheKerllos.FOUR_PHASE_ETCHING_TABLE.get().asItem()),
                "拆台应掉落蚀刻台本体");
        final CompoundTag beTag = drops.get(0).getTagElement("BlockEntityTag");
        helper.assertTrue(beTag != null && beTag.getInt("LeftMana") + beTag.getInt("RightMana") == 2000,
                "拆台掉落物仅可保留基础容量 2000 余额");

        // 重放并载入 BlockEntityTag：重新链接 14 座后容量回升至 58000，但被截断的 56000 永不复活。
        helper.setBlock(tableRel, TheKerllos.FOUR_PHASE_ETCHING_TABLE.get());
        final var replaced = EtchingTableBlock.TableEntity.at(level, tableAbs);
        helper.assertTrue(replaced != null, "重放蚀刻台应成功");
        replaced.load(beTag);
        EtchingCrystalLinkManager.reconcileTable(level, tableAbs, replaced);
        helper.assertTrue(replaced.getLinkedCrystalCount() == 14
                        && replaced.getTotalCapacity() == 58000
                        && replaced.getTotalMana() == 2000
                        && replaced.getStoredAttribute() == ManaAttribute.MANA1,
                "重放并重连 14 座水晶后容量恢复 58000，但储魔必须停留在 2000（不可复活）");

        // 空台拆除不写冗余 BlockEntityTag
        replaced.consumeTableMana(2000);
        final List<ItemStack> emptyDrops = level.getBlockState(tableAbs).getDrops(
                new LootParams.Builder(level)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(tableAbs))
                        .withParameter(LootContextParams.TOOL, new ItemStack(Items.DIAMOND_PICKAXE))
                        .withParameter(LootContextParams.BLOCK_ENTITY, replaced));
        helper.assertTrue(emptyDrops.size() == 1 && emptyDrops.get(0).getTagElement("BlockEntityTag") == null,
                "空蚀刻台拆除不得写入冗余 BlockEntityTag");

        helper.succeed();
    }

    @GameTest(template = "small_arena", timeoutTicks = 40)
    public static void exclusiveOwnershipBatchSupplyAndBeamColors(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos tableARel = new BlockPos(4, 2, 7);
        final BlockPos tableBRel = new BlockPos(8, 2, 7);
        final BlockPos crystalPedRel = new BlockPos(7, 2, 7); // 距 B 仅 1 格，距 A 为 3 格
        final BlockPos tableAAbs = helper.absolutePos(tableARel);
        final BlockPos tableBAbs = helper.absolutePos(tableBRel);

        // 1. 独占归属：先放台 A 并放水晶，后放更近的台 B 不得抢夺既有有效绑定；拆台 A 后由台 B 接管。
        helper.setBlock(tableARel, TheKerllos.THREE_PHASE_ETCHING_TABLE.get());
        placeCrystalOnPedestal(helper, crystalPedRel);
        final var tableA = EtchingTableBlock.TableEntity.at(level, tableAAbs);
        helper.assertTrue(tableA != null && tableA.getLinkedCrystalCount() == 1, "台 A 应先绑定水晶");

        helper.setBlock(tableBRel, TheKerllos.FOUR_PHASE_ETCHING_TABLE.get());
        final var tableB = EtchingTableBlock.TableEntity.at(level, tableBAbs);
        helper.assertTrue(tableB != null && tableA.getLinkedCrystalCount() == 1 && tableB.getLinkedCrystalCount() == 0,
                "既有有效绑定优先，后放的更近台 B 不得抢走台 A 的水晶");

        helper.setBlock(tableARel, Blocks.AIR);
        helper.assertTrue(tableB.getLinkedCrystalCount() == 1 && tableB.getTotalCapacity() == 6000,
                "拆掉台 A 后释放的水晶必须立刻被范围内台 B 独占接管");

        // 2. 1 秒批量供能：左槽一次投入 64 份标准充能萤红混合粉（500×64=32000），台容量 6000 应立即吸收 12 份并留余 52 份。
        final ItemStack dustStack = new ItemStack(TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), 64);
        io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.set(
                io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.itemTag(dustStack),
                ManaAttribute.MANA1, 500);
        tableB.getItems().setStackInSlot(0, dustStack);
        helper.assertTrue(tableB.getTotalMana() == 6000
                        && tableB.getStoredAttribute() == ManaAttribute.MANA1
                        && tableB.getItems().getStackInSlot(0).getCount() == 52,
                "左槽批量供能应立即灌满 6000 容量并精准保留 52 份余料，实际 mana="
                        + tableB.getTotalMana() + " rem=" + tableB.getItems().getStackInSlot(0).getCount());

        // 清空左槽与余额，测试外接满储罐（1000 mB 虚无）绑定瞬间全量导入（双端守恒）。
        tableB.getItems().setStackInSlot(0, ItemStack.EMPTY);
        tableB.consumeTableMana(6000);
        final BlockPos tankRel = new BlockPos(10, 2, 7);
        final BlockPos tankAbs = helper.absolutePos(tankRel);
        helper.setBlock(tankRel, TheKerllos.VOID_MANA_TANK.get());
        final var tank = (VoidManaTankBlockEntity) level.getBlockEntity(tankAbs);
        helper.assertTrue(tank != null, "虚无储罐必须就绪");
        tank.fill(new FluidStack(ManaFluids.VOID.source.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
        tableB.bindTank(tankAbs);
        helper.assertTrue(tableB.getTotalMana() == 1000
                        && tableB.getStoredAttribute() == ManaAttribute.MANA2
                        && tank.getFluid().isEmpty(),
                "建立储罐绑定后必须立即全量导入 1000 mB 虚无魔力且双端守恒");

        // 3. 粒子连线颜色与魔力属性匹配校验（含空台、三系、第四态解锁/未解锁脱敏）。
        tableB.unbindTank();
        tableB.consumeTableMana(1000);
        helper.assertTrue(EtchingCrystalLinkManager.resolveBeamColor(tableB, true)
                        == EtchingCrystalLinkManager.COLOR_EMPTY_BEAM,
                "空台粒子连线应为无色微光");

        tableB.injectMana(ManaAttribute.MANA1, 100);
        helper.assertTrue(EtchingCrystalLinkManager.resolveBeamColor(tableB, true) == ManaTooltipText.colorOf(0),
                "本源魔力粒子连线应为本源翡翠绿");
        tableB.consumeTableMana(100);

        tableB.injectMana(ManaAttribute.MANA2, 100);
        helper.assertTrue(EtchingCrystalLinkManager.resolveBeamColor(tableB, true)
                        == EtchingCrystalLinkManager.COLOR_VOID_BEAM,
                "虚无魔力粒子连线应为虚无蓝");
        tableB.consumeTableMana(100);

        tableB.injectMana(ManaAttribute.MANA3, 100);
        helper.assertTrue(EtchingCrystalLinkManager.resolveBeamColor(tableB, true) == ManaTooltipText.colorOf(2),
                "衍构魔力粒子连线应为衍构红");
        tableB.consumeTableMana(100);

        tableB.injectMana(ManaAttribute.MANA4, 100);
        final CompoundTag syncTag = tableB.getUpdateTag();
        helper.assertTrue(!syncTag.contains("ManaType") && syncTag.getLongArray("LinkedCrystals").length == 1,
                "第四态区块同步不得下发 ManaType，但仍须同步已链接水晶列表");
        helper.assertTrue(EtchingCrystalLinkManager.resolveBeamColor(tableB, true) == 0xFFFFFF
                        && EtchingCrystalLinkManager.resolveBeamColor(tableB, false)
                        == EtchingCrystalLinkManager.COLOR_HIDDEN_FOURTH_BEAM,
                "第四态粒子连线对已解锁玩家呈纯白，对未解锁玩家必须脱敏为无色浅灰");

        helper.succeed();
    }
}
