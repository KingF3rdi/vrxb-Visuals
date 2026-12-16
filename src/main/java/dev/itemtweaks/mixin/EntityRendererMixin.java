package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.culling.Frustum;
import dev.itemtweaks.visual.ShatterFx;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.visual.Outlines;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	/** A body that shatters is drawn in pieces by ShatterFx, so the vanilla corpse is not drawn. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$shattered(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (ShatterFx.hides(entity.getId())) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
	private void itemtweaks$outline(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		int color = Outlines.color(entity);
		ClientConfig config = ClientConfig.get();
		if (color == 0 && config.crystalGlow && entity instanceof EndCrystal) {
			color = 0xFF000000 | (config.crystalColor & 0xFFFFFF);
		}
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
