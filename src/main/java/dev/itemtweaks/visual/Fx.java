package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** Hit, kill and mace effects: an expanding ring in the world plus a short burst of particles. */
public final class Fx {
	public static final String[] HITS = {"Off", "Ring", "Spark", "Shockwave", "Bloom", "Soul", "Slash"};
	private static final int SLASH = 6;
	/** A glass bubble with a ground ripple, just the glass rings, or the body breaking apart. */
	public static final String[] KILLS = {"Off", "Liquid glass", "Glass rings", "Shatter"};
	private static final int SHATTER = 3;
	public static final String[] MACES = {"Off", "Smash", "Crack", "Gold slam"};
	private static final long LIFE = 700L;
	private static final List<Burst> bursts = new ArrayList<>();
	private static int pendingKill = -1;

	private Fx() {
	}

	public static void register() {
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> render());
	}

	public static void onAttack(LivingEntity target) {
		ClientConfig config = ClientConfig.get();
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
		boolean mace = minecraft.player.getMainHandItem().is(Items.MACE) && minecraft.player.fallDistance > 1.4F;
		if (mace && config.maceEffect > 0) {
			burst(at, config.maceEffect, 0xFFD45A, Kind.MACE);
		} else if (config.hitEffect > 0) {
			burst(at, config.hitEffect, config.effectColor, Kind.HIT);
		}
		pendingKill = target.getId();
		Cue.hit();
	}

	public static void tick(Minecraft minecraft) {
		if (pendingKill >= 0 && minecraft.level != null) {
			var entity = minecraft.level.getEntity(pendingKill);
			if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
				if (entity instanceof LivingEntity living) {
					playKill(living.position().add(0.0, living.getBbHeight() * 0.5, 0.0), (float) living.getY(), living, true);
				}
				pendingKill = -1;
			}
		}
		if (minecraft.level == null || minecraft.player == null) {
			bursts.clear();
			return;
		}
	}

	/** victim may be null; hide takes the real body away while it shatters (not in previews). */
	public static void playKill(Vec3 at, float groundY, LivingEntity victim, boolean hide) {
		ClientConfig config = ClientConfig.get();
		int style = killStyle();
		if (style <= 0) {
			return;
		}
		if (style == SHATTER) {
			ShatterFx.burst(victim, new Vec3(at.x, groundY, at.z), hide);
		} else if (style == 1) {
			KillFx.burst(at, groundY);
		} else {
			burst(at, style, config.effectColor, Kind.KILL);
		}
		Cue.kill();
	}

	/** Plays the selected effect in front of you, for the preview menu. */
	public static void preview(Kind kind) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		Vec3 look = minecraft.player.getLookAngle();
		Vec3 at = minecraft.player.getEyePosition().add(look.scale(3.0)).add(0.0, -0.4, 0.0);
		int style = switch (kind) {
			case HIT -> config.hitEffect;
			case KILL -> config.killEffect;
			case MACE -> config.maceEffect;
		};
		if (style <= 0) {
			style = 1;
		}
		if (kind == Kind.KILL) {
			playKill(at, (float) at.y - 0.9F, minecraft.player, false); // shatter borrows your own body for the preview
			return;
		}
		burst(at, style, kind == Kind.MACE ? 0xFFD45A : config.effectColor, kind);
	}

	private static void burst(Vec3 at, int style, int color, Kind kind) {
		if (kind == Kind.HIT && style == SLASH) {
			SlashFx.play(at, color);
			return;
		}
		Burst burst = new Burst(at, style, color & 0xFFFFFF, System.currentTimeMillis(), kind);
		bursts.add(burst);
		if (bursts.size() > 24) {
			bursts.remove(0);
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null && minecraft.player != null && kind != Kind.KILL) {
			spawn(minecraft, burst);
		}
	}

	private static void render() {
		long now = System.currentTimeMillis();
		Iterator<Burst> iterator = bursts.iterator();
		while (iterator.hasNext()) {
			Burst burst = iterator.next();
			float t = (now - burst.born) / (float) LIFE;
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			float ease = 1.0F - (1.0F - t) * (1.0F - t);
			float fade = 1.0F - t;
			int glass = Math.round(150 * fade * fade);
			int sheen = Math.round(110 * fade);
			float reach = burst.kind == Kind.MACE ? 2.4F : burst.kind == Kind.KILL ? 1.8F : 1.15F;
			float radius = 0.12F + ease * reach;
			Vec3 at = burst.at.add(0.0, ease * (burst.kind == Kind.KILL ? 0.85 : 0.05), 0.0);
			float width = 0.7F + fade * 1.6F;
			Gizmos.circle(at, radius * 1.12F, GizmoStyle.stroke(Ui.withAlpha(burst.color, Math.round(glass * 0.38F)), width * 2.4F)).setAlwaysOnTop();
			Gizmos.circle(at, radius, GizmoStyle.stroke(Ui.withAlpha(burst.color, glass), width)).setAlwaysOnTop();
			Gizmos.circle(at, radius * 0.94F, GizmoStyle.stroke(Ui.withAlpha(0xFFFFFF, sheen), width * 0.28F)).setAlwaysOnTop();
			if (burst.kind == Kind.KILL) {
				Gizmos.line(burst.at, at.add(0.0, 0.6, 0.0), Ui.withAlpha(burst.color, Math.round(glass * 0.7F)), 1.2F).setAlwaysOnTop();
			}
		}
	}

	private static void spawn(Minecraft minecraft, Burst burst) {
		ParticleOptions particle = switch (burst.kind) {
			case MACE -> burst.style == 3 ? ParticleTypes.WAX_ON : ParticleTypes.SONIC_BOOM;
			case KILL -> switch (burst.style) {
				case 2 -> ParticleTypes.ELECTRIC_SPARK;
				case 3 -> ParticleTypes.FIREWORK;
				case 4 -> ParticleTypes.SOUL;
				default -> ParticleTypes.END_ROD;
			};
			case HIT -> switch (burst.style) {
				case 2 -> ParticleTypes.CRIT;
				case 3 -> ParticleTypes.SWEEP_ATTACK;
				case 4 -> ParticleTypes.TOTEM_OF_UNDYING;
				case 5 -> ParticleTypes.SOUL;
				default -> ParticleTypes.ENCHANTED_HIT;
			};
		};
		int count = burst.kind == Kind.MACE && burst.style == 1 ? 6 : burst.style == 4 ? 22 : 16;
		var random = minecraft.player.getRandom();
		for (int i = 0; i < count; i++) {
			double ox = (random.nextDouble() - 0.5) * 0.7;
			double oy = (random.nextDouble() - 0.35) * 0.7;
			double oz = (random.nextDouble() - 0.5) * 0.7;
			minecraft.level.addParticle(particle, burst.at.x, burst.at.y, burst.at.z, ox * 1.4, 0.12 + Math.abs(oy), oz * 1.4);
		}
		if (burst.kind == Kind.HIT) {
			for (int i = 0; i < 8; i++) {
				double ox = (random.nextDouble() - 0.5) * 0.35;
				double oy = random.nextDouble() * 0.25;
				double oz = (random.nextDouble() - 0.5) * 0.35;
				minecraft.level.addParticle(ParticleTypes.CRIT, burst.at.x, burst.at.y, burst.at.z, ox, oy, oz);
			}
		}
	}

	/** Older configs stored one of six kill effects; anything past the list now means liquid glass. */
	private static int killStyle() {
		int style = ClientConfig.get().killEffect;
		return style <= 0 ? 0 : style < KILLS.length ? style : 1;
	}

	public static float previewAge(Kind kind) {
		long now = System.currentTimeMillis();
		float best = 1.0F;
		for (int i = bursts.size() - 1; i >= 0; i--) {
			Burst burst = bursts.get(i);
			if (burst.kind == kind) {
				best = Mth.clamp((now - burst.born) / (float) LIFE, 0.0F, 1.0F);
				break;
			}
		}
		return best;
	}

	public enum Kind {
		HIT,
		KILL,
		MACE
	}

	private record Burst(Vec3 at, int style, int color, long born, Kind kind) {
	}
}
