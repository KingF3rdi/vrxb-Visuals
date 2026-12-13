package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.config.ModConfig;

@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin {
	@Inject(method = "shouldPlaySwapAnimation", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$skipSwap(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
		if (ModConfig.skipsPullOut(stack)) {
			callback.setReturnValue(false);
		}
	}

	@Inject(method = "swapAnimationScale", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$zeroSwap(ItemStack stack, CallbackInfoReturnable<Float> callback) {
		if (ModConfig.skipsPullOut(stack)) {
			callback.setReturnValue(0.0F);
		}
	}
}
