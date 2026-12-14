package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

import dev.itemtweaks.visual.Cue;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void vrxb$shieldBreak(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> callback) {
		if (sound != null && Cue.isShieldBreak(sound.getIdentifier())) {
			dev.itemtweaks.visual.ShieldFx.markNearest(sound.getX(), sound.getY(), sound.getZ());
			if (Cue.replaceShieldBreak()) {
				callback.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
			}
		}
	}
}
