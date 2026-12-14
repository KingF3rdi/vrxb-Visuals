package dev.itemtweaks.net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import dev.itemtweaks.visual.Peers;

public final class VrxbClient {
	private static boolean sent;

	private VrxbClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(VrxbPayloads.Roster.TYPE, (payload, context) ->
			Peers.remember(payload.users()));
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			sent = false;
			client.execute(VrxbClient::hello);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			sent = false;
			Peers.reset();
		});
	}

	public static void hello() {
		Minecraft minecraft = Minecraft.getInstance();
		if (sent || minecraft.player == null || !ClientPlayNetworking.canSend(VrxbPayloads.Hello.TYPE)) {
			return;
		}
		ClientPlayNetworking.send(new VrxbPayloads.Hello(minecraft.player.getUUID()));
		sent = true;
	}
}
