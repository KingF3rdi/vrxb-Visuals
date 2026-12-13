package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

import dev.itemtweaks.visual.ShieldStatus;

/** The shield-break sound is how other players' disabled shields are noticed (see ShieldStatus). */
@Mixin(SoundManager.class)
public class SoundManagerMixin {
	@Inject(method = "play", at = @At("HEAD"))
	private void itemtweaks$shieldBreak(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		ShieldStatus.onSound(sound);
	}
}
