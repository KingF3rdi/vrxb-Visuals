package dev.itemtweaks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.entity.Entity;

import dev.itemtweaks.hud.Stats;
import dev.itemtweaks.visual.Combat;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	@Inject(
		method = "handleEntityEvent",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER)
	)
	private void itemtweaks$countPops(ClientboundEntityEventPacket packet, CallbackInfo callback) {
		if (this.level == null) {
			return;
		}
		Entity entity = packet.getEntity(this.level);
		if (entity != null) {
			Combat.onEntityEvent(entity, packet.getEventId());
		}
	}

	@Inject(
		method = "handleSetTime",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER)
	)
	private void itemtweaks$measureTps(ClientboundSetTimePacket packet, CallbackInfo callback) {
		Stats.onTimePacket(packet.gameTime());
	}

	@Inject(
		method = "handleExplosion",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER)
	)
	private void itemtweaks$crystalBurst(ClientboundExplodePacket packet, CallbackInfo callback) {
		dev.itemtweaks.visual.Fx.onExplosion(packet.center(), packet.radius());
	}

	/** Clean explosions also drops the big puffs of smoke an explosion throws out since 1.21.9. */
	@org.spongepowered.asm.mixin.injection.Redirect(
		method = "handleExplosion",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;trackExplosionEffects(Lnet/minecraft/world/phys/Vec3;FILnet/minecraft/util/random/WeightedList;)V")
	)
	private void itemtweaks$cleanPuffs(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.world.phys.Vec3 center, float radius, int blocks,
			net.minecraft.util.random.WeightedList<net.minecraft.core.particles.ExplosionParticleInfo> particles) {
		if (!dev.itemtweaks.config.ClientConfig.get().cleanExplosions) {
			level.trackExplosionEffects(center, radius, blocks, particles);
		}
	}
}