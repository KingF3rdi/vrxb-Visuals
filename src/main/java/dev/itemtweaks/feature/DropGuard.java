package dev.itemtweaks.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.config.ModConfig;

public final class DropGuard {
	private static String lastId = "";
	private static long lastTick = Long.MIN_VALUE;

	private DropGuard() {
	}

	public static boolean block(ItemStack stack) {
		if (!ModConfig.isDropProtected(stack)) {
			return false;
		}

		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player != null) {
			String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
			long tick = minecraft.player.tickCount;
			if (!id.equals(lastId) || tick - lastTick > 20L) {
				minecraft.player.displayClientMessage(
					Component.translatable("message.itemtweaks.drop_blocked", stack.getHoverName()),
					true
				);
				lastId = id;
				lastTick = tick;
			}
		}
		return true;
	}
}
