package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

import dev.itemtweaks.config.ModConfig;

/**
 * Leaving stays on the vanilla button. The first click arms it, and the second click only leaves
 * once a second has passed, so a double click cannot disconnect you by accident.
 */
@Mixin(PauseScreen.class)
public class PauseScreenMixin {
	private static final long COOLDOWN = 1000L;
	private static final long WINDOW = 5000L;
	private static long armedAt = -1L;

	@Shadow
	private Button disconnectButton;

	@Inject(method = "method_72129", at = @At("HEAD"), cancellable = true)
	private void vrxb$secondClickLeaves(CallbackInfo callback) {
		if (!ModConfig.leaveConfirm()) {
			armedAt = -1L;
			return;
		}
		long now = System.currentTimeMillis();
		long since = now - armedAt;
		if (armedAt < 0L || since > WINDOW) {
			armedAt = now;
			if (this.disconnectButton != null) {
				this.disconnectButton.setMessage(Component.literal("Click again to leave"));
			}
			callback.cancel();
			return;
		}
		if (since < COOLDOWN) {
			callback.cancel();
			return;
		}
		armedAt = -1L;
	}

	@Inject(method = "init", at = @At("HEAD"))
	private void vrxb$resetLeave(CallbackInfo callback) {
		armedAt = -1L;
	}
}
