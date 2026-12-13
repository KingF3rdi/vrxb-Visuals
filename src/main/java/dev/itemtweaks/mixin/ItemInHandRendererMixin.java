package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.config.ModConfig;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Shadow
	private ItemStack mainHandItem;
	@Shadow
	private ItemStack offHandItem;
	@Shadow
	private float mainHandHeight;
	@Shadow
	private float oMainHandHeight;
	@Shadow
	private float offHandHeight;
	@Shadow
	private float oOffHandHeight;

	@Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$skipPullOut(ItemStack previous, ItemStack next, CallbackInfoReturnable<Boolean> callback) {
		if (ModConfig.skipsPullOut(next)) {
			callback.setReturnValue(true);
		}
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void itemtweaks$holdStillAfterTick(CallbackInfo callback) {
		this.itemtweaks$holdStill(net.minecraft.client.Minecraft.getInstance().player);
	}

	@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
	private void itemtweaks$holdStill(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo callback) {
		this.itemtweaks$holdStill(player);
	}

	private void itemtweaks$holdStill(LocalPlayer player) {
		if (player == null) {
			return;
		}
		if (ModConfig.skipsPullOut(player.getMainHandItem())) {
			this.mainHandItem = player.getMainHandItem();
			this.mainHandHeight = 1.0F;
			this.oMainHandHeight = 1.0F;
		}
		if (ModConfig.skipsPullOut(player.getOffhandItem())) {
			this.offHandItem = player.getOffhandItem();
			this.offHandHeight = 1.0F;
			this.oOffHandHeight = 1.0F;
		}
	}
}
