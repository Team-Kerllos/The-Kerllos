// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.command;

import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.network.FourthStateSyncService;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * /mana — reads and edits the four mana variables on players and items.
 * Ranges, caps and permission levels all come from the config file.
 */
public final class ManaCommand {
    private ManaCommand() {
    }

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mana")
                .requires(source -> source.hasPermission(TheKerllosConfig.VIEW_PERMISSION.get()))
                .executes(context -> showSelf(context.getSource()))
                .then(Commands.literal("rules").executes(context -> rules(context.getSource())))
                .then(Commands.literal("max")
                        .executes(context -> maxShowSelf(context.getSource()))
                        .then(Commands.literal("get")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> maxShow(context.getSource(),
                                                EntityArgument.getPlayer(context, "target")))))
                        .then(Commands.literal("set")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(maxSet()))
                        .then(Commands.literal("add")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(maxDelta("add")))
                        .then(Commands.literal("sub")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(maxDelta("sub")))
                        .then(Commands.literal("setall")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(maxSetAll())))
                .then(Commands.literal("get")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> show(context.getSource(),
                                        EntityArgument.getPlayer(context, "target")))))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(playerSet()))
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(playerDelta("add")))
                .then(Commands.literal("sub")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(playerDelta("sub")))
                .then(Commands.literal("setall")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(setAll()))
                .then(Commands.literal("reset")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> reset(context.getSource(),
                                        EntityArgument.getPlayer(context, "target")))))
                .then(Commands.literal("item")
                        .executes(context -> itemShow(context.getSource(), "mainhand"))
                        .then(Commands.literal("get")
                                .executes(context -> itemShow(context.getSource(), "mainhand"))
                                .then(Commands.argument("slot", StringArgumentType.word())
                                        .executes(context -> itemShow(context.getSource(),
                                                StringArgumentType.getString(context, "slot")))))
                        .then(itemSet())
                        .then(itemDelta("add"))
                        .then(itemDelta("sub"))
                        .then(Commands.literal("reset")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .executes(context -> itemReset(context.getSource(), "mainhand"))
                                .then(Commands.argument("slot", StringArgumentType.word())
                                        .executes(context -> itemReset(context.getSource(),
                                                StringArgumentType.getString(context, "slot"))))))
                .then(Commands.literal("transfer")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(Commands.literal("to_item").then(transfer("to_item")))
                        .then(Commands.literal("to_player").then(transfer("to_player"))))
                .then(Commands.literal("recover")
                        .executes(context -> recoverShowSelf(context.getSource()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .executes(context -> recoverShow(context.getSource(),
                                        EntityArgument.getPlayer(context, "target"))))
                        .then(Commands.literal("set")
                                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                                .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 72000))
                                        .executes(context -> recoverSet(context, true))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(context -> recoverSet(context, false))))))
                .then(Commands.literal("fourthstate")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .executes(context -> fourthStateShowSelf(context.getSource()))
                        .then(Commands.literal("get")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> fourthStateShow(context.getSource(),
                                                EntityArgument.getPlayer(context, "target")))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("known", BoolArgumentType.bool())
                                        .executes(context -> fourthStateSet(context, true))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(context -> fourthStateSet(context, false))))))
                .then(Commands.literal("talent")
                        .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> talentReset(context))))
                        .then(Commands.argument("direction", IntegerArgumentType.integer(1, 3))
                                .executes(context -> talentApply(context, true))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> talentApply(context, false))))));
    }

    // ---------------------------------------------------------------- player branches

    private static ArgumentBuilder<CommandSourceStack, ?> playerSet() {
        return Commands.argument("attribute", StringArgumentType.string())
                .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                .then(Commands.argument("value", IntegerArgumentType.integer())
                        .executes(context -> selfSet(context))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> setOther(context))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> playerDelta(final String mode) {
        return Commands.argument("attribute", StringArgumentType.string())
                .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                        .executes(context -> selfDelta(context, mode))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> deltaOther(context, mode))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> setAll() {
        return Commands.argument("mana1", IntegerArgumentType.integer())
                .then(Commands.argument("mana2", IntegerArgumentType.integer())
                        .then(Commands.argument("mana3", IntegerArgumentType.integer())
                                .then(Commands.argument("mana4", IntegerArgumentType.integer())
                                        .executes(context -> setAllSelf(context))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(context -> setAllOther(context))))));
    }

    private static int showSelf(final CommandSourceStack source) {
        try {
            return show(source, source.getPlayerOrException());
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal("/mana 需要由玩家执行，或用 /mana get <玩家> 指定目标"));
            return 0;
        }
    }

    private static int show(final CommandSourceStack source, final ServerPlayer player) {
        final CompoundTag tag = ManaStorage.peekPlayerTag(player);
        final int[] effective = EquipmentManaBonusService.effectiveCapacities(player);
        final int[] bonuses = EquipmentManaBonusService.appliedBonuses(player);
        final boolean showFourth = canSeeFourthState(source);
        final long currentTotal = showFourth ? ManaStorage.total(tag)
                : ManaStorage.totalExcept(tag, ManaAttribute.MANA4);
        final long maxTotal = sumArray(effective, showFourth);
        final long bonusTotal = sumArray(bonuses, showFourth);
        final ManaTalent talent = ManaTalent.byId(ManaReforge.getTalent(player));
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的魔力值："
                + describe(tag, showFourth) + "（总 " + currentTotal + " / " + ManaStorage.playerMax() + "）"), false);
        final String bonusNote = bonusTotal > 0L ? "，含装备加成 " + describe(bonuses, showFourth) : "";
        source.sendSuccess(() -> Component.literal("上限："
                + describe(effective, showFourth) + "（总 " + maxTotal + " / " + ManaStorage.playerMax()
                + bonusNote + "）"), false);
        if (talent != ManaTalent.NONE) {
            source.sendSuccess(() -> Component.literal("天赋：").append(talent.coloredName()), false);
        }
        return 1;
    }

    private static int rules(final CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(
                "玩家四项总和上限 " + ManaStorage.playerMax() + "，单项最低 " + ManaStorage.playerMin()
                        + "；物品单项最低 " + ManaStorage.itemMin()
                        + (ManaStorage.itemCapped() ? "，总和上限 " + ManaStorage.itemMax() : "，总和无上限")
                        + "；修改权限等级 " + TheKerllosConfig.MODIFY_PERMISSION.get()
                        + "，查看权限等级 " + TheKerllosConfig.VIEW_PERMISSION.get()), false);
        return 1;
    }

    private static int selfSet(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applySet(context.getSource(), context.getSource().getPlayerOrException(),
                attribute(context), IntegerArgumentType.getInteger(context, "value"));
    }

    private static int setOther(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applySet(context.getSource(), EntityArgument.getPlayer(context, "target"),
                attribute(context), IntegerArgumentType.getInteger(context, "value"));
    }

    private static int applySet(final CommandSourceStack source, final ServerPlayer player,
                                final ManaAttribute attribute, final int value) {
        final CompoundTag tag = ManaStorage.playerTag(player);
        final String rejection = ManaStorage.reject(tag, attribute, value,
                ManaStorage.playerMin(), ManaStorage.playerMax(), true);
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        final String capacityRejection = rejectAgainstCapacity(player, attribute, value);
        if (capacityRejection != null) {
            source.sendFailure(Component.literal("无法执行：" + capacityRejection));
            return 0;
        }
        final int before = ManaStorage.get(tag, attribute);
        ManaStorage.set(tag, attribute, value);
        ManaReforge.clearTalentIfPoolEmpty(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " "
                + attribute.displayName() + "：" + before + " → " + value
                + "（总 " + ManaStorage.total(tag) + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    private static int selfDelta(final CommandContext<CommandSourceStack> context, final String mode)
            throws CommandSyntaxException {
        return applyDelta(context.getSource(), context.getSource().getPlayerOrException(),
                attribute(context), IntegerArgumentType.getInteger(context, "value"), mode);
    }

    private static int deltaOther(final CommandContext<CommandSourceStack> context, final String mode)
            throws CommandSyntaxException {
        return applyDelta(context.getSource(), EntityArgument.getPlayer(context, "target"),
                attribute(context), IntegerArgumentType.getInteger(context, "value"), mode);
    }

    private static int applyDelta(final CommandSourceStack source, final ServerPlayer player,
                                  final ManaAttribute attribute, final int amount, final String mode) {
        final CompoundTag tag = ManaStorage.playerTag(player);
        final int before = ManaStorage.get(tag, attribute);
        final long target = "sub".equals(mode) ? (long) before - amount : (long) before + amount;
        final int value = (int) Math.max(ManaStorage.playerMin(), Math.min(Integer.MAX_VALUE, target));
        final String rejection = ManaStorage.reject(tag, attribute, value,
                ManaStorage.playerMin(), ManaStorage.playerMax(), true);
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        final String capacityRejection = rejectAgainstCapacity(player, attribute, value);
        if (capacityRejection != null) {
            source.sendFailure(Component.literal("无法执行：" + capacityRejection));
            return 0;
        }
        ManaStorage.set(tag, attribute, value);
        ManaReforge.clearTalentIfPoolEmpty(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " "
                + attribute.displayName() + "：" + before + " → " + value
                + "（总 " + ManaStorage.total(tag) + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    private static int setAllSelf(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applySetAll(context.getSource(), context.getSource().getPlayerOrException(), context);
    }

    private static int setAllOther(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applySetAll(context.getSource(), EntityArgument.getPlayer(context, "target"), context);
    }

    private static int applySetAll(final CommandSourceStack source, final ServerPlayer player,
                                   final CommandContext<CommandSourceStack> context) {
        final int[] values = new int[]{
                IntegerArgumentType.getInteger(context, "mana1"),
                IntegerArgumentType.getInteger(context, "mana2"),
                IntegerArgumentType.getInteger(context, "mana3"),
                IntegerArgumentType.getInteger(context, "mana4")};
        long sum = 0L;
        for (int i = 0; i < values.length; i++) {
            if (values[i] < ManaStorage.playerMin()) {
                source.sendFailure(Component.literal("无法执行："
                        + ManaAttribute.values()[i].displayName() + " 不能低于 " + ManaStorage.playerMin()));
                return 0;
            }
            sum += values[i];
        }
        if (sum > ManaStorage.playerMax()) {
            source.sendFailure(Component.literal("无法执行：四项合计 " + sum
                    + " 超过上限 " + ManaStorage.playerMax()));
            return 0;
        }
        for (int i = 0; i < values.length; i++) {
            final String capacityRejection = rejectAgainstCapacity(player, ManaAttribute.values()[i], values[i]);
            if (capacityRejection != null) {
                source.sendFailure(Component.literal("无法执行：" + capacityRejection));
                return 0;
            }
        }
        final CompoundTag tag = ManaStorage.playerTag(player);
        for (int i = 0; i < values.length; i++) {
            ManaStorage.set(tag, ManaAttribute.values()[i], values[i]);
        }
        ManaReforge.clearTalentIfPoolEmpty(player);
        final long total = sum;
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 已设为 "
                + describe(tag) + "（总 " + total + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    private static int reset(final CommandSourceStack source, final ServerPlayer player) {
        if (4L * ManaStorage.playerMin() > ManaStorage.playerMax()) {
            source.sendFailure(Component.literal("无法重置：4 × playerMin 超过 playerMax"));
            return 0;
        }
        // One reset clears both pools: the current values and the capacities they are bound to.
        final CompoundTag tag = ManaStorage.playerTag(player);
        final CompoundTag maxTag = ManaStorage.playerMaxTag(player);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            ManaStorage.set(tag, attribute, ManaStorage.playerMin());
            ManaStorage.set(maxTag, attribute, ManaStorage.playerMin());
        }
        ManaReforge.setTalent(player, ManaTalent.NONE);
        ManaSyncService.send(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName()
                + " 已重置当前魔力值与魔力上限（当前 " + describe(tag)
                + "；上限 " + describe(maxTag) + "）"), true);
        return 1;
    }

    // ---------------------------------------------------------------- max mana branches

    private static ArgumentBuilder<CommandSourceStack, ?> maxSet() {
        return Commands.argument("attribute", StringArgumentType.string())
                .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                .then(Commands.argument("value", IntegerArgumentType.integer())
                        .executes(context -> applyMaxSet(context, true))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> applyMaxSet(context, false))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> maxDelta(final String mode) {
        return Commands.argument("attribute", StringArgumentType.string())
                .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                .then(Commands.argument("value", IntegerArgumentType.integer(0))
                        .executes(context -> applyMaxDelta(context, true, mode))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> applyMaxDelta(context, false, mode))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> maxSetAll() {
        return Commands.argument("mana1", IntegerArgumentType.integer())
                .then(Commands.argument("mana2", IntegerArgumentType.integer())
                        .then(Commands.argument("mana3", IntegerArgumentType.integer())
                                .then(Commands.argument("mana4", IntegerArgumentType.integer())
                                        .executes(context -> applyMaxSetAll(context, true))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(context -> applyMaxSetAll(context, false))))));
    }

    private static int maxShowSelf(final CommandSourceStack source) {
        try {
            return maxShow(source, source.getPlayerOrException());
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal("/mana max 需要由玩家执行，或用 /mana max get <玩家> 指定目标"));
            return 0;
        }
    }

    private static int maxShow(final CommandSourceStack source, final ServerPlayer player) {
        final int[] effective = EquipmentManaBonusService.effectiveCapacities(player);
        final int[] bonuses = EquipmentManaBonusService.appliedBonuses(player);
        final boolean showFourth = canSeeFourthState(source);
        final long total = sumArray(effective, showFourth);
        final long bonusTotal = sumArray(bonuses, showFourth);
        final String bonusNote = bonusTotal > 0L ? "，含装备加成 " + describe(bonuses, showFourth) : "";
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的魔力值上限："
                + describe(effective, showFourth) + "（总 " + total + " / " + ManaStorage.playerMax()
                + bonusNote + "）"), false);
        return 1;
    }

    private static int applyMaxSet(final CommandContext<CommandSourceStack> context, final boolean self)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final ManaAttribute attribute = attribute(context);
        final int value = IntegerArgumentType.getInteger(context, "value");
        final CompoundTag tag = ManaStorage.playerMaxTag(player);
        final String rejection = ManaStorage.reject(tag, attribute, value,
                ManaStorage.playerMin(), ManaStorage.playerMax(), true);
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        final int before = ManaStorage.get(tag, attribute);
        ManaStorage.set(tag, attribute, value);
        ManaStorage.clampToCapacity(player);
        ManaReforge.clearTalentIfPoolEmpty(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的上限 "
                + attribute.displayName() + "：" + before + " → " + value
                + "（上限总 " + ManaStorage.total(tag) + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    private static int applyMaxDelta(final CommandContext<CommandSourceStack> context, final boolean self,
                                     final String mode) throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final ManaAttribute attribute = attribute(context);
        final int amount = IntegerArgumentType.getInteger(context, "value");
        final CompoundTag tag = ManaStorage.playerMaxTag(player);
        final int before = ManaStorage.get(tag, attribute);
        final long target = "sub".equals(mode) ? (long) before - amount : (long) before + amount;
        final int value = (int) Math.max(ManaStorage.playerMin(), Math.min(Integer.MAX_VALUE, target));
        final String rejection = ManaStorage.reject(tag, attribute, value,
                ManaStorage.playerMin(), ManaStorage.playerMax(), true);
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        ManaStorage.set(tag, attribute, value);
        ManaStorage.clampToCapacity(player);
        ManaReforge.clearTalentIfPoolEmpty(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的上限 "
                + attribute.displayName() + "：" + before + " → " + value
                + "（上限总 " + ManaStorage.total(tag) + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    private static int applyMaxSetAll(final CommandContext<CommandSourceStack> context, final boolean self)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final int[] values = {
                IntegerArgumentType.getInteger(context, "mana1"),
                IntegerArgumentType.getInteger(context, "mana2"),
                IntegerArgumentType.getInteger(context, "mana3"),
                IntegerArgumentType.getInteger(context, "mana4")};
        // Long accumulation: four ~2^30 values would overflow an int sum and bypass the cap.
        long sum = 0;
        for (final int value : values) {
            if (value < ManaStorage.playerMin()) {
                source.sendFailure(Component.literal("无法执行：单项不能低于 " + ManaStorage.playerMin()));
                return 0;
            }
            sum += value;
        }
        if (sum > ManaStorage.playerMax()) {
            source.sendFailure(Component.literal("无法执行：四项合计 " + sum
                    + " 超过上限 " + ManaStorage.playerMax()));
            return 0;
        }
        final CompoundTag tag = ManaStorage.playerMaxTag(player);
        for (int i = 0; i < values.length; i++) {
            ManaStorage.set(tag, ManaAttribute.values()[i], values[i]);
        }
        ManaStorage.clampToCapacity(player);
        ManaReforge.clearTalentIfPoolEmpty(player);
        final long total = sum;
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的上限已设为 "
                + describe(tag) + "（总 " + total + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    // ---------------------------------------------------------------- item branches

    private static ArgumentBuilder<CommandSourceStack, ?> itemSet() {
        return Commands.literal("set")
                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                .then(Commands.argument("attribute", StringArgumentType.string())
                        .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                        .then(Commands.argument("value", IntegerArgumentType.integer())
                                .executes(context -> itemApplySet(context, "mainhand"))
                                .then(Commands.argument("slot", StringArgumentType.word())
                                        .executes(context -> itemApplySet(context,
                                                StringArgumentType.getString(context, "slot"))))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> itemDelta(final String mode) {
        return Commands.literal(mode)
                .requires(source -> source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get()))
                .then(Commands.argument("attribute", StringArgumentType.string())
                        .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                .executes(context -> itemApplyDelta(context, mode, "mainhand"))
                                .then(Commands.argument("slot", StringArgumentType.word())
                                        .executes(context -> itemApplyDelta(context, mode,
                                                StringArgumentType.getString(context, "slot"))))));
    }

    private static int itemShow(final CommandSourceStack source, final String slot) {
        final ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal("/mana item 需要由玩家执行"));
            return 0;
        }
        final ItemStack stack;
        try {
            stack = resolveSlot(player, slot);
        } catch (final CommandSyntaxException exception) {
            // Report the real reason (未知槽位) instead of mislabelling it as a player error.
            source.sendFailure(Component.literal(exception.getRawMessage().getString()));
            return 0;
        }
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("该槽位没有物品：" + slot));
            return 0;
        }
        final CompoundTag tag = ManaStorage.peekItemTag(stack);
        final boolean showFourth = canSeeFourthState(source);
        final long total = showFourth ? ManaStorage.total(tag)
                : ManaStorage.totalExcept(tag, ManaAttribute.MANA4);
        source.sendSuccess(() -> Component.literal("物品[" + slot + "] " + stack.getHoverName().getString()
                + "：" + describe(tag, showFourth) + "（总 " + total
                + (ManaStorage.itemCapped() ? " / " + ManaStorage.itemMax() : "，无上限") + "）"), false);
        return 1;
    }

    private static int itemApplySet(final CommandContext<CommandSourceStack> context, final String slot)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = source.getPlayerOrException();
        final ItemStack stack = resolveSlot(player, slot);
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("该槽位没有物品：" + slot));
            return 0;
        }
        final ManaAttribute attribute = attribute(context);
        final int value = IntegerArgumentType.getInteger(context, "value");
        final CompoundTag peek = ManaStorage.peekItemTag(stack);
        if (value > ConstructionTankBlock.limit(stack, attribute)) {
            source.sendFailure(Component.literal("无法执行：超出衍构魔力容量"));
            return 0;
        }
        final String rejection = ManaStorage.reject(peek, attribute, value, ManaStorage.itemMin(),
                ManaStorage.itemCapped() ? ManaStorage.itemMax() : Integer.MAX_VALUE, ManaStorage.itemCapped());
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        final CompoundTag tag = ManaStorage.itemTag(stack);
        final int before = ManaStorage.get(tag, attribute);
        ManaStorage.set(tag, attribute, value);
        source.sendSuccess(() -> Component.literal("物品 " + attribute.displayName() + "：" + before
                + " → " + value + "（总 " + ManaStorage.total(tag) + "）"), true);
        return 1;
    }

    private static int itemApplyDelta(final CommandContext<CommandSourceStack> context, final String mode,
                                      final String slot) throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = source.getPlayerOrException();
        final ItemStack stack = resolveSlot(player, slot);
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("该槽位没有物品：" + slot));
            return 0;
        }
        final ManaAttribute attribute = attribute(context);
        final int amount = IntegerArgumentType.getInteger(context, "value");
        final CompoundTag peek = ManaStorage.peekItemTag(stack);
        final int before = ManaStorage.get(peek, attribute);
        final long target = "sub".equals(mode) ? (long) before - amount : (long) before + amount;
        final int value = (int) Math.max(ManaStorage.itemMin(), Math.min(Integer.MAX_VALUE, target));
        if (value > ConstructionTankBlock.limit(stack, attribute)) {
            source.sendFailure(Component.literal("无法执行：超出衍构魔力容量"));
            return 0;
        }
        final String rejection = ManaStorage.reject(peek, attribute, value, ManaStorage.itemMin(),
                ManaStorage.itemCapped() ? ManaStorage.itemMax() : Integer.MAX_VALUE, ManaStorage.itemCapped());
        if (rejection != null) {
            source.sendFailure(Component.literal("无法执行：" + rejection));
            return 0;
        }
        final CompoundTag tag = ManaStorage.itemTag(stack);
        ManaStorage.set(tag, attribute, value);
        source.sendSuccess(() -> Component.literal("物品 " + attribute.displayName() + "：" + before
                + " → " + value + "（总 " + ManaStorage.total(tag) + "）"), true);
        return 1;
    }

    private static int itemReset(final CommandSourceStack source, final String slot) {
        final ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal("/mana item 需要由玩家执行"));
            return 0;
        }
        final ItemStack stack;
        try {
            stack = resolveSlot(player, slot);
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal(exception.getRawMessage().getString()));
            return 0;
        }
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("该槽位没有物品：" + slot));
            return 0;
        }
        if (ManaStorage.itemCapped() && 4L * ManaStorage.itemMin() > ManaStorage.itemMax()) {
            source.sendFailure(Component.literal("无法重置：4 × itemMin 超过 itemMax"));
            return 0;
        }
        final CompoundTag tag = ManaStorage.itemTag(stack);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            ManaStorage.set(tag, attribute, ManaStorage.itemMin());
        }
        source.sendSuccess(() -> Component.literal("物品[" + slot + "] 已重置为 " + describe(tag)), true);
        return 1;
    }

    // ---------------------------------------------------------------- transfer

    private static ArgumentBuilder<CommandSourceStack, ?> transfer(final String mode) {
        return Commands.argument("attribute", StringArgumentType.string())
                .suggests((context, builder) -> suggestAttributes(context.getSource(), builder))
                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                        .executes(context -> applyTransfer(context, mode, "mainhand"))
                        .then(Commands.argument("slot", StringArgumentType.word())
                                .executes(context -> applyTransfer(context, mode,
                                        StringArgumentType.getString(context, "slot")))));
    }

    private static int applyTransfer(final CommandContext<CommandSourceStack> context, final String mode,
                                     final String slot) throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = source.getPlayerOrException();
        final ItemStack stack = resolveSlot(player, slot);
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("该槽位没有物品：" + slot));
            return 0;
        }
        final ManaAttribute attribute = attribute(context);
        final int requested = IntegerArgumentType.getInteger(context, "amount");
        final CompoundTag peekPlayer = ManaStorage.peekPlayerTag(player);
        final CompoundTag peekItem = ManaStorage.peekItemTag(stack);
        final boolean toItem = "to_item".equals(mode);
        final CompoundTag peekFrom = toItem ? peekPlayer : peekItem;
        final CompoundTag peekTo = toItem ? peekItem : peekPlayer;
        // The floor must match the source side: a player source cannot go below playerMin and
        // an item source cannot go below itemMin, whatever each side's configured minimum is.
        final int sourceMin = toItem ? ManaStorage.playerMin() : ManaStorage.itemMin();
        final int targetMin = toItem ? ManaStorage.itemMin() : ManaStorage.playerMin();
        final long fromCurrent = Math.max(0, ManaStorage.get(peekFrom, attribute));
        final long toCurrent = Math.max(0, ManaStorage.get(peekTo, attribute));
        final long available = Math.max(0L, fromCurrent - sourceMin);
        // A player target is additionally limited by that attribute's capacity.
        final long capacity = toItem ? ConstructionTankBlock.limit(stack, attribute)
                : ManaStorage.capacityOf(player, attribute);
        final long ceiling = Math.min(capacity, valueCeiling(peekTo, attribute, !toItem));
        final long space = Math.max(0L, ceiling - toCurrent);
        // 物品的 NBT 表示每件的余额，玩家池则记录总量。
        final int itemCount = stack.getCount();
        final int sourceUnits = toItem ? 1 : itemCount;
        final int targetUnits = toItem ? itemCount : 1;
        final long transferable = Math.min(requested, Math.min(available * sourceUnits, space * targetUnits));
        final int moved = (int) (transferable / itemCount) * itemCount;
        if (moved <= 0 || toCurrent + moved / targetUnits < targetMin) {
            source.sendFailure(Component.literal("无法转移：来源或目标不足以按件结算，请检查余额、容量或拆分物品堆"));
            return 0;
        }
        final CompoundTag playerTag = ManaStorage.playerTag(player);
        final CompoundTag itemTag = ManaStorage.itemTag(stack);
        final CompoundTag from = toItem ? playerTag : itemTag;
        final CompoundTag to = toItem ? itemTag : playerTag;
        ManaStorage.set(from, attribute, (int) (fromCurrent - moved / sourceUnits));
        ManaStorage.set(to, attribute, (int) (toCurrent + moved / targetUnits));
        ManaReforge.clearTalentIfPoolEmpty(player);
        source.sendSuccess(() -> Component.literal("已转移 " + moved + " 点 " + attribute.displayName()
                + (toItem ? " 到物品[" + slot + "]" : " 到 " + player.getGameProfile().getName())
                + "（玩家总 " + ManaStorage.total(playerTag) + " / " + ManaStorage.playerMax() + "）"), true);
        return 1;
    }

    // ---------------------------------------------------------------- recovery

    private static int recoverShowSelf(final CommandSourceStack source) {
        try {
            return recoverShow(source, source.getPlayerOrException());
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal("/mana recover 需要由玩家执行，或用 /mana recover <玩家> 指定目标"));
            return 0;
        }
    }

    private static int recoverShow(final CommandSourceStack source, final ServerPlayer player) {
        final int rate = ManaRecovery.getRate(player);
        final int base = TheKerllosConfig.MANA_RECOVERY_BASE.get();
        final String pct = formatPercent(TheKerllosConfig.MANA_RECOVERY_PERCENT.get());
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的魔力恢复：每 "
                + rate + " tick 触发一次（每次保底 " + base + " + 上限 " + pct + "）"), false);
        return 1;
    }

    private static int recoverSet(final CommandContext<CommandSourceStack> context, final boolean self)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final int ticks = IntegerArgumentType.getInteger(context, "ticks");
        ManaRecovery.setRate(player, ticks);
        final int base = TheKerllosConfig.MANA_RECOVERY_BASE.get();
        final String pct = formatPercent(TheKerllosConfig.MANA_RECOVERY_PERCENT.get());
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的魔力恢复已设为每 "
                + ticks + " tick 触发一次（每次保底 " + base + " + 上限 " + pct + "）"), true);
        return 1;
    }

    private static String formatPercent(final double ratio) {
        final java.math.BigDecimal scaled = java.math.BigDecimal.valueOf(ratio)
                .multiply(java.math.BigDecimal.valueOf(100))
                .stripTrailingZeros();
        return scaled.toPlainString() + "%";
    }

    // ---------------------------------------------------------------- fourth state

    private static int fourthStateShowSelf(final CommandSourceStack source) {
        try {
            return fourthStateShow(source, source.getPlayerOrException());
        } catch (final CommandSyntaxException exception) {
            source.sendFailure(Component.literal(
                    "/mana fourthstate 需要由玩家执行，或用 /mana fourthstate get <玩家>"));
            return 0;
        }
    }

    private static int fourthStateShow(final CommandSourceStack source, final ServerPlayer player) {
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " 的第四态认知："
                + (FourthState.isKnown(player) ? "已标记" : "未标记")), false);
        return 1;
    }

    private static int fourthStateSet(final CommandContext<CommandSourceStack> context, final boolean self)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer player = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final boolean known = BoolArgumentType.getBool(context, "known");
        FourthState.setKnown(player, known);
        FourthStateSyncService.send(player);
        source.sendSuccess(() -> Component.literal((known ? "已标记 " : "已取消 ")
                + player.getGameProfile().getName() + " 的第四态认知"), true);
        return 1;
    }

    // ---------------------------------------------------------------- talent

    private static int talentReset(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer target = EntityArgument.getPlayer(context, "target");
        ManaReforge.setTalent(target, ManaTalent.NONE);
        source.sendSuccess(() -> Component.literal(target.getGameProfile().getName() + " 的天赋已归零"), true);
        return 1;
    }

    private static int talentApply(final CommandContext<CommandSourceStack> context, final boolean self)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer target = self ? source.getPlayerOrException() : EntityArgument.getPlayer(context, "target");
        final ManaTalent talent = ManaTalent.byId(IntegerArgumentType.getInteger(context, "direction"));
        ManaReforge.setTalent(target, talent);
        source.sendSuccess(() -> Component.literal(target.getGameProfile().getName() + " 的天赋已设为 ")
                .append(talent.coloredName()), true);
        return 1;
    }

    /** Highest value the attribute may take, honouring the pool cap when one is configured. */
    private static int valueCeiling(final CompoundTag tag, final ManaAttribute attribute,
                                    final boolean playerSide) {
        if (!playerSide && !ManaStorage.itemCapped()) {
            return Integer.MAX_VALUE;
        }
        final int poolMax = playerSide ? ManaStorage.playerMax() : ManaStorage.itemMax();
        return (int) Math.min(Integer.MAX_VALUE,
                Math.max(0L, (long) poolMax - ManaStorage.totalExcept(tag, attribute)));
    }

    // ---------------------------------------------------------------- helpers

    /** Current mana may not exceed the attribute's capacity (set through {@code /mana max}). */
    private static String rejectAgainstCapacity(final ServerPlayer player, final ManaAttribute attribute,
                                                final int value) {
        final int capacity = ManaStorage.capacityOf(player, attribute);
        if (value > capacity) {
            return attribute.displayName() + " 不能高于上限 " + capacity + "（可先用 /mana max 提升上限）";
        }
        return null;
    }

    private static ManaAttribute attribute(final CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        final String raw = StringArgumentType.getString(context, "attribute");
        final ManaAttribute attribute = ManaAttribute.byName(raw);
        if (attribute == null) {
            throw new SimpleCommandExceptionType(
                    Component.literal("未知属性：" + raw + "（可用 mana1 / mana2 / mana3 / mana4）")).create();
        }
        return attribute;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestAttributes(
            final CommandSourceStack source,
            final com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        final boolean showFourth = canSeeFourthState(source);
        final java.util.List<String> ids = new java.util.ArrayList<>(ManaAttribute.values().length);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (showFourth || attribute != ManaAttribute.MANA4) {
                ids.add(attribute.id());
            }
        }
        return SharedSuggestionProvider.suggest(ids, builder);
    }

    private static boolean canSeeFourthState(final CommandSourceStack source) {
        return source.hasPermission(TheKerllosConfig.MODIFY_PERMISSION.get())
                || (source.getEntity() instanceof ServerPlayer viewer && FourthState.isKnown(viewer));
    }

    private static String describe(final CompoundTag tag) {
        return describe(tag, true);
    }

    private static String describe(final CompoundTag tag, final boolean showFourth) {
        final StringBuilder builder = new StringBuilder();
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (!showFourth && attribute == ManaAttribute.MANA4) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(" / ");
            }
            builder.append(attribute.id().substring(4)).append('=').append(ManaStorage.get(tag, attribute));
        }
        return builder.toString();
    }

    private static String describe(final int[] values, final boolean showFourth) {
        final StringBuilder builder = new StringBuilder();
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (!showFourth && attribute == ManaAttribute.MANA4) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(" / ");
            }
            builder.append(attribute.id().substring(4)).append('=').append(values[attribute.ordinal()]);
        }
        return builder.toString();
    }

    private static long sumArray(final int[] values, final boolean showFourth) {
        long sum = 0L;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (!showFourth && attribute == ManaAttribute.MANA4) {
                continue;
            }
            sum += Math.max(0L, values[attribute.ordinal()]);
        }
        return sum;
    }

    /** Resolves mainhand / offhand / hotbar.N / container.N to the live inventory stack. */
    private static ItemStack resolveSlot(final ServerPlayer player, final String rawSlot)
            throws CommandSyntaxException {
        final String slot = rawSlot.toLowerCase(java.util.Locale.ROOT);
        if ("mainhand".equals(slot) || "hand".equals(slot)) {
            return player.getMainHandItem();
        }
        if ("offhand".equals(slot)) {
            return player.getOffhandItem();
        }
        try {
            if (slot.startsWith("hotbar.")) {
                final int index = Integer.parseInt(slot.substring("hotbar.".length())) - 1;
                if (index >= 0 && index < 9) {
                    return player.getInventory().getItem(index);
                }
            } else if (slot.startsWith("container.")) {
                final int index = Integer.parseInt(slot.substring("container.".length()));
                // Main inventory slots are 9..35: container.0..26. Anything above would
                // index past the 36-slot inventory and crash the command.
                if (index >= 0 && index < 27) {
                    return player.getInventory().getItem(9 + index);
                }
            }
        } catch (final NumberFormatException ignored) {
            // falls through to the error below
        }
        throw new SimpleCommandExceptionType(Component.literal("未知槽位：" + rawSlot)).create();
    }
}
