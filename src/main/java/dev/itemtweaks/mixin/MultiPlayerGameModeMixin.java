package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.feature.DropGuard;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$blockSlotDrop(int containerId, int slotIndex, int mouseButton, ClickType clickType, Player player, CallbackInfo callback) {
		if (clickType != ClickType.THROW || player == null || player.containerMenu == null) {
			return;
		}

		ItemStack stack;
		if (slotIndex < 0) {
			stack = player.containerMenu.getCarried();
		} else if (slotIndex < player.containerMenu.slots.size()) {
			stack = player.containerMenu.slots.get(slotIndex).getItem();
		} else {
			return;
		}

		if (DropGuard.block(stack)) {
			callback.cancel();
		}
	}

	@Inject(method = "handleCreativeModeItemDrop", at = @At("HEAD"), cancellable = true)
	private void itemtweaks$blockCreativeDrop(ItemStack stack, CallbackInfo callback) {
		if (DropGuard.block(stack)) {
			callback.cancel();
		}
	}
}
