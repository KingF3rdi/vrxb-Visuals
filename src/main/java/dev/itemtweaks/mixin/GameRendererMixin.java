package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.ModConfig;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$skipTotemRaise(ItemStack stack, CallbackInfo callback) {
		if (ModConfig.skipsPullOut(stack)) {
			callback.cancel();
		}
	}

	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void vrxb$noHurtCam(PoseStack poseStack, float partialTick, CallbackInfo callback) {
		if (ClientConfig.get().noHurtCam) {
			callback.cancel();
		}
	}
}