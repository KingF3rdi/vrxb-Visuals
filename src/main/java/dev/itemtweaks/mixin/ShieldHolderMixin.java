package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.visual.ShieldStatus;

/** First person: marks who holds the item while it is drawn, for the shield status tint. */
@Mixin(ItemInHandRenderer.class)
public class ShieldHolderMixin {
	@Unique
	private LivingEntity itemtweaks$previousHolder;

	@Inject(method = "renderItem", at = @At("HEAD"))
	private void itemtweaks$holderBegin(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		this.itemtweaks$previousHolder = ShieldStatus.push(entity);
	}

	@Inject(method = "renderItem", at = @At("RETURN"))
	private void itemtweaks$holderEnd(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		ShieldStatus.pop(this.itemtweaks$previousHolder);
		this.itemtweaks$previousHolder = null;
	}
}
