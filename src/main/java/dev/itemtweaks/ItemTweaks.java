package dev.itemtweaks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

import dev.itemtweaks.net.VrxbPayloads;
import dev.itemtweaks.net.VrxbServer;

public final class ItemTweaks implements ModInitializer {
	public static final String MOD_ID = "itemtweaks";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		VrxbPayloads.register();
		VrxbServer.register();
		LOGGER.info("vrxb Visuals is ready. Press Right Shift in game, or use Mod Menu.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
