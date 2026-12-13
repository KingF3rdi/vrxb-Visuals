package dev.itemtweaks.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.object.equipment.ShieldModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.MaterialSet;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemDisplayContext;

import dev.itemtweaks.visual.ShieldStatus;

/** Shield status: tints the held shield by state, makes it see-through below 100% opacity, and adds a glow pass. */
@Mixin(ShieldSpecialRenderer.class)
public class ShieldSpecialRendererMixin {
	private static final String SUBMIT = "submit(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V";
	private static final String PART = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ZZILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;I)V";

	@Shadow
	@Final
	private ShieldModel model;

	@Shadow
	@Final
	private MaterialSet materials;

	@ModifyArg(method = SUBMIT, at = @At(value = "INVOKE", target = PART), index = 8)
	private int itemtweaks$tint(int color) {
		Integer tint = ShieldStatus.tint();
		return tint == null ? color : tint;
	}

	@ModifyArg(method = SUBMIT, at = @At(value = "INVOKE", target = PART), index = 2)
	private RenderType itemtweaks$seeThrough(RenderType original) {
		Integer tint = ShieldStatus.tint();
		if (tint == null || (tint >>> 24) >= 250) {
			return original;
		}
		return RenderTypes.entityTranslucent(ModelBakery.NO_PATTERN_SHIELD.atlasLocation());
	}

	/** Glow: the shield once more with the emissive, additive "eyes" type in the status color. */
	@Inject(method = SUBMIT, at = @At("TAIL"))
	private void itemtweaks$glow(@Nullable DataComponentMap components, ItemDisplayContext context, PoseStack poseStack,
			SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline, CallbackInfo ci) {
		Integer tint = ShieldStatus.tint();
		if (tint == null || !ShieldStatus.glow()) {
			return;
		}
		int r = Math.round(((tint >> 16) & 0xFF) * 0.7F);
		int g = Math.round(((tint >> 8) & 0xFF) * 0.7F);
		int b = Math.round((tint & 0xFF) * 0.7F);
		int glow = 0xFF000000 | (r << 16) | (g << 8) | b;
		RenderType eyes = RenderTypes.eyes(ModelBakery.NO_PATTERN_SHIELD.atlasLocation());
		var sprite = this.materials.get(ModelBakery.NO_PATTERN_SHIELD);
		poseStack.pushPose();
		poseStack.scale(1.0F, -1.0F, -1.0F);
		collector.submitModelPart(this.model.handle(), poseStack, eyes, 0xF000F0, OverlayTexture.NO_OVERLAY, sprite, false, false, glow, null, 0);
		collector.submitModelPart(this.model.plate(), poseStack, eyes, 0xF000F0, OverlayTexture.NO_OVERLAY, sprite, false, false, glow, null, 0);
		poseStack.popPose();
	}
}
