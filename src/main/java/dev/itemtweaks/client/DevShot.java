package dev.itemtweaks.client;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.screen.HudMenuScreen;

/**
 * Dev-only check of the visuals, never active for players: with -Dvrxb.shot=1 the client creates a throwaway
 * world, puts an outlined zombie in front of you, and saves screenshots (HUD, cosmetics, menu) to
 * run/screenshots before quitting.
 */
public final class DevShot {
	private record Step(String name, Runnable setup, int delay) {
	}

	private static final List<Step> STEPS = new ArrayList<>();
	private static int ticks;
	private static boolean started;
	private static int ready;
	private static int index = -1;
	private static int wait;
	private static long fpsSum;
	private static int fpsN;

	private DevShot() {
	}

	public static void register() {
		if (System.getProperty("vrxb.shot") == null) {
			return;
		}
		STEPS.add(new Step("vrxb_hud", () -> {
			Minecraft mc = Minecraft.getInstance();
			ClientConfig c = ClientConfig.get();
			c.outlines = true;
			c.hitboxes = true;
			c.mobsToo = true;
			c.hitboxFill = 0.06F;
			c.mobsToo = true;
			c.hat = true;
			c.wings = true;
			c.halo = true;
			c.crystals = true;
			c.scarf = true;
			c.cape = true;
			mc.options.framerateLimit().set(260); // unlimited, so the HUD/menu FPS comparison is not capped
			mc.options.enableVsync().set(false);
			// the test sends no input: no AFK frame cap, and no pause menu when the window loses focus
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.pauseOnLostFocus = false;
			Integer gui = Integer.getInteger("vrxb.gui"); // check that vrxb looks the same at another GUI scale
			if (gui != null) {
				mc.options.guiScale().set(gui);
				mc.resizeDisplay();
			}
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.player.setYRot(0.0F);
			mc.player.setXRot(8.0F);
			mc.player.connection.sendCommand("time set 13000");
			mc.player.connection.sendCommand("fill ~-3 ~ ~1 ~3 ~4 ~9 air");
			mc.player.connection.sendCommand("summon zombie ~ ~ ~5 {NoAI:1b,PersistenceRequired:1b}");
			mc.player.connection.sendCommand("item replace entity @s weapon.offhand with shield");
			dev.itemtweaks.config.ClientConfig hud = dev.itemtweaks.config.ClientConfig.get();
			hud.keystrokes = true;
			hud.cps = true;
			hud.coords = true;
			mc.player.connection.sendCommand("effect give @s speed 90 1");
			mc.player.getCooldowns().addCooldown(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL), 400);
		}, 240));
		STEPS.add(new Step("vrxb_shield_ready", () -> { }, 30));
		STEPS.add(new Step("vrxb_shield_disabled", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.player.getCooldowns().addCooldown(mc.player.getOffhandItem(), 200);
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		}, 30));
		STEPS.add(new Step("vrxb_crystal", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.player.connection.sendCommand("summon end_crystal ~2 ~ ~4 {ShowBottom:0b}");
		}, 30));
		STEPS.add(new Step("vrxb_killfx", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			dev.itemtweaks.visual.KillFx.testBurst(mc.player.position().add(-2.0, 0.0, 4.0));
		}, 4));
		STEPS.add(new Step("vrxb_cosmetics", () -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT), 40));
		STEPS.add(new Step("vrxb_cosmetics_back", () -> {
			ClientConfig.get().wings = false; // the cape alone, wings would cover it
			Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}, 40));
		// every cosmetic over full armor, front and back, to catch clipping
		STEPS.add(new Step("vrxb_armor_front", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.player.connection.sendCommand("item replace entity @s armor.head with netherite_helmet");
			mc.player.connection.sendCommand("item replace entity @s armor.chest with netherite_chestplate");
			mc.player.connection.sendCommand("item replace entity @s armor.legs with netherite_leggings");
			mc.player.connection.sendCommand("item replace entity @s armor.feet with netherite_boots");
			ClientConfig.get().wings = false;
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		}, 40));
		STEPS.add(new Step("vrxb_armor_back", () -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK), 30));
		STEPS.add(new Step("vrxb_armor_wings", () -> {
			ClientConfig c = ClientConfig.get();
			c.wings = true;
			c.cape = false;
			c.wingStyle = Integer.getInteger("vrxb.wing", 2);
		}, 30));
		// crystal effects: the glass bubble when one is placed, the white burst when it blows up
		STEPS.add(new Step("vrxb_crystal_place", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.player.getAbilities().flying = true;
			mc.player.connection.sendCommand("tp @s ~ ~25 ~ ~ 10");
			mc.player.connection.sendCommand("execute rotated ~ 0 run summon end_crystal ^ ^ ^4 {ShowBottom:0b}");
		}, 4));
		STEPS.add(new Step("vrxb_crystal_pop", () -> {
			ClientConfig.get().cleanExplosions = true;
			Minecraft.getInstance().player.connection.sendCommand("damage @e[type=end_crystal,limit=1,sort=nearest] 1");
		}, 2));
		STEPS.add(new Step("vrxb_menu", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			HudMenuScreen.expand("Outlines", "Clock", "Look");
			mc.setScreen(new HudMenuScreen(null));
		}, 240));
		// the same view with one cost removed at a time, to see where frames go
		STEPS.add(new Step("vrxb_noglow", () -> {
			Minecraft.getInstance().setScreen(null);
			dev.itemtweaks.config.ClientConfig.get().outlines = false;
		}, 160));
		STEPS.add(new Step("vrxb_nohud", () -> {
			dev.itemtweaks.config.ClientConfig.get().outlines = true;
			Minecraft.getInstance().options.hideGui = true;
		}, 160));
		STEPS.add(new Step("vrxb_neon", () -> {
			dev.itemtweaks.screen.ClientScreen.glowPresetPublic(2);
			dev.itemtweaks.config.ClientConfig.get().hitboxStyle = 1;
			dev.itemtweaks.config.ClientConfig.get().hitboxMode = 2;
		}, 60));
		// the HUD editor shows the music card with its sample song and lyric line
		STEPS.add(new Step("vrxb_hudedit", () -> Minecraft.getInstance().setScreen(new dev.itemtweaks.hud.HudEditorScreen(null)), 40));
		STEPS.add(new Step("vrxb_preview", () -> {
			Minecraft.getInstance().options.hideGui = false;
			Minecraft.getInstance().player.connection.sendCommand("item replace entity @s weapon.offhand with air");
			Minecraft.getInstance().setScreen(new dev.itemtweaks.screen.PreviewScreen(null));
		}, 60));
		STEPS.add(new Step("vrxb_slash", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(null);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.player.connection.sendCommand("item replace entity @s armor.head with diamond_helmet");
			mc.player.connection.sendCommand("item replace entity @s armor.chest with netherite_chestplate");
			mc.player.connection.sendCommand("item replace entity @s armor.legs with diamond_leggings");
			mc.player.connection.sendCommand("item replace entity @s armor.feet with diamond_boots");
			mc.player.connection.sendCommand("item replace entity @s weapon.offhand with totem_of_undying");
			mc.player.connection.sendCommand("give @s totem_of_undying 5");
			dev.itemtweaks.config.ModConfig.setArmorLayout(dev.itemtweaks.config.ArmorHudOptions.Layout.HOTBAR);
			net.minecraft.world.entity.LivingEntity zombie = nearestZombie(mc);
			if (zombie != null) {
				dev.itemtweaks.visual.SlashFx.play(zombie.position().add(0.0, zombie.getBbHeight() * 0.55, 0.0), ClientConfig.get().effectColor);
			}
		}, 4));
		STEPS.add(new Step("vrxb_shatter", () -> {
			ClientConfig.get().killEffect = 3;
			net.minecraft.world.entity.LivingEntity zombie = nearestZombie(Minecraft.getInstance());
			if (zombie != null) {
				dev.itemtweaks.visual.ShatterFx.burst(zombie, zombie.position(), true);
			}
		}, 6));
		STEPS.add(new Step("vrxb_shatter_late", () -> { }, 12));
		STEPS.add(new Step("vrxb_preview_bat", () -> {
			ClientConfig c = ClientConfig.get();
			c.wingStyle = 1;
			c.halo = false;
			c.crystals = false;
		}, 40));
		STEPS.add(new Step("vrxb_preview_fx", () -> {
			dev.itemtweaks.screen.PreviewScreen screen = new dev.itemtweaks.screen.PreviewScreen(null);
			dev.itemtweaks.screen.PreviewScreen.showTab(4);
			Minecraft.getInstance().setScreen(screen);
			screen.play(dev.itemtweaks.visual.Fx.Kind.HIT);
		}, 7));
		// a crowd of 40, to measure what highlights cost (avgFps is logged per step)
		STEPS.add(new Step("vrxb_crowd", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(null);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			ClientConfig c = ClientConfig.get();
			c.mobsToo = true;
			c.hitboxes = false;
			c.outlines = false;
			mc.options.framerateLimit().set(260); // uncapped, so differences show
			mc.options.enableVsync().set(false);
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED); // no AFK slowdown mid-test
			mc.player.setXRot(0.0F);
			mc.player.connection.sendCommand("gamerule doMobSpawning false");
			for (int i = 0; i < 40; i++) {
				mc.player.connection.sendCommand("summon zombie ~" + (i % 8 - 4) * 1.5 + " ~ ~" + (6 + (i / 8) * 1.5) + " {NoAI:1b,PersistenceRequired:1b}");
			}
		}, 200));
		// name, hitboxes, outlines, max players
		Object[][] crowd = {{"off", false, false, 10}, {"box10", true, false, 10}, {"outline10", false, true, 10}, {"both10", true, true, 10},
				{"both32", true, true, 32}, {"off_again", false, false, 10}};
		for (Object[] run : crowd) {
			STEPS.add(new Step("vrxb_crowd_" + run[0], () -> {
				ClientConfig c = ClientConfig.get();
				c.hitboxes = (Boolean) run[1];
				c.outlines = (Boolean) run[2];
				c.glowLimit = (Integer) run[3];
				Minecraft.getInstance().player.setXRot(0.0F);
			}, 300));
		}
		// every effect style in the wardrobe, to check they all look different: vrxb_fx_h1..h7, k1..k4, m1..m3
		String[] kinds = {"h", "k", "m"};
		int[] counts = {7, 4, 3};
		for (int k = 0; k < 3; k++) {
			for (int s = 1; s <= counts[k]; s++) {
				int kind = k;
				int style = s;
				int delay = kind == 0 && style == 2 ? 3 : kind == 0 ? 5 : 8;
				STEPS.add(new Step("vrxb_fx_" + kinds[k] + s, () -> {
					ClientConfig c = ClientConfig.get();
					dev.itemtweaks.visual.Fx.Kind fx = dev.itemtweaks.visual.Fx.Kind.values()[kind];
					switch (fx) {
						case HIT -> c.hitEffect = style;
						case KILL -> c.killEffect = style;
						case MACE -> c.maceEffect = style;
					}
					dev.itemtweaks.screen.PreviewScreen screen = new dev.itemtweaks.screen.PreviewScreen(null);
					dev.itemtweaks.screen.PreviewScreen.showTab(4 + kind);
					Minecraft.getInstance().setScreen(screen);
					screen.play(fx);
				}, delay));
			}
		}
		STEPS.add(new Step("vrxb_picker", () -> {
			dev.itemtweaks.config.ClientConfig c = dev.itemtweaks.config.ClientConfig.get();
			Minecraft.getInstance().setScreen(new dev.itemtweaks.screen.ColorPickerScreen(null, "Outline color", () -> c.outlineColor, v -> c.outlineColor = v));
		}, 40));
		String only = System.getProperty("vrxb.only"); // e.g. vrxb_preview,vrxb_picker: the setup step plus these
		if (only != null) {
			java.util.List<String> keep = java.util.List.of(only.split(","));
			STEPS.removeIf(step -> !step.name().equals("vrxb_hud") && !keep.contains(step.name()));
		}
		ClientTickEvents.END_CLIENT_TICK.register(DevShot::tick);
	}

	private static net.minecraft.world.entity.LivingEntity nearestZombie(Minecraft mc) {
		net.minecraft.world.entity.LivingEntity best = null;
		for (net.minecraft.world.entity.Entity entity : mc.level.entitiesForRendering()) {
			if (entity.getType() == net.minecraft.world.entity.EntityType.ZOMBIE && entity instanceof net.minecraft.world.entity.LivingEntity zombie
					&& (best == null || zombie.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
				best = zombie;
			}
		}
		return best;
	}

	private static void tick(Minecraft mc) {
		ticks++;
		if (ticks % 100 == 0) {
			System.out.println("[vrxb-shot] tick " + ticks + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName())
					+ " player=" + (mc.player != null) + " step=" + index);
		}
		if (!started) {
			// a fresh game folder opens the accessibility setup first; go straight to the title screen
			if (ticks == 80 && mc.level == null && !(mc.screen instanceof TitleScreen)) {
				mc.setScreen(new TitleScreen());
			}
			if (ticks > 100 && mc.screen instanceof TitleScreen) {
				started = true;
				String name = "VrxbDev" + (System.currentTimeMillis() % 100000);
				LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.EASY, true,
						new GameRules(FeatureFlags.DEFAULT_FLAGS), WorldDataConfiguration.DEFAULT);
				mc.createWorldOpenFlows().createFreshLevel(name, settings, WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, new TitleScreen());
			}
			return;
		}
		if (mc.player == null || mc.level == null || ready++ < 200) {
			return;
		}
		if (wait-- > 0) {
			// average FPS over the second half of a step (the first half lets things settle)
			if (index >= 0 && wait < STEPS.get(index).delay() / 2) {
				fpsSum += mc.getFps();
				fpsN++;
			}
			return;
		}
		if (index >= 0) {
			System.out.println("[vrxb-shot] " + STEPS.get(index).name() + " avgFps=" + (fpsN == 0 ? 0 : fpsSum / fpsN));
			fpsSum = 0;
			fpsN = 0;
			Screenshot.grab(mc.gameDirectory, STEPS.get(index).name() + "_gui" + Integer.getInteger("vrxb.gui", 0) + ".png", mc.getMainRenderTarget(), 1, message -> {
			});
		}
		index++;
		if (index >= STEPS.size()) {
			mc.stop();
			return;
		}
		STEPS.get(index).setup().run();
		wait = STEPS.get(index).delay();
	}
}
