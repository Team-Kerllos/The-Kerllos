// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.brigadier.StringReader;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions;
import io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** 本源吸收粒子参数：writeToString 与 fromCommand 必须往返，/particle 才不会吸向世界原点。 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class SourceAbsorptionParticleGameTests {
    private SourceAbsorptionParticleGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void absorptionParticleCommandSuite(final GameTestHelper helper) throws Exception {
        checkCommandStringRoundTripsThroughDeserializer(helper);
        checkVoidAbsorptionCommandStringRoundTrips(helper);
        helper.succeed();
    }

    private static void checkCommandStringRoundTripsThroughDeserializer(final GameTestHelper helper)
            throws Exception {
        final SourceAbsorptionOptions original = new SourceAbsorptionOptions(12.5d, 64.25d, -3.75d);
        final String text = original.writeToString();
        helper.assertTrue(text.startsWith("thekerllos:source_absorption "),
                "writeToString must start with the particle id followed by a space");
        // The real command hands the deserializer the reader right after the particle id, so the
        // first character it sees is the space before the first coordinate (like vanilla dust).
        final StringReader reader = new StringReader(
                " " + text.substring("thekerllos:source_absorption ".length()));
        final SourceAbsorptionOptions parsed = SourceAbsorptionOptions.Deserializer.INSTANCE
                .fromCommand(TheKerllos.SOURCE_ABSORPTION.get(), reader);
        helper.assertTrue(Math.abs(parsed.targetX() - 12.5d) < 1.0E-9d
                        && Math.abs(parsed.targetY() - 64.25d) < 1.0E-9d
                        && Math.abs(parsed.targetZ() - -3.75d) < 1.0E-9d,
                "fromCommand must parse the convergence target back from the command string");

        // Tiny / huge values must not emit scientific notation (which breaks StringReader.readDouble).
        final SourceAbsorptionOptions tiny = new SourceAbsorptionOptions(0.0005d, 10000000.25d, -0.0001d);
        final String tinyText = tiny.writeToString();
        final String coordPart = tinyText.substring("thekerllos:source_absorption ".length());
        helper.assertFalse(coordPart.contains("E") || coordPart.contains("e"),
                "writeToString coordinates must avoid scientific notation: " + tinyText);
        final SourceAbsorptionOptions parsedTiny = SourceAbsorptionOptions.Deserializer.INSTANCE
                .fromCommand(TheKerllos.SOURCE_ABSORPTION.get(),
                        new StringReader(" " + coordPart));
        helper.assertTrue(Math.abs(parsedTiny.targetX() - 0.0005d) < 1.0E-4d,
                "Small decimals must survive writeToString/fromCommand round-trip");

        // Non-finite inputs must be sanitized to finite coordinates.
        final SourceAbsorptionOptions nonFinite = new SourceAbsorptionOptions(
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
        helper.assertTrue(Double.isFinite(nonFinite.targetX())
                        && Double.isFinite(nonFinite.targetY())
                        && Double.isFinite(nonFinite.targetZ()),
                "Non-finite coordinates must be sanitized");
    }

    private static void checkVoidAbsorptionCommandStringRoundTrips(final GameTestHelper helper)
            throws Exception {
        final VoidAbsorptionOptions original = new VoidAbsorptionOptions(-4.25d, 70.5d, 19.75d);
        final String text = original.writeToString();
        helper.assertTrue(text.startsWith("thekerllos:void_absorption "),
                "writeToString must start with the void_absorption id followed by a space");
        final StringReader reader = new StringReader(
                " " + text.substring("thekerllos:void_absorption ".length()));
        final VoidAbsorptionOptions parsed = VoidAbsorptionOptions.Deserializer.INSTANCE
                .fromCommand(TheKerllos.VOID_ABSORPTION.get(), reader);
        helper.assertTrue(Math.abs(parsed.targetX() - -4.25d) < 1.0E-9d
                        && Math.abs(parsed.targetY() - 70.5d) < 1.0E-9d
                        && Math.abs(parsed.targetZ() - 19.75d) < 1.0E-9d,
                "fromCommand must parse the void convergence target back from the command string");

        final VoidAbsorptionOptions nonFinite = new VoidAbsorptionOptions(
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Float.NaN);
        helper.assertTrue(Double.isFinite(nonFinite.targetX())
                        && Double.isFinite(nonFinite.targetY())
                        && Double.isFinite(nonFinite.targetZ())
                        && Math.abs(nonFinite.scale() - VoidAbsorptionOptions.DEFAULT_SCALE) < 1.0E-6f,
                "Non-finite void particle coordinates and scale must be sanitized");

        final VoidAbsorptionOptions scaled = new VoidAbsorptionOptions(1.5d, 2.5d, 3.5d, 1.45f);
        final String scaledText = scaled.writeToString();
        final VoidAbsorptionOptions parsedScaled = VoidAbsorptionOptions.Deserializer.INSTANCE
                .fromCommand(TheKerllos.VOID_ABSORPTION.get(),
                        new StringReader(" " + scaledText.substring("thekerllos:void_absorption ".length())));
        helper.assertTrue(Math.abs(parsedScaled.scale() - 1.45f) < 1.0E-3f,
                "Scaled void absorption particle must round-trip its scale through writeToString/fromCommand");
        for (final String position : new String[]{"0 64 0", "~ ~ ~"}) {
            final var defaultReader = new StringReader(" 0 64 0 " + position);
            final var explicitReader = new StringReader(" 0 64 0 scale=2 " + position);
            helper.assertTrue(VoidAbsorptionOptions.Deserializer.INSTANCE.fromCommand(
                            TheKerllos.VOID_ABSORPTION.get(), defaultReader).scale() == 1.0f
                            && defaultReader.getRemaining().equals(" " + position),
                    "An omitted scale must leave every position token unread");
            helper.assertTrue(VoidAbsorptionOptions.Deserializer.INSTANCE.fromCommand(
                            TheKerllos.VOID_ABSORPTION.get(), explicitReader).scale() == 2.0f
                            && explicitReader.getRemaining().equals(" " + position),
                    "A marked scale must consume only the scale token");
        }
    }
}
