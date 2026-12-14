package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import dev.itemtweaks.config.ClientConfig;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void vrxb$cleanExplosions(
		ParticleOptions options,
		double x,
		double y,
		double z,
		double dx,
		double dy,
		double dz,
		CallbackInfoReturnable<Particle> callback
	) {
		if (!ClientConfig.get().cleanExplosions || options == null) {
			return;
		}
		var type = options.getType();
		if (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER) {
			callback.setReturnValue(null);
		}
	}
}
