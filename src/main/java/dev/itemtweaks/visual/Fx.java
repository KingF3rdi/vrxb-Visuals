package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import dev.itemtweaks.config.ClientConfig;

/**
 * Hit, kill and mace effects, each style its own glowing 3D shape (white-hot core, colored glow): a ring, spark
 * spikes, a ground shockwave, a bloom of light with rays, soul spirals, blade slashes; a glass bubble, a beam of
 * light, the body shattering; a ground smash, glowing cracks, a gold pillar.
 */
public final class Fx {
	public static final String[] HITS = {"Off", "Ring", "Spark", "Shockwave", "Bloom", "Soul", "Slash", "Ember"};
	private static final int SLASH = 6;
	private static final int EMBER = 7;
	public static final String[] KILLS = {"Off", "Liquid glass", "Light beam", "Shatter", "Red mist"};
	private static final int SHATTER = 3;
	private static final int RED_MIST = 4;
	/** Ember and red mist keep their own warm colors, like the clips they are modelled on. */
	private static final int HOT_RED = 0xFF3355;
	private static final int MIST_RED = 0xE0243A;
	private static final int EMBER_ORANGE = 0xFF7A2E;
	public static final String[] MACES = {"Off", "Smash", "Crack", "Gold slam"};
	private static final List<Burst> bursts = new ArrayList<>();
	private static int pendingKill = -1;

	private Fx() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(Fx::render);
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
			burst(at, (float) target.getY(), config.maceEffect, 0xFFD45A, Kind.MACE);
		} else if (config.hitEffect > 0) {
			burst(at, (float) target.getY(), config.hitEffect, config.effectColor, Kind.HIT);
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
			pops.clear();
		}
	}

	/** victim may be null; hide takes the real body away while it shatters. */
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
			burst(at, groundY, style, config.effectColor, Kind.KILL);
		}
		Cue.kill();
	}

	/** Plays the selected effect on your own body, for the wardrobe (seen from the front camera). */
	public static void preview(Kind kind) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		LivingEntity self = minecraft.player;
		Vec3 at = self.position().add(0.0, self.getBbHeight() * 0.55, 0.0);
		float ground = (float) self.getY();
		int style = switch (kind) {
			case HIT -> config.hitEffect;
			case KILL -> config.killEffect;
			case MACE -> config.maceEffect;
		};
		if (style <= 0) {
			return;
		}
		if (kind == Kind.KILL) {
			playKill(at, ground, self, true); // your body breaks apart for a moment, then comes back
			return;
		}
		burst(at, ground, style, kind == Kind.MACE ? 0xFFD45A : config.effectColor, kind);
	}

	private static void burst(Vec3 at, float ground, int style, int color, Kind kind) {
		if (kind == Kind.HIT && style == SLASH) {
			SlashFx.play(at, color);
			return;
		}
		Burst burst = new Burst(at, ground, style, color & 0xFFFFFF, System.currentTimeMillis(), kind);
		bursts.add(burst);
		if (bursts.size() > 24) {
			bursts.remove(0);
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null && minecraft.player != null) {
			spawn(minecraft, burst);
		}
	}

	private static long life(Burst burst) {
		return switch (burst.kind) {
			case HIT -> switch (burst.style) {
				case 2 -> 320L;
				case 4 -> 650L;
				case 5 -> 950L;
				case EMBER -> 750L;
				default -> 500L;
			};
			case KILL -> burst.style == RED_MIST ? 1500L : 1200L;
			case MACE -> burst.style == 2 ? 1300L : 800L;
		};
	}

	// ---- rendering ----

	// ---- crystals ----

	private static final List<Pop> pops = new ArrayList<>();
	private static final long BUBBLE_LIFE = 450L;
	private static final long BLAST_LIFE = 700L;

	/** A crystal showed up; only ones within reach get the bubble, not every crystal that comes into view. */
	public static void onCrystal(net.minecraft.world.entity.boss.enderdragon.EndCrystal crystal) {
		Minecraft minecraft = Minecraft.getInstance();
		if (ClientConfig.get().crystalFx && minecraft.player != null && crystal.distanceToSqr(minecraft.player) < 8.0 * 8.0) {
			addPop(new Pop(crystal.position().add(0.0, 1.0, 0.0), false, System.currentTimeMillis()));
		}
	}

	/** An explosion; crystal-sized ones (respawn anchors and beds are close) get the white burst. */
	public static void onExplosion(Vec3 center, float radius) {
		Minecraft minecraft = Minecraft.getInstance();
		if (ClientConfig.get().crystalFx && radius >= 4.5F && radius <= 6.5F && minecraft.player != null && center.distanceToSqr(minecraft.player.position()) < 48.0 * 48.0) {
			addPop(new Pop(center, true, System.currentTimeMillis()));
		}
	}

	private static void addPop(Pop pop) {
		pops.add(pop);
		if (pops.size() > 16) {
			pops.remove(0);
		}
	}

	private static void renderPops(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, long now) {
		Iterator<Pop> iterator = pops.iterator();
		while (iterator.hasNext()) {
			Pop pop = iterator.next();
			float t = (now - pop.born) / (float) (pop.blast ? BLAST_LIFE : BUBBLE_LIFE);
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			Vector3f c = vec(pop.at.subtract(camera));
			Vector3f n = new Vector3f(c).negate().normalize();
			Vector3f u = new Vector3f(n).cross(0.0F, 1.0F, 0.0F);
			if (u.lengthSquared() < 1.0E-4F) {
				u.set(1.0F, 0.0F, 0.0F);
			}
			u.normalize();
			Vector3f v = new Vector3f(u).cross(n).normalize();
			Draw d = new Draw(buffer, pose, n);
			float ease = ease(t);
			float fade = 1.0F - t;
			int tint = BoxFx.mix(0xFFFFFF, ClientConfig.get().crystalColor, 0.15F);
			if (!pop.blast) {
				// a glass bubble swells up around the crystal and fades: bright rim, faint milky inside
				float r = 0.35F + ease * 0.95F;
				d.glow(c, u, v, r, tint, 0.22F * fade, 0.4F);
				d.ring(c, u, v, r, 0.09F, tint, fade * 0.9F);
				continue;
			}
			// a white ring racing out over the ground with rays of light around it, and a flash at the center
			Vector3f x = new Vector3f(1.0F, 0.0F, 0.0F);
			Vector3f z = new Vector3f(0.0F, 0.0F, 1.0F);
			Vector3f ground = new Vector3f(c).add(0.0F, 0.05F, 0.0F);
			float r = 0.6F + ease * 4.2F;
			d.ring(ground, x, z, r, 0.25F * fade + 0.05F, tint, fade);
			RandomSource random = RandomSource.create(pop.born);
			for (int i = 0; i < 22; i++) {
				float a = i * Mth.TWO_PI / 22.0F + (random.nextFloat() - 0.5F) * 0.15F;
				Vector3f dir = new Vector3f(Mth.cos(a), 0.35F + random.nextFloat() * 0.25F, Mth.sin(a)).normalize();
				float length = (0.6F + random.nextFloat() * 0.9F) * (0.4F + ease);
				d.spike(ground, dir, r * 0.55F, length, 0.035F, tint, fade * fade);
			}
			if (t < 0.3F) {
				d.glow(new Vector3f(c).add(0.0F, 0.6F, 0.0F), u, v, 1.6F, tint, 1.0F - t / 0.3F, 0.9F);
			}
		}
	}

	private record Pop(Vec3 at, boolean blast, long born) {
	}

	private static void render(WorldRenderContext context) {
		if (bursts.isEmpty() && pops.isEmpty()) {
			return;
		}
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugQuads());
		PoseStack.Pose pose = context.matrices().last();
		long now = System.currentTimeMillis();
		if (!pops.isEmpty()) {
			renderPops(buffer, pose, camera, now);
		}
		Iterator<Burst> iterator = bursts.iterator();
		while (iterator.hasNext()) {
			Burst burst = iterator.next();
			float t = (now - burst.born) / (float) life(burst);
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			Vector3f c = vec(burst.at.subtract(camera));
			Vector3f feet = new Vector3f(c.x, (float) (burst.ground - camera.y) + 0.03F, c.z);
			Vector3f n = new Vector3f(c).negate().normalize(); // toward the camera
			Vector3f u = new Vector3f(n).cross(0.0F, 1.0F, 0.0F);
			if (u.lengthSquared() < 1.0E-4F) {
				u.set(1.0F, 0.0F, 0.0F);
			}
			u.normalize();
			Vector3f v = new Vector3f(u).cross(n).normalize();
			// billboards sit a little in front of the body, so it doesn't swallow half of them
			Vector3f front = new Vector3f(n).mul(0.5F).add(c);
			RandomSource random = RandomSource.create(burst.born);
			Draw d = new Draw(buffer, pose, n);
			int rgb = burst.color;
			switch (burst.kind) {
				case HIT -> hit(d, burst.style, t, rgb, front, c, u, v, random);
				case KILL -> {
					if (burst.style == RED_MIST) {
						redMist(d, t, front, feet, u, v, random, buffer, pose);
					} else {
						lightBeam(d, t, rgb, front, feet, u, v, random, buffer, pose);
					}
				}
				case MACE -> mace(d, burst.style, t, rgb, front, feet, u, v, random, buffer, pose);
			}
		}
	}

	private static void hit(Draw d, int style, float t, int rgb, Vector3f front, Vector3f c, Vector3f u, Vector3f v, RandomSource random) {
		float ease = ease(t);
		float fade = 1.0F - t;
		switch (style) {
			case 2 -> { // spark: sharp white spikes shooting out
				d.glow(front, u, v, 0.45F * (1.0F - ease * 0.5F), rgb, fade * fade, 0.9F);
				for (int i = 0; i < 12; i++) {
					float a = random.nextFloat() * Mth.TWO_PI;
					Vector3f dir = new Vector3f(u).mul(Mth.cos(a)).add(new Vector3f(v).mul(Mth.sin(a)));
					float length = (0.5F + random.nextFloat() * 0.7F) * (1.0F - ease * 0.7F);
					d.spike(front, dir, 0.08F + ease * 0.7F, length, 0.045F, rgb, fade);
				}
			}
			case 3 -> { // shockwave: flat rings racing out around the body
				Vector3f x = new Vector3f(1.0F, 0.0F, 0.0F);
				Vector3f z = new Vector3f(0.0F, 0.0F, 1.0F);
				d.ring(c, x, z, 0.3F + ease * 2.0F, 0.28F * fade + 0.05F, rgb, fade);
				float late = Mth.clamp((t - 0.15F) / 0.85F, 0.0F, 1.0F);
				if (late > 0.0F) {
					d.ring(new Vector3f(c).add(0.0F, -0.35F, 0.0F), x, z, 0.2F + ease(late) * 1.5F, 0.12F, BoxFx.mix(rgb, 0xFFFFFF, 0.6F), 1.0F - late);
				}
				d.ring(front, u, v, 0.2F + ease * 0.8F, 0.1F, rgb, fade * 0.6F);
			}
			case 4 -> { // bloom: a pop of light with long rays
				d.glow(front, u, v, 0.4F + ease * 1.0F, rgb, 0.95F * (float) Math.pow(fade, 1.5), 0.85F);
				d.glow(front, u, v, 1.0F + ease * 1.8F, rgb, 0.3F * fade, 0.0F);
				for (int i = 0; i < 8; i++) {
					float a = i * Mth.TWO_PI / 8.0F + t * 0.8F + random.nextFloat() * 0.2F;
					Vector3f dir = new Vector3f(u).mul(Mth.cos(a)).add(new Vector3f(v).mul(Mth.sin(a)));
					d.spike(front, dir, 0.1F, 0.6F + 1.4F * ease * (0.6F + random.nextFloat() * 0.4F), 0.03F, rgb, fade * 0.9F);
				}
			}
			case EMBER -> { // ember: a red-hot bloom, a thin white ring, and soft orange embers drifting off
				if (t < 0.4F) {
					float flash = 1.0F - t / 0.4F;
					d.glow(front, u, v, 0.45F + ease * 0.35F, HOT_RED, flash, 0.9F);
					d.glow(front, u, v, 1.0F + ease * 0.6F, HOT_RED, 0.45F * flash, 0.1F);
				}
				if (t < 0.55F) {
					float ring = t / 0.55F;
					d.ring(front, u, v, 0.18F + ease(ring) * 0.75F, 0.03F + 0.03F * (1.0F - ring), 0xFFE8EC, 1.0F - ring);
				}
				Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
				for (int i = 0; i < 11; i++) {
					// a random direction in 3D, so the embers fly around the body and not just across the screen
					Vector3f dir = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() * 0.8F - 0.25F, random.nextFloat() - 0.5F).normalize();
					float reach = 0.35F + random.nextFloat() * 0.75F;
					Vector3f p = new Vector3f(dir).mul(0.1F + ease * reach).add(front).fma(t * t * 0.35F, up);
					float size = 0.07F + random.nextFloat() * 0.09F;
					int ember = BoxFx.mix(EMBER_ORANGE, HOT_RED, random.nextFloat() * 0.5F);
					float alpha = (float) Math.pow(fade, 1.4) * (0.65F + random.nextFloat() * 0.35F);
					d.glow(p, u, v, size * 2.6F, ember, alpha * 0.45F, 0.0F);
					d.glow(p, u, v, size, ember, alpha, 0.55F);
				}
			}
			case 5 -> { // soul: three ghostly spirals winding up around the body
				int soul = BoxFx.mix(rgb, 0x9FF5FF, 0.75F);
				float head = ease * 1.15F; // how far up the spiral has climbed
				float tail = Math.max(0.0F, t * 1.3F - 0.3F);
				for (int k = 0; k < 3; k++) {
					Vector3f last = null;
					float lastF = 0.0F;
					for (int s = 0; s <= 28; s++) {
						float f = s / 28.0F;
						if (f > head) {
							break;
						}
						float angle = f * Mth.TWO_PI * 1.4F + k * Mth.TWO_PI / 3.0F + t * 3.0F;
						float radius = 0.6F * (1.0F - f * 0.5F);
						Vector3f p = new Vector3f(c).add(Mth.cos(angle) * radius, -0.7F + f * 1.9F, Mth.sin(angle) * radius);
						if (last != null && f > tail) {
							// brightest at the climbing tip, fading behind it
							float a0 = fade * Mth.clamp((lastF - tail) / Math.max(0.05F, head - tail), 0.0F, 1.0F);
							float a1 = fade * Mth.clamp((f - tail) / Math.max(0.05F, head - tail), 0.0F, 1.0F);
							d.band(last, p, 0.035F + 0.03F * a0, 0.035F + 0.03F * a1, soul, a0, a1);
						}
						last = p;
						lastF = f;
					}
				}
				d.glow(front, u, v, 0.5F, soul, 0.4F * fade, 0.5F);
			}
			default -> { // ring: a crisp glowing ring that snaps open, with a flash
				d.ring(front, u, v, 0.15F + ease * 0.95F, 0.16F * fade + 0.04F, rgb, fade);
				if (t < 0.3F) {
					d.glow(front, u, v, 0.55F, rgb, 1.0F - t / 0.3F, 0.9F);
				}
			}
		}
	}

	/** Kill: a red column swallows the body, red mist billows out and embers float up out of it. */
	private static void redMist(Draw d, float t, Vector3f front, Vector3f feet, Vector3f u, Vector3f v, RandomSource random,
			VertexConsumer buffer, PoseStack.Pose pose) {
		float ease = ease(t);
		float fade = 1.0F - t;
		ShatterFx.beam(buffer, pose, new Vec3(feet.x, feet.y, feet.z), 2.2F, t * 0.85F, MIST_RED);
		if (t < 0.3F) {
			d.glow(front, u, v, 1.3F, HOT_RED, 1.0F - t / 0.3F, 0.85F);
		}
		// the mist: big soft puffs that swell and drift outward
		for (int i = 0; i < 14; i++) {
			float a = random.nextFloat() * Mth.TWO_PI;
			float r = (0.3F + random.nextFloat() * 0.9F) * (0.4F + ease);
			float h = random.nextFloat() * 1.9F + ease * 0.4F;
			Vector3f p = new Vector3f(feet).add(Mth.cos(a) * r, h, Mth.sin(a) * r);
			float size = (0.45F + random.nextFloat() * 0.5F) * (0.6F + ease * 0.9F);
			d.glow(p, u, v, size, MIST_RED, 0.45F * fade * fade, 0.0F);
		}
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
		for (int i = 0; i < 16; i++) {
			float a = random.nextFloat() * Mth.TWO_PI;
			float r = 0.15F + random.nextFloat() * 0.55F;
			float h = 0.3F + random.nextFloat() * 1.2F;
			float rise = 0.8F + random.nextFloat();
			float size = 0.05F + random.nextFloat() * 0.06F;
			int ember = BoxFx.mix(EMBER_ORANGE, HOT_RED, random.nextFloat() * 0.6F);
			float delay = random.nextFloat() * 0.35F;
			float local = Mth.clamp((t - delay) / 0.65F, 0.0F, 1.0F);
			if (local <= 0.0F || local >= 1.0F) {
				continue;
			}
			Vector3f p = new Vector3f(feet).add(Mth.cos(a) * r, h, Mth.sin(a) * r).fma(ease(local) * rise, up);
			d.glow(p, u, v, size * 2.6F, ember, 0.4F * (1.0F - local), 0.0F);
			d.glow(p, u, v, size, ember, 1.0F - local, 0.6F);
		}
	}

	/** Kill: a pillar of light shoots up, a flash, a ring over the ground and streaks rising. */
	private static void lightBeam(Draw d, float t, int rgb, Vector3f front, Vector3f feet, Vector3f u, Vector3f v, RandomSource random,
			VertexConsumer buffer, PoseStack.Pose pose) {
		float ease = ease(t);
		float fade = 1.0F - t;
		ShatterFx.beam(buffer, pose, new Vec3(feet.x, feet.y, feet.z), 1.9F, t * 0.9F, rgb);
		if (t < 0.35F) {
			d.glow(front, u, v, 1.4F, rgb, 1.0F - t / 0.35F, 0.95F);
		}
		d.ring(feet, new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.0F, 0.0F, 1.0F), 0.3F + ease * 2.6F, 0.22F * fade + 0.04F, rgb, fade);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
		for (int i = 0; i < 12; i++) {
			float a = random.nextFloat() * Mth.TWO_PI;
			float r = 0.2F + random.nextFloat() * 0.6F;
			Vector3f base = new Vector3f(feet).add(Mth.cos(a) * r, 0.0F, Mth.sin(a) * r);
			float delay = random.nextFloat() * 0.3F;
			float local = Mth.clamp((t - delay) / 0.7F, 0.0F, 1.0F);
			if (local > 0.0F && local < 1.0F) {
				d.spike(base, up, ease(local) * (2.0F + random.nextFloat() * 1.5F), 0.5F, 0.035F, BoxFx.mix(rgb, 0xFFFFFF, 0.5F), 1.0F - local);
			}
		}
	}

	private static void mace(Draw d, int style, float t, int rgb, Vector3f front, Vector3f feet, Vector3f u, Vector3f v, RandomSource random,
			VertexConsumer buffer, PoseStack.Pose pose) {
		float ease = ease(t);
		float fade = 1.0F - t;
		Vector3f x = new Vector3f(1.0F, 0.0F, 0.0F);
		Vector3f z = new Vector3f(0.0F, 0.0F, 1.0F);
		switch (style) {
			case 2 -> { // crack: glowing fissures run out over the ground
				float grow = ease(Mth.clamp(t / 0.25F, 0.0F, 1.0F));
				float alpha = 1.0F - smooth(0.55F, 1.0F, t);
				for (int i = 0; i < 9; i++) {
					float a = i * Mth.TWO_PI / 9.0F + (random.nextFloat() - 0.5F) * 0.5F;
					float reach = (1.4F + random.nextFloat() * 1.4F) * grow;
					Vector3f p = new Vector3f(feet);
					int steps = 5;
					for (int s = 0; s < steps; s++) {
						a += (random.nextFloat() - 0.5F) * 0.8F;
						Vector3f dir = new Vector3f(Mth.cos(a), 0.0F, Mth.sin(a));
						float len = reach / steps;
						float width = 0.09F * (1.0F - s / (float) steps) + 0.02F;
						d.flat(p, dir, len, width, rgb, alpha);
						p.add(new Vector3f(dir).mul(len));
					}
				}
				d.glow(feet, x, z, 0.9F * grow, rgb, 0.5F * alpha, 0.6F);
				if (t < 0.25F) {
					d.glow(front, u, v, 1.0F, rgb, 1.0F - t / 0.25F, 0.9F);
				}
			}
			case 3 -> { // gold slam: a gold pillar and a ring
				ShatterFx.beam(buffer, pose, new Vec3(feet.x, feet.y, feet.z), 1.8F, t * 0.8F, rgb);
				d.ring(feet, x, z, 0.4F + ease * 2.8F, 0.3F * fade + 0.05F, rgb, fade);
				d.glow(front, u, v, 0.8F + ease * 0.6F, rgb, 0.8F * fade * fade, 0.8F);
			}
			default -> { // smash: two shockwaves over the ground and a flash at the hit
				d.ring(feet, x, z, 0.4F + ease * 3.2F, 0.4F * fade + 0.06F, rgb, fade);
				float late = Mth.clamp((t - 0.12F) / 0.88F, 0.0F, 1.0F);
				if (late > 0.0F) {
					d.ring(feet, x, z, 0.3F + ease(late) * 2.2F, 0.18F, BoxFx.mix(rgb, 0xFFFFFF, 0.6F), 1.0F - late);
				}
				d.glow(feet, x, z, 1.2F + ease, rgb, 0.35F * fade, 0.3F);
				if (t < 0.3F) {
					d.glow(front, u, v, 1.1F, rgb, 1.0F - t / 0.3F, 0.95F);
				}
			}
		}
	}

	/** Camera-relative quads with a white core and a colored glow. */
	private record Draw(VertexConsumer buffer, PoseStack.Pose pose, Vector3f toCamera) {
		private static final int SEGMENTS = 40;

		void vertex(Vector3f p, int argb) {
			this.buffer.addVertex(this.pose, p.x, p.y, p.z).setColor(argb);
		}

		void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f e, int ca, int cb, int cc, int ce) {
			this.vertex(a, ca);
			this.vertex(b, cb);
			this.vertex(c, cc);
			this.vertex(e, ce);
		}

		/** A soft round glow in the plane of u and v: whiteness at the center, gone at the edge. */
		void glow(Vector3f c, Vector3f u, Vector3f v, float radius, int rgb, float alpha, float white) {
			int center = argb(BoxFx.mix(rgb, 0xFFFFFF, white), alpha);
			int edge = argb(rgb, 0.0F);
			int mid = argb(BoxFx.mix(rgb, 0xFFFFFF, white * 0.4F), alpha * 0.45F);
			for (int i = 0; i < SEGMENTS; i++) {
				Vector3f d0 = dir(u, v, i);
				Vector3f d1 = dir(u, v, i + 1);
				Vector3f m0 = new Vector3f(d0).mul(radius * 0.45F).add(c);
				Vector3f m1 = new Vector3f(d1).mul(radius * 0.45F).add(c);
				this.quad(c, m0, m1, c, center, mid, mid, center);
				this.quad(m0, new Vector3f(d0).mul(radius).add(c), new Vector3f(d1).mul(radius).add(c), m1, mid, edge, edge, mid);
			}
		}

		/** A ring in the plane of u and v: a white-hot line with a colored glow inside and out. */
		void ring(Vector3f c, Vector3f u, Vector3f v, float radius, float width, int rgb, float alpha) {
			// offset (share of width), alpha, whiteness
			float[][] profile = {{-1.2F, 0.0F, 0.0F}, {-0.35F, 0.55F, 0.2F}, {0.0F, 1.0F, 0.85F}, {0.3F, 0.55F, 0.2F}, {1.0F, 0.0F, 0.0F}};
			for (int i = 0; i < SEGMENTS; i++) {
				Vector3f d0 = dir(u, v, i);
				Vector3f d1 = dir(u, v, i + 1);
				for (int k = 0; k + 1 < profile.length; k++) {
					float r0 = Math.max(0.0F, radius + profile[k][0] * width);
					float r1 = Math.max(0.0F, radius + profile[k + 1][0] * width);
					int c0 = argb(BoxFx.mix(rgb, 0xFFFFFF, profile[k][2]), profile[k][1] * alpha);
					int c1 = argb(BoxFx.mix(rgb, 0xFFFFFF, profile[k + 1][2]), profile[k + 1][1] * alpha);
					this.quad(new Vector3f(d0).mul(r0).add(c), new Vector3f(d0).mul(r1).add(c), new Vector3f(d1).mul(r1).add(c),
							new Vector3f(d1).mul(r0).add(c), c0, c1, c1, c0);
				}
			}
		}

		/** A tapered streak along dir, turned to face the camera: white core, colored glow around it. */
		void spike(Vector3f c, Vector3f dir, float start, float length, float width, int rgb, float alpha) {
			Vector3f side = new Vector3f(dir).cross(this.toCamera);
			if (side.lengthSquared() < 1.0E-6F) {
				return;
			}
			side.normalize();
			this.streak(c, dir, side, start, length, width, rgb, alpha);
		}

		/** The same streak lying flat on the ground. */
		void flat(Vector3f c, Vector3f dir, float length, float width, int rgb, float alpha) {
			Vector3f side = new Vector3f(-dir.z, 0.0F, dir.x);
			this.streak(c, dir, side, 0.0F, length, width, rgb, alpha);
		}

		/** One piece of a smooth ribbon from a to b, facing the camera, white core and colored glow. */
		void band(Vector3f a, Vector3f b, float wa, float wb, int rgb, float alphaA, float alphaB) {
			Vector3f side = new Vector3f(b).sub(a).cross(this.toCamera);
			if (side.lengthSquared() < 1.0E-8F) {
				return;
			}
			side.normalize();
			int coreA = argb(BoxFx.mix(rgb, 0xFFFFFF, 0.7F), alphaA);
			int coreB = argb(BoxFx.mix(rgb, 0xFFFFFF, 0.7F), alphaB);
			int glowA = argb(rgb, alphaA * 0.5F);
			int glowB = argb(rgb, alphaB * 0.5F);
			int none = argb(rgb, 0.0F);
			Vector3f sa = new Vector3f(side).mul(wa);
			Vector3f sb = new Vector3f(side).mul(wb);
			Vector3f ga = new Vector3f(side).mul(wa * 3.5F);
			Vector3f gb = new Vector3f(side).mul(wb * 3.5F);
			this.quad(new Vector3f(a).sub(sa), new Vector3f(a).add(sa), new Vector3f(b).add(sb), new Vector3f(b).sub(sb), coreA, coreA, coreB, coreB);
			this.quad(new Vector3f(a).add(sa), new Vector3f(a).add(ga), new Vector3f(b).add(gb), new Vector3f(b).add(sb), glowA, none, none, glowB);
			this.quad(new Vector3f(a).sub(sa), new Vector3f(a).sub(ga), new Vector3f(b).sub(gb), new Vector3f(b).sub(sb), glowA, none, none, glowB);
		}

		private void streak(Vector3f c, Vector3f dir, Vector3f side, float start, float length, float width, int rgb, float alpha) {
			Vector3f base = new Vector3f(dir).mul(start).add(c);
			Vector3f tip = new Vector3f(dir).mul(start + length).add(c);
			int core = argb(BoxFx.mix(rgb, 0xFFFFFF, 0.8F), alpha);
			int coreTip = argb(BoxFx.mix(rgb, 0xFFFFFF, 0.8F), alpha * 0.2F);
			int glow = argb(rgb, alpha * 0.45F);
			int none = argb(rgb, 0.0F);
			Vector3f w = new Vector3f(side).mul(width);
			Vector3f g = new Vector3f(side).mul(width * 3.5F);
			Vector3f wt = new Vector3f(side).mul(width * 0.25F);
			// core
			this.quad(new Vector3f(base).sub(w), new Vector3f(base).add(w), new Vector3f(tip).add(wt), new Vector3f(tip).sub(wt), core, core, coreTip, coreTip);
			// glow on both sides
			this.quad(new Vector3f(base).add(w), new Vector3f(base).add(g), new Vector3f(tip).add(wt), new Vector3f(tip).add(wt), glow, none, none, none);
			this.quad(new Vector3f(base).sub(w), new Vector3f(base).sub(g), new Vector3f(tip).sub(wt), new Vector3f(tip).sub(wt), glow, none, none, none);
		}

		private static Vector3f dir(Vector3f u, Vector3f v, int i) {
			float a = i * Mth.TWO_PI / SEGMENTS;
			return new Vector3f(u).mul(Mth.cos(a)).add(new Vector3f(v).mul(Mth.sin(a)));
		}
	}

	private static Vector3f vec(Vec3 v) {
		return new Vector3f((float) v.x, (float) v.y, (float) v.z);
	}

	private static int argb(int rgb, float alpha) {
		return (Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255) << 24) | (rgb & 0xFFFFFF);
	}

	private static float ease(float x) {
		return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
	}

	private static float smooth(float from, float to, float x) {
		float t = Mth.clamp((x - from) / (to - from), 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	private static void spawn(Minecraft minecraft, Burst burst) {
		ParticleOptions particle;
		int count;
		switch (burst.kind) {
			case MACE -> {
				particle = burst.style == 3 ? ParticleTypes.WAX_ON : ParticleTypes.POOF;
				count = 18;
			}
			case KILL -> {
				particle = ParticleTypes.END_ROD;
				count = burst.style == RED_MIST ? 0 : 14; // red mist draws its own embers
			}
			default -> {
				particle = switch (burst.style) {
					case 2 -> ParticleTypes.CRIT;
					case 3 -> ParticleTypes.CLOUD;
					case 4 -> ParticleTypes.END_ROD;
					case 5 -> ParticleTypes.SOUL;
					default -> ParticleTypes.ENCHANTED_HIT;
				};
				count = burst.style == EMBER ? 0 : burst.style == 3 ? 8 : 12; // ember draws its own
			}
		}
		var random = minecraft.player.getRandom();
		Vec3 at = burst.kind == Kind.MACE ? new Vec3(burst.at.x, burst.ground + 0.1, burst.at.z) : burst.at;
		for (int i = 0; i < count; i++) {
			double ox = (random.nextDouble() - 0.5) * 0.7;
			double oy = (random.nextDouble() - 0.35) * 0.7;
			double oz = (random.nextDouble() - 0.5) * 0.7;
			minecraft.level.addParticle(particle, at.x, at.y, at.z, ox * 0.6, 0.05 + Math.abs(oy) * 0.3, oz * 0.6);
		}
	}

	/** Older configs stored one of six kill effects; anything past the list now means liquid glass. */
	private static int killStyle() {
		int style = ClientConfig.get().killEffect;
		return style <= 0 ? 0 : style < KILLS.length ? style : 1;
	}

	public enum Kind {
		HIT,
		KILL,
		MACE
	}

	private record Burst(Vec3 at, float ground, int style, int color, long born, Kind kind) {
	}
}
