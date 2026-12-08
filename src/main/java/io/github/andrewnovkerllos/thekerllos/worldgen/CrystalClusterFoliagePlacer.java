// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;

import java.util.ArrayList;
import java.util.List;

/**
 * 水晶簇型树冠生成器：
 * <ul>
 *     <li>四周按欧氏圆半径削圆，避免方正轮廓；</li>
 *     <li>主体多为「破碎水晶簇型」（带方向性切面缺口与参差晶刺），有概率为「完整水晶簇型」（对称多棱晶簇与高耸晶尖）；</li>
 *     <li>1×1 水平半径 3–5、垂直 4–6 层；2×2 按 1.7 倍向上取整扩展为水平半径 6–9、垂直 7–11 层；树冠垂直偏移为 0；</li>
 *     <li>树冠底缘末端随机生成 1–3 格高的下垂叶。</li>
 * </ul>
 */
public final class CrystalClusterFoliagePlacer extends FoliagePlacer {
    public static final Codec<CrystalClusterFoliagePlacer> CODEC = RecordCodecBuilder.create(instance ->
            foliagePlacerParts(instance)
                    .and(IntProvider.codec(1, 16).fieldOf("height").forGetter(p -> p.height))
                    .and(Codec.floatRange(0.0f, 1.0f).fieldOf("intact_chance").forGetter(p -> p.intactChance))
                    .and(Codec.floatRange(0.0f, 1.0f).fieldOf("hanging_chance").forGetter(p -> p.hangingChance))
                    .and(Codec.intRange(0, 6).fieldOf("hanging_max_length").forGetter(p -> p.hangingMaxLength))
                    .apply(instance, CrystalClusterFoliagePlacer::new));

    private final IntProvider height;
    private final float intactChance;
    private final float hangingChance;
    private final int hangingMaxLength;

    public CrystalClusterFoliagePlacer(final IntProvider radius,
                                       final IntProvider offset,
                                       final IntProvider height,
                                       final float intactChance,
                                       final float hangingChance,
                                       final int hangingMaxLength) {
        super(radius, offset);
        this.height = height;
        this.intactChance = intactChance;
        this.hangingChance = hangingChance;
        this.hangingMaxLength = hangingMaxLength;
    }

    @Override
    protected FoliagePlacerType<?> type() {
        return TheKerllos.CRYSTAL_CLUSTER_FOLIAGE_PLACER.get();
    }

    @Override
    protected void createFoliage(final LevelSimulatedReader level,
                                 final FoliageSetter foliageSetter,
                                 final RandomSource random,
                                 final TreeConfiguration config,
                                 final int maxFreeTreeHeight,
                                 final FoliageAttachment attachment,
                                 final int foliageHeight,
                                 final int foliageRadius,
                                 final int offset) {
        final boolean doubleTrunk = attachment.doubleTrunk();
        final boolean isSubCrown = !doubleTrunk && attachment.radiusOffset() < 0;
        final int effectiveRadius = Math.max(2, foliageRadius + attachment.radiusOffset());
        final int layers = isSubCrown
                ? Math.max(3, (int) Math.ceil(foliageHeight * 0.45))
                : Math.max(3, foliageHeight);

        final boolean intact = random.nextFloat() < intactChance;
        final double phase = random.nextDouble() * Math.PI * 2.0;

        // 破碎水晶簇型：2–3 个方向性崩裂切面 + 少量外突晶刺角
        final int fractureCount = intact ? 0 : (2 + random.nextInt(2));
        final double[] fractureAngles = new double[fractureCount];
        final double[] fractureWidths = new double[fractureCount];
        final double[] fractureDepths = new double[fractureCount];
        for (int i = 0; i < fractureCount; i++) {
            fractureAngles[i] = phase + i * (Math.PI * 2.0 / fractureCount) + (random.nextDouble() - 0.5) * 0.6;
            fractureWidths[i] = 0.42 + random.nextDouble() * 0.30;
            fractureDepths[i] = 0.30 + random.nextDouble() * 0.22;
        }
        final int shardCount = intact ? 5 : 4;
        final double[] shardAngles = new double[shardCount];
        for (int i = 0; i < shardCount; i++) {
            shardAngles[i] = phase + i * (Math.PI * 2.0 / shardCount) + (intact ? 0.0 : (random.nextDouble() - 0.5) * 0.35);
        }

        // 树冠垂直偏移为 0；1×1 树干伸入冠底 2 层，2×2 主干伸入 3 层，侧枝子冠伸入 2 层以完整包住上翘枝干与弯肘。
        final int overlap = doubleTrunk ? 3 : 2;
        final BlockPos origin = attachment.pos().above(offset);
        final int baseY = origin.getY() - overlap;
        final double centerX = doubleTrunk ? 0.5 : 0.0;
        final double centerZ = doubleTrunk ? 0.5 : 0.0;
        final int minCoord = -effectiveRadius;
        final int maxCoord = effectiveRadius + (doubleTrunk ? 1 : 0);

        final List<BlockPos> rimHangCandidates = new ArrayList<>();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int layer = 0; layer < layers; layer++) {
            final double t = layers <= 1 ? 0.0 : (double) layer / (layers - 1);
            final double baseLayerR = computeCrystalProfileRadius(effectiveRadius, t, doubleTrunk);
            final int y = baseY + layer;

            for (int dx = minCoord; dx <= maxCoord; dx++) {
                for (int dz = minCoord; dz <= maxCoord; dz++) {
                    final double rx = dx - centerX;
                    final double rz = dz - centerZ;
                    final double dist = Math.hypot(rx, rz);
                    final double angle = Math.atan2(rz, rx);

                    double localMaxR = baseLayerR;
                    if (intact) {
                        // 完整水晶簇：平滑圆周叠加温和的 5 棱晶体立面，顶层收束成锐利晶尖
                        final double facet = 1.0 + 0.07 * Math.cos(5.0 * (angle - phase));
                        localMaxR = baseLayerR * facet;
                    } else {
                        // 破碎水晶簇：在崩裂扇区切出利落断口，其余棱角略带晶刺
                        double scale = 1.0;
                        for (int f = 0; f < fractureCount; f++) {
                            final double dAng = angularDistance(angle, fractureAngles[f]);
                            if (dAng < fractureWidths[f]) {
                                // 中上层断口更深，底层保留内撑包裹防漏骨
                                final double heightFactor = t >= 0.30 ? 1.0 : 0.45;
                                final double falloff = 1.0 - (dAng / fractureWidths[f]);
                                scale -= fractureDepths[f] * heightFactor * falloff;
                            }
                        }
                        // 未崩裂的晶棱微微外突形成参差晶簇感（限制不超过 effectiveRadius 以严守半径范围）
                        for (final double sAng : shardAngles) {
                            if (angularDistance(angle, sAng) < 0.24 && t > 0.20 && t < 0.85) {
                                scale += 0.09;
                            }
                        }
                        // 保护树冠内部原木核心与下腹内撑：破碎切面不得切穿内撑安全半径，避免树干或内撑裸露
                        final double safeInnerR = computeProtectedCoreRadius(effectiveRadius, layer, doubleTrunk, isSubCrown);
                        localMaxR = Math.min(effectiveRadius, Math.max(safeInnerR, baseLayerR * scale));
                        // 破碎晶尖顶部允许外圈轻微斜断，但始终保留中心原木芯正上方的完整树叶封顶
                        final double protectedCapR = doubleTrunk ? 1.55 : 1.05;
                        if (t > 0.88 && dist > protectedCapR && random.nextFloat() < 0.35f) {
                            continue;
                        }
                    }

                    // 严格以欧氏圆距离判定（四周尽量削圆），且不超过本树有效半径上限
                    final double clampedR = Math.min(effectiveRadius, localMaxR);
                    if (dist <= clampedR + 0.22) {
                        cursor.set(origin.getX() + dx, y, origin.getZ() + dz);
                        if (tryPlaceLeaf(level, foliageSetter, random, config, cursor)) {
                            // 树冠底缘外圈（第 0 层外缘或第 1 层最外缘）作为下垂叶候选点
                            if ((layer == 0 && dist >= clampedR * 0.55)
                                    || (layer == 1 && dist >= clampedR * 0.82)) {
                                rimHangCandidates.add(cursor.immutable());
                            }
                        }
                    }
                }
            }
        }

        // 侧枝子冠兜底：确保上翘枝顶（origin.below()）顶面与四侧面均有树叶完整包裹
        if (isSubCrown) {
            final BlockPos tipLog = origin.below();
            tryPlaceLeaf(level, foliageSetter, random, config, origin);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        tryPlaceLeaf(level, foliageSetter, random, config, tipLog.offset(dx, 0, dz));
                        tryPlaceLeaf(level, foliageSetter, random, config, tipLog.offset(dx, -1, dz));
                    }
                }
            }
        }

        // 在树冠末端随机生成 1–3 格高度的下垂叶
        if (hangingMaxLength > 0 && hangingChance > 0.0f) {
            for (final BlockPos anchor : rimHangCandidates) {
                if (random.nextFloat() >= hangingChance) {
                    continue;
                }
                final int maxAllowed = computeSafeHangLength(anchor, origin, effectiveRadius, doubleTrunk, isSubCrown);
                if (maxAllowed <= 0) {
                    continue;
                }
                final int hangLen = 1 + random.nextInt(maxAllowed);
                for (int step = 1; step <= hangLen; step++) {
                    final BlockPos hangPos = anchor.below(step);
                    if (!TreeFeature.validTreePos(level, hangPos)) {
                        break;
                    }
                    if (!tryPlaceLeaf(level, foliageSetter, random, config, hangPos)) {
                        break;
                    }
                }
            }
        }
    }

    /**
     * 计算当前层的受保护内核半径：确保破碎水晶簇切面不会削穿冠内原木芯或承重内撑，避免原木外露。
     */
    private static double computeProtectedCoreRadius(final int effectiveRadius,
                                                     final int layer,
                                                     final boolean doubleTrunk,
                                                     final boolean isSubCrown) {
        if (isSubCrown) {
            return layer <= 2 ? 1.6 : 1.05;
        }
        if (!doubleTrunk) {
            if (layer <= 2) {
                return Math.max(1.6, effectiveRadius - 1.2);
            }
            return 1.05;
        }
        // 2×2：第 0–2 层保护下腹辐射内撑（半径 <= R-2）；第 3–4 层保护中层十字内撑；上层保护 2×2 中心芯
        if (layer <= 2) {
            return Math.max(2.5, effectiveRadius - 1.5);
        }
        if (layer <= 4) {
            return Math.max(2.5, Math.min(5.2, effectiveRadius - 2.0));
        }
        return 1.55;
    }

    /**
     * 计算水晶簇各高度层的基准圆半径：底缘微收（晶底倒角）、中下部最宽、中上部收束成水晶尖簇。
     */
    private static double computeCrystalProfileRadius(final int effectiveRadius,
                                                      final double t,
                                                      final boolean doubleTrunk) {
        if (t < 0.18) {
            // 晶簇底部倒角：从 0.88R 过渡至 1.0R，确保下腹内撑被底层树叶严密托底
            return effectiveRadius * (0.88 + 0.12 * (t / 0.18));
        }
        if (t <= 0.42) {
            // 晶簇最宽腰身
            return effectiveRadius;
        }
        // 中上部向晶尖锐利收束（指数 < 1 呈现利落的水晶棱锥轮廓，避免顶部过胖导致外缘超距）
        final double upperT = (t - 0.42) / 0.58;
        final double tipRadius = doubleTrunk ? 1.35 : 0.65;
        return tipRadius + (effectiveRadius - tipRadius) * (1.0 - Math.pow(upperT, 0.88));
    }

    /**
     * 结合树干内撑几何保守估算该边缘位置可安全下垂的最大长度（1–3 格），
     * 确保下垂叶末端在原版 LeavesBlock（最大曼哈顿距离 6）内绝不误枯萎。
     */
    private int computeSafeHangLength(final BlockPos anchor,
                                      final BlockPos origin,
                                      final int effectiveRadius,
                                      final boolean doubleTrunk,
                                      final boolean isSubCrown) {
        final int dx = anchor.getX() - origin.getX();
        final int dz = anchor.getZ() - origin.getZ();
        final int supportY = doubleTrunk ? origin.getY() - 2 : origin.getY() - 1;
        final int minLogDist;
        if (!doubleTrunk) {
            int best = Math.abs(dx) + Math.abs(dz);
            if (!isSubCrown) {
                // 1×1 主冠内撑位于 y = origin - 1：中心 (0,0) + 4 正方向 reach=min(2,R-2) + R>=5 时的 4 对角 reach=2
                final int cReach = Math.min(2, Math.max(0, effectiveRadius - 2));
                best = Math.min(best, Math.abs(Math.abs(dx) - cReach) + Math.abs(dz));
                best = Math.min(best, Math.abs(dx) + Math.abs(Math.abs(dz) - cReach));
                if (effectiveRadius >= 5) {
                    best = Math.min(best, Math.abs(Math.abs(dx) - 2) + Math.abs(Math.abs(dz) - 2));
                }
            }
            minLogDist = best + Math.abs(anchor.getY() - supportY);
        } else {
            // 2×2 内撑：2×2 芯 + 4 正方向 spokeReach + 4 对角 diagReach（+ R>=8 叉点）
            final int ox = dx <= 0 ? 0 : 1;
            final int oz = dz <= 0 ? 0 : 1;
            int best = Math.abs(dx - ox) + Math.abs(dz - oz);
            final int spoke = Math.max(2, effectiveRadius - 3);
            best = Math.min(best, Math.abs(dx + spoke) + Math.abs(dz - oz));
            best = Math.min(best, Math.abs(dx - (1 + spoke)) + Math.abs(dz - oz));
            best = Math.min(best, Math.abs(dx - ox) + Math.abs(dz + spoke));
            best = Math.min(best, Math.abs(dx - ox) + Math.abs(dz - (1 + spoke)));
            final int diag = Math.max(1, (int) Math.floor((effectiveRadius - 2.6) / Math.sqrt(2.0)));
            final int sx = dx <= 0 ? -1 : 1;
            final int sz = dz <= 0 ? -1 : 1;
            for (int step = 1; step <= diag; step++) {
                best = Math.min(best, Math.abs(dx - (ox + sx * step)) + Math.abs(dz - (oz + sz * step)));
            }
            if (effectiveRadius >= 8) {
                final int mid = Math.max(2, diag - 1);
                best = Math.min(best, Math.abs(dx - (ox + sx * (mid + 1))) + Math.abs(dz - (oz + sz * (mid - 1))));
                best = Math.min(best, Math.abs(dx - (ox + sx * (mid - 1))) + Math.abs(dz - (oz + sz * (mid + 1))));
            }
            minLogDist = best + Math.abs(anchor.getY() - supportY);
        }
        final int budget = 6 - minLogDist;
        return Math.max(0, Math.min(hangingMaxLength, budget));
    }

    private static double angularDistance(final double a, final double b) {
        double diff = Math.abs(a - b) % (Math.PI * 2.0);
        return diff > Math.PI ? (Math.PI * 2.0 - diff) : diff;
    }

    @Override
    public int foliageHeight(final RandomSource random, final int treeHeight, final TreeConfiguration config) {
        return this.height.sample(random);
    }

    @Override
    protected boolean shouldSkipLocation(final RandomSource random,
                                         final int localX,
                                         final int localY,
                                         final int localZ,
                                         final int range,
                                         final boolean large) {
        return false;
    }
}
