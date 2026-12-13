package dev.itemtweaks.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Glass;
import dev.itemtweaks.config.ClientConfig;

/**
 * Crystal core glow: a soft halo in your color around each end crystal's core, facing the camera, following the core
 * as it bobs and pulsing slightly. Drawn additively and at full brightness (like enderman eyes), so it glows.
 */
public final class CrystalGlow {
	private static final int FULL_BRIGHT = 0xF000F0;

	private CrystalGlow() {
	}

	public static void submit(EndCrystalRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		ClientConfig c = ClientConfig.get();
		if (!c.crystalGlow) {
			return;
		}
		poseStack.pushPose();
		Vec3 beam = state.beamOffset;
		if (beam != null) {
			poseStack.translate(-beam.x, -beam.y, -beam.z); // the vanilla submit leaves the stack moved to the beam target
		}
		poseStack.translate(0.0F, 2.0F + EndCrystalRenderer.getY(state.ageInTicks), 0.0F);
		poseStack.mulPose(camera.orientation);
		float pulse = 1.0F + 0.08F * Mth.sin(state.ageInTicks * 0.25F);
		float outer = 1.05F * Mth.clamp(c.crystalGlowSize, 0.3F, 3.0F) * pulse;
		int rgb = c.crystalGlowColor;
		collector.submitCustomGeometry(poseStack, RenderTypes.eyes(Glass.glowTexture()), (pose, buffer) -> {
			quad(buffer, pose, outer, scale(rgb, 0.55F));
			quad(buffer, pose, outer * 0.45F, scale(rgb, 0.9F));
		});
		poseStack.popPose();
	}

	/** rgb darkened by f: with additive blending that is the glow's strength. */
	private static int scale(int rgb, float f) {
		int r = Math.round(((rgb >> 16) & 0xFF) * f);
		int g = Math.round(((rgb >> 8) & 0xFF) * f);
		int b = Math.round((rgb & 0xFF) * f);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	/** A camera-facing square, both windings so it shows whatever the cull setting. */
	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, float s, int color) {
		vertex(buffer, pose, -s, -s, 0.0F, 1.0F, color);
		vertex(buffer, pose, s, -s, 1.0F, 1.0F, color);
		vertex(buffer, pose, s, s, 1.0F, 0.0F, color);
		vertex(buffer, pose, -s, s, 0.0F, 0.0F, color);
		vertex(buffer, pose, -s, s, 0.0F, 0.0F, color);
		vertex(buffer, pose, s, s, 1.0F, 0.0F, color);
		vertex(buffer, pose, s, -s, 1.0F, 1.0F, color);
		vertex(buffer, pose, -s, -s, 0.0F, 1.0F, color);
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color) {
		buffer.addVertex(pose, x, y, 0.0F).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
	}
}
