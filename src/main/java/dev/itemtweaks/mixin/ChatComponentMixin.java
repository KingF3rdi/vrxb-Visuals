package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.gui.components.ChatComponent;

import dev.itemtweaks.hud.ChatArea;

@Mixin(ChatComponent.class)
public class ChatComponentMixin {
	@Inject(method = "forEachLine", at = @At("RETURN"))
	private void itemtweaks$countVisibleLines(CallbackInfoReturnable<Integer> callback) {
		ChatArea.onLinesDrawn(callback.getReturnValue());
	}
}
