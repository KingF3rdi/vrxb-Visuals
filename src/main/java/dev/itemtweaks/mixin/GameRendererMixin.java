package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.config.ModConfig;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$skipTotemRaise(ItemStack stack, CallbackInfo callback) {
		if (ModConfig.skipsPullOut(stack)) {
			callback.cancel();
		}
	}
}