package dev.itemtweaks.net;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.itemtweaks.ItemTweaks;

/** Handshake packets so clients can see who else is running vrxb Visuals. */
public final class VrxbPayloads {
	private VrxbPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.playC2S().register(Hello.TYPE, Hello.CODEC);
		PayloadTypeRegistry.playS2C().register(Roster.TYPE, Roster.CODEC);
	}

	public record Hello(UUID uuid) implements CustomPacketPayload {
		public static final Type<Hello> TYPE = new Type<>(ItemTweaks.id("hello"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Hello> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Hello::uuid,
			Hello::new
		);

		@Override
		public Type<Hello> type() {
			return TYPE;
		}
	}

	public record Roster(List<UUID> users) implements CustomPacketPayload {
		public static final Type<Roster> TYPE = new Type<>(ItemTweaks.id("roster"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Roster> CODEC = StreamCodec.composite(
			ByteBufCodecs.collection(ArrayList::new, UUIDUtil.STREAM_CODEC), Roster::users,
			Roster::new
		);

		@Override
		public Type<Roster> type() {
			return TYPE;
		}

		public Roster {
			users = List.copyOf(users);
		}

		public static Roster of(Iterable<UUID> users) {
			List<UUID> copy = new ArrayList<>();
			users.forEach(copy::add);
			return new Roster(copy);
		}
	}
}
