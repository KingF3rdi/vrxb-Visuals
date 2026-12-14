package dev.itemtweaks.mixin;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.Identifier;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.visual.Nametags;
import dev.itemtweaks.visual.Projection;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	private static final Identifier VANILLA_OUTLINE = Identifier.withDefaultNamespace("entity_outline");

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

	@ModifyArg(
		method = "renderLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"),
		index = 0
	)
	private Identifier itemtweaks$glowingOutline(Identifier id) {
		ClientConfig config = ClientConfig.get();
		if (!config.outlines || !id.equals(VANILLA_OUTLINE)) {
			return id;
		}
		int thickness = Math.round(net.minecraft.util.Mth.clamp(config.outlineThickness, 0.0F, 1.0F) * 2.0F);
		int glow = config.outlineGlow ? Math.round(net.minecraft.util.Mth.clamp(config.outlineGlowAmount, 0.0F, 1.0F) * 2.0F) : 0;
		return ItemTweaks.id("entity_glow_" + thickness + "_" + glow);
	}
}
