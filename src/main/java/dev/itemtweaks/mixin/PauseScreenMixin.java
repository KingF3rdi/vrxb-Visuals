package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.screen.LeaveConfirmScreen;

@Mixin(PauseScreen.class)
public class PauseScreenMixin {
	@Inject(method = "method_72129", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$confirmLeave(CallbackInfo callback) {
		if (!ModConfig.leaveConfirm()) {
			return;
		}
		callback.cancel();
		Minecraft.getInstance().setScreen(new LeaveConfirmScreen());
	}
}
