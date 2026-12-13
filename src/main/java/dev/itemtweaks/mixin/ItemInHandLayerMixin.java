package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.visual.ShieldStatus;

/** Third person: marks which player holds the item while it is drawn, for the shield status tint. */
@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
	@Unique
	private LivingEntity itemtweaks$previousHolder;

	@Inject(method = "submitArmWithItem", at = @At("HEAD"))
	private void itemtweaks$holderBegin(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
			PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		Minecraft minecraft = Minecraft.getInstance();
		LivingEntity holder = null;
		if (state instanceof AvatarRenderState avatar && minecraft.level != null
				&& minecraft.level.getEntity(avatar.id) instanceof LivingEntity living) {
			holder = living;
		}
		this.itemtweaks$previousHolder = ShieldStatus.push(holder);
	}

	@Inject(method = "submitArmWithItem", at = @At("RETURN"))
	private void itemtweaks$holderEnd(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
			PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		ShieldStatus.pop(this.itemtweaks$previousHolder);
		this.itemtweaks$previousHolder = null;
	}
}
