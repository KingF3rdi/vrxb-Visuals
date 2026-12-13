package dev.itemtweaks.mixin;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;

import dev.itemtweaks.visual.Nametags;
import dev.itemtweaks.visual.Projection;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void itemtweaks$captureCamera(
		GraphicsResourceAllocator allocator,
		DeltaTracker deltaTracker,
		boolean renderOutline,
		Camera camera,
		Matrix4f view,
		Matrix4f projection,
		Matrix4f cullingProjection,
		GpuBufferSlice fog,
		Vector4f fogColor,
		boolean renderSky,
		CallbackInfo callback
	) {
		Projection.capture(camera.position(), view, projection);
		Nametags.beginFrame();
	}
}
