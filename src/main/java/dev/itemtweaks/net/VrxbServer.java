package dev.itemtweaks.net;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Relays who is running vrxb Visuals when this mod is on a Fabric server. */
public final class VrxbServer {
	private static final Map<UUID, UUID> users = new ConcurrentHashMap<>();

	private VrxbServer() {
	}

	public static void register() {
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			users.remove(handler.getPlayer().getUUID());
			broadcast(server);
		});
		ServerPlayNetworking.registerGlobalReceiver(VrxbPayloads.Hello.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			users.put(player.getUUID(), player.getUUID());
			broadcast(context.server());
		});
	}

	private static void broadcast(MinecraftServer server) {
		if (server == null) {
			return;
		}
		Set<UUID> ids = Set.copyOf(users.keySet());
		VrxbPayloads.Roster roster = VrxbPayloads.Roster.of(ids);
		for (ServerPlayer player : PlayerLookup.all(server)) {
			if (ServerPlayNetworking.canSend(player, VrxbPayloads.Roster.TYPE)) {
				ServerPlayNetworking.send(player, roster);
			}
		}
	}
}
