package dev.itemtweaks.visual;

import java.nio.ByteBuffer;

import org.lwjgl.system.MemoryStack;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.util.Mth;

import dev.itemtweaks.config.ClientConfig;

/** Writes the glow settings into the GlowConfig block of the glow post chain (layout in glow_mix.fsh). */
public final class GlowUniforms {
	private static final long START = System.nanoTime();

	private GlowUniforms() {
	}

	public static void write(GpuBuffer buffer) {
		ClientConfig c = ClientConfig.get();
		float intensity = c.outlineGlow ? Mth.clamp(c.outlineGlowAmount, 0.0F, 1.0F) * 1.4F : 0.0F;
		float radius = 4.0F + Mth.clamp(c.glowRadius, 0.0F, 1.0F) * 26.0F;
		float taps = c.outlineGlow ? new float[] {8.0F, 12.0F, 18.0F}[Mth.clamp(c.glowQuality, 0, 2)] : 4.0F;
		float time = (System.nanoTime() - START) / 1.0E9F;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			ByteBuffer data = Std140Builder.onStack(stack, 64)
				.putVec4(r(c.outlineColor), g(c.outlineColor), b(c.outlineColor), Mth.clamp(c.glowMode, 0, 2))
				// the sign of the speed carries the pure color switch (the block has no free slot)
				.putVec4(r(c.glowSecondary), g(c.glowSecondary), b(c.glowSecondary), (c.pureGlow ? -1.0F : 1.0F) * (0.2F + c.glowSpeed * 3.0F))
				.putVec4(intensity, radius, c.glowInner, c.glowOuter)
				.putVec4(1.0F + Mth.clamp(c.outlineThickness, 0.0F, 1.0F) * 3.5F, Mth.clamp(c.outlineOpacity, 0.0F, 1.0F), taps, time % 3600.0F)
				.get();
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
		}
	}

	private static float r(int rgb) {
		return ((rgb >> 16) & 0xFF) / 255.0F;
	}

	private static float g(int rgb) {
		return ((rgb >> 8) & 0xFF) / 255.0F;
	}

	private static float b(int rgb) {
		return (rgb & 0xFF) / 255.0F;
	}
}
