package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.visual.ShieldFx;

@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
	@Inject(
		method = "submitArmWithItem",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
		)
	)
	private void vrxb$shieldStatus(
		ArmedEntityRenderState state,
		net.minecraft.client.renderer.item.ItemStackRenderState itemState,
		ItemStack stack,
		HumanoidArm arm,
		PoseStack pose,
		SubmitNodeCollector collector,
		int light,
		CallbackInfo callback
	) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		LivingEntity holder = null;
		double best = 1.5;
		for (var entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			double distance = living.distanceToSqr(state.x, state.y, state.z);
			if (distance < best) {
				best = distance;
				holder = living;
			}
		}
		if (holder != null) {
			ShieldFx.overlay(holder, stack, pose, collector);
		}
	}
}
