package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import dev.itemtweaks.feature.DropGuard;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$blockKeyDrop(boolean dropStack, CallbackInfoReturnable<Boolean> callback) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.screen != null) {
			return;
		}
		LocalPlayer player = (LocalPlayer) (Object) this;
		if (DropGuard.block(player.getMainHandItem())) {
			callback.setReturnValue(false);
		}
	}
}
