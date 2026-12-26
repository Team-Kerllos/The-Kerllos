// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock;
import io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 聚魔水晶 ↔ 蚀刻台独占链接管理器（9×9 判定区，单台最多链接 16 座，满配总容量 66000）。
 *
 * <p>核心规则：</p>
 * <ul>
 *     <li>聚魔水晶必须直接置于 {@link TheKerllos#ETCHING_PEDESTAL 蚀刻基座} 正上方才有效；</li>
 *     <li>以蚀刻台为中心 9×9 水平范围（dx, dz ∈ [-4, 4]，不含中心正上方）、水晶高度 dy ∈ [0, 2]（即基座位于 dy ∈ [-1, 1]）；</li>
 *     <li>同一水平 (x, z) 列每座蚀刻台仅计 1 座水晶；每座水晶同时仅服务 1 座蚀刻台（既有有效绑定优先，新水晶择近并按坐标确定性裁定）；</li>
 *     <li>事件驱动维护（摆放/拆除/重加载时核验），不逐刻扫描；跨区块未加载时不转让归属、不误判缩容；</li>
 *     <li>拆除水晶或基座时立即按新容量静默截断台内超额储魔；拆除蚀刻台时解绑全部水晶并按基础容量 2000 静默截断。</li>
 * </ul>
 */
public final class EtchingCrystalLinkManager {
    /** 9×9 判定区半径（dx, dz ∈ [-4, 4]）。 */
    public static final int SEARCH_RADIUS = 4;
    /** 聚魔水晶相对蚀刻台的最小/最大高度差（对应下方蚀刻基座位于 dy ∈ [-1, 1]）。 */
    public static final int MIN_CRYSTAL_DY = 0;
    public static final int MAX_CRYSTAL_DY = 2;
    /** 单座蚀刻台最多链接的聚魔水晶数量：2000 + 16 × 4000 = 66000。 */
    public static final int MAX_LINKED_CRYSTALS = 16;
    /** 单座聚魔水晶带来的单侧容量加成（双侧合计 +4000）。 */
    public static final int SIDE_CAPACITY_PER_CRYSTAL = 2000;
    /** 空台粒子连线无色微光 RGB。 */
    public static final int COLOR_EMPTY_BEAM = 0xD6DFF0;
    /** 虚无魔力粒子连线 RGB（与南柱及光球辉光一致）。 */
    public static final int COLOR_VOID_BEAM = 0x3A46F2;
    /** 未解锁第四态时的无色替代 RGB（与 EtchingTableRenderer 一致）。 */
    public static final int COLOR_HIDDEN_FOURTH_BEAM = 0xA5A5A5;

    /** 按蚀刻台当前魔力属性与观察者第四态权限计算粒子连线 RGB。 */
    public static int resolveBeamColor(final EtchingTableBlock.TableEntity table, final boolean fourthKnown) {
        if (table.getTotalMana() <= 0) {
            return COLOR_EMPTY_BEAM;
        }
        final io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute stored = table.getStoredAttribute();
        if (stored == null) {
            return fourthKnown ? 0xFFFFFF : COLOR_HIDDEN_FOURTH_BEAM;
        }
        return switch (stored) {
            case MANA1 -> io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.colorOf(0);
            case MANA2 -> COLOR_VOID_BEAM;
            case MANA3 -> io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText.colorOf(2);
            case MANA4 -> fourthKnown ? 0xFFFFFF : COLOR_HIDDEN_FOURTH_BEAM;
        };
    }

    private static final Comparator<BlockPos> COORD_ORDER = Comparator
            .<BlockPos>comparingInt(BlockPos::getX)
            .thenComparingInt(BlockPos::getY)
            .thenComparingInt(BlockPos::getZ);

    private EtchingCrystalLinkManager() {
    }

    /** 给定有效水晶数对应的单侧容量（总容量为其 2 倍，满配 66000）。 */
    public static int sideCapacityForCount(final int crystalCount) {
        final int clamped = Math.max(0, Math.min(MAX_LINKED_CRYSTALS, crystalCount));
        return EtchingTableBlock.TableEntity.DEFAULT_MANA_CAPACITY + clamped * SIDE_CAPACITY_PER_CRYSTAL;
    }

    /** 给定有效水晶数对应的总容量（0→2000，1→6000，16→66000）。 */
    public static int totalCapacityForCount(final int crystalCount) {
        return sideCapacityForCount(crystalCount) * 2;
    }

    /** 判断水晶坐标是否位于蚀刻台的 9×9 × dy∈[0,2] 有效判定区内。 */
    public static boolean isInRange(final BlockPos tablePos, final BlockPos crystalPos) {
        final int dx = crystalPos.getX() - tablePos.getX();
        final int dy = crystalPos.getY() - tablePos.getY();
        final int dz = crystalPos.getZ() - tablePos.getZ();
        if (dx == 0 && dz == 0) {
            return false;
        }
        return Math.abs(dx) <= SEARCH_RADIUS
                && Math.abs(dz) <= SEARCH_RADIUS
                && dy >= MIN_CRYSTAL_DY
                && dy <= MAX_CRYSTAL_DY;
    }

    /** 判断该位置是否为已加载且正下方为蚀刻基座的有效聚魔水晶。 */
    public static boolean isEligibleCrystal(final Level level, final BlockPos crystalPos) {
        final BlockPos below = crystalPos.below();
        if (!level.isLoaded(crystalPos) || !level.isLoaded(below)) {
            return false;
        }
        return level.getBlockState(crystalPos).is(TheKerllos.MANA_GATHERING_CRYSTAL.get())
                && level.getBlockState(below).is(TheKerllos.ETCHING_PEDESTAL.get())
                && level.getBlockEntity(crystalPos) instanceof ManaGatheringCrystalBlock.CrystalEntity;
    }

    private static long columnKey(final BlockPos pos) {
        return (((long) pos.getX()) << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
    }

    /** 判断该水晶是否已被另一座有效（或当前未加载）的蚀刻台独占占用。 */
    private static boolean isOwnedByOtherTable(final ServerLevel level,
                                               final ManaGatheringCrystalBlock.CrystalEntity crystal,
                                               final BlockPos selfTablePos) {
        final BlockPos ownerPos = crystal.getLinkedTable();
        if (ownerPos == null || ownerPos.equals(selfTablePos)) {
            return false;
        }
        // 既有归属所在区块暂时未加载时不得抢占。
        if (!level.isLoaded(ownerPos)) {
            return true;
        }
        if (!isInRange(ownerPos, crystal.getBlockPos())) {
            crystal.setLinkedTable(null);
            return false;
        }
        final EtchingTableBlock.TableEntity owner = EtchingTableBlock.TableEntity.at(level, ownerPos);
        if (owner == null || owner.isRemoved()) {
            crystal.setLinkedTable(null);
            return false;
        }
        if (owner.hasLinkedCrystal(crystal.getBlockPos())) {
            return true;
        }
        // 原属台记录中已无此水晶，视为陈旧指向，可清理并重新认领。
        crystal.setLinkedTable(null);
        return false;
    }

    /**
     * 核验并补全指定蚀刻台在 9×9 范围内的全部聚魔水晶链接，更新容量并在缩容时静默截断超额储魔。
     * 未加载区块内的既有链接保持不动，不因区块卸载误判缩容。
     */
    public static void reconcileTable(final ServerLevel level, final BlockPos tablePos,
                                      final EtchingTableBlock.TableEntity table) {
        if (table.isRemoved()) {
            return;
        }
        final List<BlockPos> kept = new ArrayList<>(MAX_LINKED_CRYSTALS);
        final Set<Long> usedColumns = new HashSet<>();
        final Set<BlockPos> seen = new HashSet<>();

        // 1. 保留所有仍有效（或区块暂未加载）的既有链接。
        for (final BlockPos cPos : table.getLinkedCrystalsSnapshot()) {
            if (kept.size() >= MAX_LINKED_CRYSTALS || !seen.add(cPos) || !isInRange(tablePos, cPos)) {
                continue;
            }
            final long col = columnKey(cPos);
            if (usedColumns.contains(col)) {
                continue;
            }
            if (!level.isLoaded(cPos) || !level.isLoaded(cPos.below())) {
                kept.add(cPos);
                usedColumns.add(col);
                continue;
            }
            if (!isEligibleCrystal(level, cPos)) {
                if (level.getBlockEntity(cPos) instanceof ManaGatheringCrystalBlock.CrystalEntity ce
                        && tablePos.equals(ce.getLinkedTable())) {
                    ce.setLinkedTable(null);
                }
                continue;
            }
            final var ce = (ManaGatheringCrystalBlock.CrystalEntity) level.getBlockEntity(cPos);
            if (ce == null || isOwnedByOtherTable(level, ce, tablePos)) {
                continue;
            }
            ce.setLinkedTable(tablePos);
            kept.add(cPos);
            usedColumns.add(col);
        }

        // 2. 若未满 16 座，在 9×9 已加载范围内按距离与固定坐标顺序吸纳未绑定的有效水晶。
        if (kept.size() < MAX_LINKED_CRYSTALS) {
            final List<BlockPos> candidates = new ArrayList<>();
            for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
                for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    final int x = tablePos.getX() + dx;
                    final int z = tablePos.getZ() + dz;
                    final long col = (((long) x) << 32) ^ (z & 0xFFFFFFFFL);
                    if (usedColumns.contains(col)) {
                        continue;
                    }
                    for (int dy = MIN_CRYSTAL_DY; dy <= MAX_CRYSTAL_DY; dy++) {
                        final BlockPos cPos = new BlockPos(x, tablePos.getY() + dy, z);
                        if (seen.contains(cPos) || !isEligibleCrystal(level, cPos)) {
                            continue;
                        }
                        final var ce = (ManaGatheringCrystalBlock.CrystalEntity) level.getBlockEntity(cPos);
                        if (ce == null || isOwnedByOtherTable(level, ce, tablePos)) {
                            continue;
                        }
                        candidates.add(cPos);
                    }
                }
            }
            candidates.sort(Comparator
                    .comparingDouble((BlockPos p) -> p.distSqr(tablePos))
                    .thenComparing(COORD_ORDER));
            for (final BlockPos cPos : candidates) {
                if (kept.size() >= MAX_LINKED_CRYSTALS) {
                    break;
                }
                final long col = columnKey(cPos);
                if (usedColumns.contains(col)) {
                    continue;
                }
                if (level.getBlockEntity(cPos) instanceof ManaGatheringCrystalBlock.CrystalEntity ce) {
                    ce.setLinkedTable(tablePos);
                    kept.add(cPos);
                    usedColumns.add(col);
                }
            }
        }

        table.applyLinkedCrystals(kept);
    }

    /**
     * 当聚魔水晶或其正下方蚀刻基座被放置/拆除时触发：
     * 有效则按独占与就近规则认领，失效则立即从原属蚀刻台解绑并静默截断超额魔力。
     */
    public static void onCrystalOrPedestalChanged(final ServerLevel level, final BlockPos crystalPos) {
        onCrystalOrPedestalChanged(level, crystalPos, null);
    }

    public static void onCrystalOrPedestalChanged(final ServerLevel level, final BlockPos crystalPos,
                                                  @Nullable final BlockPos knownPreviousOwner) {
        final BlockPos immutableCrystal = crystalPos.immutable();
        if (isEligibleCrystal(level, immutableCrystal)) {
            final var ce = (ManaGatheringCrystalBlock.CrystalEntity) level.getBlockEntity(immutableCrystal);
            if (ce == null) {
                return;
            }
            final BlockPos existingOwner = ce.getLinkedTable();
            if (existingOwner != null) {
                if (!level.isLoaded(existingOwner)) {
                    return;
                }
                if (isInRange(existingOwner, immutableCrystal)) {
                    final var ownerTable = EtchingTableBlock.TableEntity.at(level, existingOwner);
                    if (ownerTable != null && !ownerTable.isRemoved()
                            && ownerTable.hasLinkedCrystal(immutableCrystal)) {
                        return;
                    }
                }
                ce.setLinkedTable(null);
                final var staleOwner = EtchingTableBlock.TableEntity.at(level, existingOwner);
                if (staleOwner != null && !staleOwner.isRemoved()) {
                    reconcileTable(level, existingOwner, staleOwner);
                }
            }
            bindCrystalToNearestEligibleTable(level, immutableCrystal, ce);
            return;
        }

        // 失效分支：清除残余指向，并通知原属及范围内可能记录了此坐标的蚀刻台立即解绑并静默截断。
        final Set<BlockPos> affectedTables = new LinkedHashSet<>();
        if (knownPreviousOwner != null) {
            affectedTables.add(knownPreviousOwner);
        }
        if (level.isLoaded(immutableCrystal)
                && level.getBlockEntity(immutableCrystal) instanceof ManaGatheringCrystalBlock.CrystalEntity ce) {
            final BlockPos owner = ce.getLinkedTable();
            if (owner != null) {
                affectedTables.add(owner);
                ce.setLinkedTable(null);
            }
        }
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int dy = -MAX_CRYSTAL_DY; dy <= -MIN_CRYSTAL_DY; dy++) {
                    final BlockPos tPos = immutableCrystal.offset(dx, dy, dz);
                    final var table = EtchingTableBlock.TableEntity.at(level, tPos);
                    if (table != null && !table.isRemoved() && table.hasLinkedCrystal(immutableCrystal)) {
                        affectedTables.add(tPos.immutable());
                    }
                }
            }
        }
        for (final BlockPos tPos : affectedTables) {
            final var table = EtchingTableBlock.TableEntity.at(level, tPos);
            if (table != null && !table.isRemoved()) {
                reconcileTable(level, tPos, table);
            }
        }
    }

    private static void bindCrystalToNearestEligibleTable(final ServerLevel level,
                                                          final BlockPos crystalPos,
                                                          final ManaGatheringCrystalBlock.CrystalEntity crystal) {
        final List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int dy = -MAX_CRYSTAL_DY; dy <= -MIN_CRYSTAL_DY; dy++) {
                    final BlockPos tPos = crystalPos.offset(dx, dy, dz);
                    final var table = EtchingTableBlock.TableEntity.at(level, tPos);
                    if (table == null || table.isRemoved()) {
                        continue;
                    }
                    if (table.getLinkedCrystalCount() >= MAX_LINKED_CRYSTALS) {
                        continue;
                    }
                    if (table.hasLinkedCrystalInColumn(crystalPos.getX(), crystalPos.getZ())) {
                        continue;
                    }
                    candidates.add(tPos.immutable());
                }
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        candidates.sort(Comparator
                .comparingDouble((BlockPos t) -> t.distSqr(crystalPos))
                .thenComparing(COORD_ORDER));
        final BlockPos chosenPos = candidates.get(0);
        final var chosenTable = EtchingTableBlock.TableEntity.at(level, chosenPos);
        if (chosenTable != null && !chosenTable.isRemoved()) {
            crystal.setLinkedTable(chosenPos);
            final List<BlockPos> updated = new ArrayList<>(chosenTable.getLinkedCrystalsSnapshot());
            if (!updated.contains(crystalPos)) {
                updated.add(crystalPos);
            }
            chosenTable.applyLinkedCrystals(updated);
        }
    }

    /** 拆除蚀刻台时（须在 super.onRemove 移除方块实体之后调用）解绑原属水晶并允许附近其他蚀刻台接管获释水晶。 */
    public static void releaseCrystalsAfterTableRemoval(final ServerLevel level, final BlockPos removedTablePos,
                                                        final List<BlockPos> previouslyLinked) {
        for (final BlockPos cPos : previouslyLinked) {
            if (!level.isLoaded(cPos)) {
                continue;
            }
            if (level.getBlockEntity(cPos) instanceof ManaGatheringCrystalBlock.CrystalEntity ce
                    && removedTablePos.equals(ce.getLinkedTable())) {
                ce.setLinkedTable(null);
                onCrystalOrPedestalChanged(level, cPos);
            }
        }
    }
}
