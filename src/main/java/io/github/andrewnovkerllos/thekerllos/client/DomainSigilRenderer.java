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
    private static final double VIEW_DISTANCE_SQUARED = 128.0D * 128.0D;
    private static final int MAX_DOMAINS = 32;
    private static final Map<UUID, DomainSyncPacket> DOMAINS = new LinkedHashMap<>();

    private DomainSigilRenderer() {
    }

    public static void accept(final DomainSyncPacket packet) {
        if (packet.duration() == 0) {
            DOMAINS.remove(packet.id());
            return;
        }
        // Malformed coordinates would poison the render transform (NaN propagates into the
        // whole matrix stack); drop the packet instead of trusting the server blindly.
        final Vec3 center = packet.center();
        if (!Double.isFinite(center.x) || !Double.isFinite(center.y) || !Double.isFinite(center.z)
                || !Float.isFinite(packet.radius()) || !Float.isFinite(packet.height())
                || packet.radius() <= 0.0f || packet.height() <= 0.0f) {
            DOMAINS.remove(packet.id());
            return;
        }
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (DOMAINS.size() >= MAX_DOMAINS && !DOMAINS.containsKey(packet.id())) {
            DOMAINS.remove(DOMAINS.keySet().iterator().next());
        }
        DOMAINS.put(packet.id(), packet);
    }

    @SubscribeEvent
    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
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

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SIGIL);

        for (final DomainSyncPacket domain : DOMAINS.values()) {
            if (!level.dimension().location().equals(domain.dimension())) {
                continue;
            }
            if (camera.distanceToSqr(domain.center().x, domain.center().y, domain.center().z)
                    > VIEW_DISTANCE_SQUARED) {
                continue;
            }
            final long age = now - domain.startTime();
            if (age < 0) {
                continue;
            }
            // Same growth curve as the particle boundary ring, so both rings stay aligned.
            final float progress = Math.min(1.0F, age / (float) Math.max(1, domain.expandTicks()));
            final float radius = domain.radius() * progress;
            final float alpha = Math.min(1.0F, age / 5.0F)
                    * Math.min(1.0F, (domain.duration() - age) / 20.0F);
            if (radius < 0.05F || alpha <= 0.0F) {
                continue;
            }
            final float half = radius * TEXTURE_HALF / RING_PIXELS;
            pose.pushPose();
            pose.translate(domain.center().x - camera.x, domain.center().y + 0.04D - camera.y,
                    domain.center().z - camera.z);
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
            pose.popPose();
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() == Minecraft.getInstance().level) {
            DOMAINS.clear();
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        DOMAINS.clear();
    }
}
