package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import dev.itemtweaks.feature.SlotHighlight;

@Mixin(GuiGraphics.class)
public class GuiGraphicsMixin {
	@Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V", at = @At("HEAD"))
	private void itemtweaks$slotColor(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, CallbackInfo callback) {
		// Drawn before the icon is submitted, so the icon and its durability bar stay on top.
		SlotHighlight.paint((GuiGraphics) (Object) this, x, y, stack);
	}
}