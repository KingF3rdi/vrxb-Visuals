package dev.itemtweaks.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;

import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

import dev.itemtweaks.visual.GlowUniforms;

/** Lets the glow settings reach the post shaders every frame instead of only when the chain loads. */
@Mixin(PostPass.class)
abstract class PostPassMixin {
	@Shadow
	@Final
	private Map<String, GpuBuffer> customUniforms;

	@ModifyArg(
		method = "<init>",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/GpuDevice;createBuffer(Ljava/util/function/Supplier;ILjava/nio/ByteBuffer;)Lcom/mojang/blaze3d/buffers/GpuBuffer;"),
		index = 1
	)
	private int itemtweaks$writableUniforms(int usage) {
		return usage | GpuBuffer.USAGE_COPY_DST;
	}

	@Inject(method = "addToFrame", at = @At("HEAD"))
	private void itemtweaks$glowConfig(FrameGraphBuilder builder, Map<Identifier, ResourceHandle<RenderTarget>> targets, GpuBufferSlice projection, CallbackInfo callback) {
		GpuBuffer buffer = this.customUniforms.get("GlowConfig");
		if (buffer != null) {
			GlowUniforms.write(buffer);
		}
	}
}
