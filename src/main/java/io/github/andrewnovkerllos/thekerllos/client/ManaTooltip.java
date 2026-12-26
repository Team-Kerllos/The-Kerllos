// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.datafixers.util.Either;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingData;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingRegistry;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingTargets;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.item.TidalOathItem;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import io.github.andrewnovkerllos.thekerllos.mana.ManaSpectrum;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 为含魔物品提供动态流光魔力值文字，并为所有携带魔力的武器提供按比例流动的霓虹边框。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class ManaTooltip {
    private ManaTooltip() {
    }

    @SubscribeEvent
    public static void onItemTooltip(final ItemTooltipEvent event) {
        if (event.getItemStack().is(TheKerllos.KERLLOS_BLADE.get())) {
            event.getToolTip().add(Screen.hasShiftDown()
                    ? Component.translatable("tooltip.thekerllos.ice_blade.effect").withStyle(ChatFormatting.AQUA)
                    : Component.translatable("tooltip.thekerllos.ice_blade.shift").withStyle(ChatFormatting.GRAY));
        }
        if (event.getItemStack().is(TheKerllos.VOID_BLADE.get())) {
            if (Screen.hasShiftDown()) {
                for (String line : new String[]{"ability", "mark", "cast", "drain", "finish"}) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.void_blade." + line)
                            .withStyle(style -> style.withColor(0xADA7F7)));
                }
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (event.getItemStack().is(TheKerllos.USURPER.get())) {
            var key = ActiveSkillKey.KEY.getTranslatedKeyMessage();
            event.getToolTip().add(Component.translatable("tooltip.thekerllos.usurper.controls", key)
                    .withStyle(style -> style.withColor(0xADA7F7)));
            if (Screen.hasShiftDown()) {
                for (String line : new String[]{"shot", "mark", "second", "third", "fourth", "cast", "stun", "fragile", "bonus"}) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.usurper." + line)
                            .withStyle(style -> style.withColor(0xADA7F7)));
                }
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift").withStyle(ChatFormatting.GRAY));
            }
        }
        if (event.getItemStack().is(TheKerllos.REAPER.get())) {
            if (Screen.hasShiftDown()) {
                for (String line : new String[]{"two_handed", "passive", "cast", "pull", "explode", "toll"}) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.reaper." + line)
                            .withStyle(style -> style.withColor(0xADA7F7)));
                }
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        boolean fate = event.getItemStack().is(TheKerllos.FATE_CROSSBOW.get());
        if (fate || event.getItemStack().is(TheKerllos.WIND_PERCH_BOW.get())) {
            String prefix = fate ? "tooltip.thekerllos.fate_crossbow." : "tooltip.thekerllos.wind_perch_bow.";
            Component key = ActiveSkillKey.KEY.getTranslatedKeyMessage();
            if (Screen.hasShiftDown()) {
                String[] lines = fate ? new String[]{"load", "arrow", "cast", "damage", "kill", "hit", "miss"}
                        : new String[]{"speed", "arrow", "cast", "capture"};
                for (String line : lines) {
                    String id = prefix + line;
                    var description = !fate && line.equals("cast") ? Component.translatable(id, key) : Component.translatable(id);
                    event.getToolTip().add(description.withStyle(style -> style.withColor(fate ? 0xADA7F7 : 0x79EBCD)));
                }
            } else {
                event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                        Component.translatable("tooltip.thekerllos.active_a.binding", key)
                                .withStyle(style -> style.withColor(fate ? 0xADA7F7 : 0x22E2A2)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (event.getItemStack().is(TheKerllos.TIDAL_OATH.get())) {
            event.getToolTip().add(Math.min(1, event.getToolTip().size()), Component.translatable("tooltip.thekerllos.tidal_oath.layers",
                    TidalOathItem.layers(event.getItemStack())).withStyle(style -> style.withColor(0x22E2A2)));
            if (Screen.hasShiftDown()) {
                for (String line : new String[]{"passive", "bonus", "cast", "wave", "throw", "drop"}) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.tidal_oath." + line)
                            .withStyle(style -> style.withColor(0x79EBCD)));
                }
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (event.getItemStack().is(TheKerllos.DAY_NIGHT_CYCLE.get())) {
            int sun = DayNightCycleItem.sunLayers(event.getItemStack());
            int moon = DayNightCycleItem.moonLayers(event.getItemStack());
            event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                    Component.translatable("tooltip.thekerllos.day_night_cycle.sun", sun)
                            .withStyle(style -> style.withColor(0xFCE49E))
                            .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("tooltip.thekerllos.day_night_cycle.moon", moon)
                                    .withStyle(style -> style.withColor(0x7DAEEB))));
            if (Screen.hasShiftDown()) {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.passive_day")
                        .withStyle(style -> style.withColor(0xFCE49E)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.passive_night")
                        .withStyle(style -> style.withColor(0x7DAEEB)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.passive_stack")
                        .withStyle(style -> style.withColor(0xB6C8DC)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.active")
                        .withStyle(style -> style.withColor(0x22E2A2)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.slash")
                        .withStyle(style -> style.withColor(0xB6C8DC)));
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.day_night_cycle.active_bonus")
                        .withStyle(style -> style.withColor(0x79EBCD)));
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (event.getItemStack().is(TheKerllos.HEART_OF_ANCIENT_PLANTS.get())) {
            event.getToolTip().add(Screen.hasShiftDown()
                    ? Component.translatable("tooltip.thekerllos.heart_of_ancient_plants.effect")
                            .withStyle(style -> style.withColor(0x79EBCD))
                    : Component.translatable("tooltip.thekerllos.ice_blade.shift").withStyle(ChatFormatting.GRAY));
        }
        if (event.getItemStack().is(TheKerllos.CRUMB_PIE.get())) {
            if (Screen.hasShiftDown()) {
                for (String line : new String[]{"food", "pulse", "fragile", "repair"}) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.xie_pie." + line)
                            .withStyle(style -> style.withColor(0x79EBCD)));
                }
            } else {
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.ice_blade.shift")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (Screen.hasShiftDown()) {
            EquipmentManaRegistry.costOf(event.getItemStack()).ifPresent(cost -> {
                final var snapshot = ClientManaState.snapshot();
                if (snapshot == null) return;
                final int effective = snapshot.costs().cost(event.getItemStack(), cost);
                if (effective <= 0) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.mana_free").withStyle(ChatFormatting.GRAY));
                    return;
                }
                if (cost.attribute() == ManaAttribute.MANA4 && !ClientFourthState.isKnown()) {
                    event.getToolTip().add(Component.translatable("tooltip.thekerllos.mana_cost_hidden")
                            .withStyle(ChatFormatting.GRAY));
                    return;
                }
                final int color = readableColor(cost.attribute());
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.mana_cost",
                                Component.translatable("mana.thekerllos." + cost.attribute().id()), effective)
                        .withStyle(style -> style.withColor(color)));
            });
        }
        final int[] fixedBonus = EquipmentManaBonusService.fixedBonusOf(event.getItemStack().getItem());
        if (fixedBonus != null) {
            final boolean known = ClientFourthState.isKnown();
            for (final ManaAttribute attr : ManaAttribute.values()) {
                final int bonus = fixedBonus[attr.ordinal()];
                if (bonus <= 0 || (attr == ManaAttribute.MANA4 && !known)) {
                    continue;
                }
                final int color = readableColor(attr);
                event.getToolTip().add(Component.translatable("tooltip.thekerllos.equip_max_mana",
                                Component.translatable("mana.thekerllos." + attr.id()), bonus)
                        .withStyle(style -> style.withColor(color)));
            }
        }
        final var etchedIds = EtchingData.peekAppliedIds(event.getItemStack());
        final int used = EtchingData.opportunitiesUsed(event.getItemStack());
        if (!etchedIds.isEmpty() && used > 0 && (ClientFourthState.isKnown()
                || !FourthState.isFourthStateItem(event.getItemStack()))) {
            final int maxOpp = EtchingTargets.maxOpportunities(event.getItemStack());
            final String stage = EtchingData.stageLabel(used, maxOpp);
            if (!stage.isEmpty()) {
                if (Screen.hasShiftDown() || Screen.hasControlDown()) {
                    event.getToolTip().add(Component.translatable(
                            "tooltip.thekerllos.etching.header", stage, used, maxOpp, etchedIds.size())
                            .withStyle(ChatFormatting.GOLD));
                    appendNetChanges(event.getToolTip(), etchedIds);
                    for (final String id : etchedIds) {
                        final EtchingInscription ins = EtchingRegistry.get(id);
                        if (ins != null) {
                            event.getToolTip().add(Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY)
                                    .append(ins.displayName())
                                    .append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                                    .append(ins.description()));
                        }
                    }
                } else {
                    event.getToolTip().add(Component.translatable(
                            "tooltip.thekerllos.etching.compact", stage, used, maxOpp, etchedIds.size())
                            .withStyle(ChatFormatting.GOLD));
                }
            }
        }
        event.getToolTip().addAll(ManaTooltipText.buildAnimatedLines(
                ManaStorage.peekItemTag(event.getItemStack()),
                ClientFourthState.isKnown(),
                Util.getMillis()));
    }

    private static int readableColor(final ManaAttribute attribute) {
        return switch (attribute) {
            case MANA1 -> 0x22E2A2;
            case MANA2 -> 0xADA7F7;
            case MANA3 -> 0xE33D3D;
            case MANA4 -> 0xFFFFFF;
        };
    }

    @SubscribeEvent
    public static void gatherBladeFrame(final RenderTooltipEvent.GatherComponents event) {
        final var stack = event.getItemStack();
        if (!ManaTooltipText.isManaFrameWeapon(stack)) return;
        final boolean known = ClientFourthState.isKnown();
        if (!known && FourthState.isFourthStateItem(stack)) return;
        final var spectrum = ManaSpectrum.from(ManaStorage.peekItemTag(stack), known);
        if (spectrum.isEmpty()) return;
        final var elements = event.getTooltipElements();
        if (elements.isEmpty()) return;
        for (final var element : elements) {
            if (element.right().orElse(null) instanceof BladeManaFrame) return;
        }
        elements.add(Either.right(new BladeManaFrame(spectrum)));
    }

    // Modern UI 在 HIGH 接管，必须在它绘制前取得折行后的实际尺寸。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void measureBladeFrame(final RenderTooltipEvent.Pre event) {
        if (!ManaTooltipText.isManaFrameWeapon(event.getItemStack())) return;
        for (final var component : event.getComponents()) {
            if (component instanceof BladeManaFrame.Renderer frame) {
                frame.measure(event.getComponents(), event.getFont());
                return;
            }
        }
    }

    private static void appendNetChanges(java.util.List<Component> tips, java.util.List<String> ids) {
        java.util.Map<String, Integer> totals = new java.util.LinkedHashMap<>();
        for (String id : ids) {
            var entry = io.github.andrewnovkerllos.thekerllos.etching.InscriptionPool.get(id);
            if (entry != null) entry.values().forEach((key, value) -> totals.merge(key, value, Integer::sum));
        }
        var line = new java.util.ArrayList<String>();
        totals.forEach((key, value) -> {
            String name = switch (key) {
                case "mana" -> "耗魔";
                case "refund" -> "返还";
                case "regen" -> "回魔";
                case "speed" -> "移速";
                case "taken" -> "受伤";
                case "resist" -> "抗性";
                case "heal" -> "治疗";
                case "hasteSec" -> "加速";
                case "knock" -> "击退";
                case "slowSec" -> "减速";
                case "hpCost" -> "耗血";
                case "cd" -> "冷却";
                case "melee" -> "近战";
                case "attack" -> "攻速";
                case "execute" -> "斩杀";
                case "first" -> "首击";
                case "high" -> "高血量";
                case "shot" -> "弹射";
                case "velocity" -> "弹速";
                case "far" -> "远距";
                case "full" -> "满血";
                case "near5" -> "近距5格";
                case "near8" -> "近距8格";
                case "skill" -> "技能";
                case "duration" -> "时长";
                case "absorb" -> "吸收";
                case "burst" -> "回魔增幅";
                case "pauseSec" -> "停回";
                case "vuln" -> "易伤";
                case "radius" -> "半径";
                case "pulse" -> "间隔";
                case "status" -> "状态";
                case "save" -> "节耐";
                case "repair" -> "修复";
                case "wear" -> "磨损";
                case "direct" -> "直伤";
                default -> key;
            };
            String unit = switch (key) {
                case "hasteSec", "pauseSec", "slowSec" -> "秒";
                case "hpCost", "heal", "absorb", "repair", "wear" -> "点";
                default -> "%";
            };
            line.add(name + (value > 0 ? "+" : "") + value + unit);
            if (line.size() == 3) {
                tips.add(Component.literal(String.join("  ", line)).withStyle(ChatFormatting.AQUA));
                line.clear();
            }
        });
        if (!line.isEmpty()) tips.add(Component.literal(String.join("  ", line)).withStyle(ChatFormatting.AQUA));
    }
}
