package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import dev.itemtweaks.config.ClientConfig;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"))
	private static void vrxb$lowFire(PoseStack poseStack, MultiBufferSource buffer, TextureAtlasSprite sprite, CallbackInfo callback) {
		if (ClientConfig.get().lowFire) {
			poseStack.translate(0.0F, -0.4F, 0.0F);
		}
	}
}
