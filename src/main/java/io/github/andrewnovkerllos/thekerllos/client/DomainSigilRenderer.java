// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 古植之心的领域法阵地贴：右键生成领域时从中心向外扩大，外环半径与领域半径对齐，
 * 之后保持整场领域，结束前淡出。与 {@link DomainParticles} 共用同一份同步数据。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class DomainSigilRenderer {
    private static final ResourceLocation SIGIL =
            new ResourceLocation(TheKerllos.MODID, "textures/effect/domain_sigil.png");
    /** 64×64 贴图里外环的实际像素半径（以 31.5 为圆心量得 29.1）。 */
    private static final float RING_PIXELS = 29.1F;
    private static final float TEXTURE_HALF = 32.0F;
    /** 地面符文法阵旋转角速度（度/刻，约 18°/秒），与领域侧壁旋升微粒方向呼应。 */
    private static final float ROTATION_DEGREES_PER_TICK = 0.9F;
    private static final double VIEW_DISTANCE_SQUARED = 128.0D * 128.0D;
    private static final int MAX_DOMAINS = 32;
    private static final Map<UUID, DomainSyncPacket> DOMAINS = new LinkedHashMap<>();
    private static ClientLevel currentLevel;

    private DomainSigilRenderer() {
    }

    public static void accept(final DomainSyncPacket packet) {
        final ClientLevel level = Minecraft.getInstance().level;
        ensureLevel(level);
        if (packet.duration() == 0) {
            DOMAINS.remove(packet.id());
            return;
        }
        // Match DomainParticles.valid() bounds so malformed coordinates or durations cannot
        // poison PoseStack with Infinity/NaN or pin an entry in DOMAINS forever.
        if (level == null || !level.dimension().location().equals(packet.dimension())
                || !valid(packet)
                || level.getGameTime() - packet.startTime() >= packet.duration()
                || packet.startTime() - level.getGameTime() > 300) {
            DOMAINS.remove(packet.id());
            return;
        }
        if (DOMAINS.size() >= MAX_DOMAINS && !DOMAINS.containsKey(packet.id())) {
            DOMAINS.remove(DOMAINS.keySet().iterator().next());
        }
        DOMAINS.put(packet.id(), packet);
    }

    private static boolean valid(final DomainSyncPacket packet) {
        final Vec3 center = packet.center();
        return Double.isFinite(center.x) && Double.isFinite(center.y) && Double.isFinite(center.z)
                && Math.abs(center.x) <= 30_000_000 && Math.abs(center.z) <= 30_000_000
                && Math.abs(center.y) <= 30_000_000
                && packet.duration() > 0 && packet.duration() <= 300
                && Float.isFinite(packet.radius()) && packet.radius() > 0.0f && packet.radius() <= 20.0f
                && Float.isFinite(packet.height()) && packet.height() > 0.0f && packet.height() <= 50.0f
                && packet.expandTicks() > 0 && packet.expandTicks() <= packet.duration();
    }

    private static void ensureLevel(final ClientLevel level) {
        if (currentLevel != level) {
            currentLevel = level;
            DOMAINS.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        ensureLevel(level);
        if (level == null || DOMAINS.isEmpty()) {
            return;
        }
        final long now = level.getGameTime();
        DOMAINS.values().removeIf(domain -> now - domain.startTime() >= domain.duration());
        if (DOMAINS.isEmpty()) {
            return;
        }

        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        final Tesselator tesselator = Tesselator.getInstance();
        final BufferBuilder buffer = tesselator.getBuilder();
        final float partialTick = event.getPartialTick();

        // AFTER_TRANSLUCENT_BLOCKS runs inside RenderType.translucent(); preserve separate alpha
        // blending for Fabulous graphics and leave blending enabled when returning.
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SIGIL);

        try {
            for (final DomainSyncPacket domain : DOMAINS.values()) {
                if (!level.dimension().location().equals(domain.dimension())) {
                    continue;
                }
                if (camera.distanceToSqr(domain.center().x, domain.center().y, domain.center().z)
                        > VIEW_DISTANCE_SQUARED) {
                    continue;
                }
                final double age = (now - domain.startTime()) + partialTick;
                if (age < 0.0d) {
                    continue;
                }
                // Same growth curve as the particle boundary ring, so both rings stay aligned.
                final float progress = Math.min(1.0F, (float) (age / Math.max(1, domain.expandTicks())));
                final float radius = domain.radius() * progress;
                final float alpha = Math.min(1.0F, (float) (age / 5.0D))
                        * Math.min(1.0F, (float) ((domain.duration() - age) / 20.0D));
                if (radius < 0.05F || alpha <= 0.0F) {
                    continue;
                }
                final float half = radius * TEXTURE_HALF / RING_PIXELS;
                final float rotationDegrees = (float) ((age * ROTATION_DEGREES_PER_TICK) % 360.0D);
                pose.pushPose();
                try {
                    pose.translate(domain.center().x - camera.x, domain.center().y + 0.04D - camera.y,
                            domain.center().z - camera.z);
                    pose.mulPose(Axis.YP.rotationDegrees(-rotationDegrees));
                    pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
                    pose.scale(half * 2.0F, half * 2.0F, 1.0F);
                    final Matrix4f matrix = pose.last().pose();
                    buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    buffer.vertex(matrix, -0.5F, -0.5F, 0.0F).uv(0.0F, 0.0F)
                            .color(0.42F, 1.0F, 0.55F, alpha).endVertex();
                    buffer.vertex(matrix, -0.5F, 0.5F, 0.0F).uv(0.0F, 1.0F)
                            .color(0.42F, 1.0F, 0.55F, alpha).endVertex();
                    buffer.vertex(matrix, 0.5F, 0.5F, 0.0F).uv(1.0F, 1.0F)
                            .color(0.42F, 1.0F, 0.55F, alpha).endVertex();
                    buffer.vertex(matrix, 0.5F, -0.5F, 0.0F).uv(1.0F, 0.0F)
                            .color(0.42F, 1.0F, 0.55F, alpha).endVertex();
                    tesselator.end();
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() == Minecraft.getInstance().level) {
            DOMAINS.clear();
            currentLevel = null;
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        DOMAINS.clear();
        currentLevel = null;
    }
}
