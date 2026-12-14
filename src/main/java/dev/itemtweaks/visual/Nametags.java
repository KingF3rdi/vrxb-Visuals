package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Replaces player nametags with rounded tags that show the name and totem pops.
 * Vanilla still decides who gets a tag (teams, sneaking, distance); this only changes how it looks.
 */
public final class Nametags {
	private static final List<Entry> frame = new ArrayList<>();

	private Nametags() {
	}

	public static void beginFrame() {
		frame.clear();
	}

	/** Called instead of the vanilla player nametag. Returns true when the custom tag takes over. */
	public static boolean capture(AvatarRenderState state) {
		if (!ClientConfig.get().nametags || state.nameTag == null) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return false;
		}
		Entity entity = minecraft.level.getEntity(state.id);
		if (!(entity instanceof Player player) || isBot(minecraft, player)) {
			return false;
		}
		Vec3 attachment = state.nameTagAttachment != null ? state.nameTagAttachment : new Vec3(0.0, state.boundingBoxHeight + 0.5, 0.0);
		// vanilla draws the name just under the attachment point; the tag sits at the same spot
		Vec3 position = new Vec3(state.x, state.y, state.z).add(attachment);
		frame.add(new Entry(state.id, position, state.distanceToCameraSq, state.isDiscrete, state.scoreText));
		return true;
	}

	/**
	 * Server NPCs (Citizens and the like) are player entities too. Real players are listed in the tab list; NPCs
	 * usually are not, or carry a version-2 UUID. A bot keeps the vanilla nametag.
	 */
	private static boolean isBot(Minecraft minecraft, Player player) {
		if (player == minecraft.player) {
			return false;
		}
		return player.getUUID().version() == 2 || minecraft.getConnection() == null
				|| minecraft.getConnection().getPlayerInfo(player.getUUID()) == null;
	}

	/** Draws in vrxb's own UI size (Ui.zoom), so it looks the same at every GUI scale. */
	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		float zoom = dev.itemtweaks.client.ui.Ui.zoom();
		graphics.pose().pushMatrix();
		graphics.pose().scale(zoom, zoom);
		try {
			renderZoomed(graphics, deltaTracker, Math.round(graphics.guiWidth() / zoom), Math.round(graphics.guiHeight() / zoom));
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static void renderZoomed(GuiGraphics graphics, DeltaTracker deltaTracker, int zoomW, int zoomH) {
		ClientConfig config = ClientConfig.get();
		Minecraft minecraft = Minecraft.getInstance();
		if (!config.nametags || minecraft.level == null || minecraft.player == null || minecraft.options.hideGui) {
			return;
		}
		List<Entry> entries = new ArrayList<>(frame);
		if (config.nametagOwn && !minecraft.options.getCameraType().isFirstPerson() && entries.stream().noneMatch(entry -> entry.id == minecraft.player.getId())) {
			float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
			Vec3 own = minecraft.player.getPosition(partial).add(0.0, minecraft.player.getBbHeight() + 0.5, 0.0);
			Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
			entries.add(new Entry(minecraft.player.getId(), own, own.distanceToSqr(camera), minecraft.player.isDiscrete(), null));
		}
		entries.sort(Comparator.comparingDouble(Entry::distanceSq).reversed());
		for (Entry entry : entries) {
			if (!(minecraft.level.getEntity(entry.id) instanceof Player player)) {
				continue;
			}
			float[] screen = Projection.toGui(entry.position, zoomW, zoomH);
			if (screen == null) {
				continue;
			}
			// like vanilla: behind a block a sneaking player's tag is hidden, anyone else's shows faded through it
			boolean blocked = blocked(minecraft, player, entry.position);
			if (blocked && entry.discrete) {
				continue;
			}
			// like vanilla: one font pixel is 0.025 blocks in the world, so the tag grows up close and shrinks far away
			float scale = 0.025F * Projection.pixelsPerBlock(screen[2], zoomH);
			if (scale < 0.08F) {
				continue;
			}
			graphics.pose().pushMatrix();
			graphics.pose().translate(Projection.snap(screen[0]), Projection.snap(screen[1]));
			graphics.pose().scale(scale, scale);
			drawTag(graphics, minecraft.font, player, entry, config, blocked ? 0.4F : 1.0F);
			graphics.pose().popMatrix();
			graphics.nextStratum();
		}
	}

	private static boolean blocked(Minecraft minecraft, Player player, Vec3 tag) {
		Vec3 eye = minecraft.gameRenderer.getMainCamera().position();
		return minecraft.level.clip(new net.minecraft.world.level.ClipContext(eye, tag, net.minecraft.world.level.ClipContext.Block.VISUAL,
				net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
	}

	private static void drawTag(GuiGraphics graphics, Font font, Player player, Entry entry, ClientConfig config, float alpha) {
		Component name = player.getDisplayName();
		int nameW = font.width(name);
		boolean badge = config.nametagBadge && Peers.wears(player);
		int badgeW = badge ? 12 : 0;
		boolean own = player == net.minecraft.client.Minecraft.getInstance().player;
		int pops = config.nametagPops && (!own || config.nametagOwnPops) ? TotemPops.count(player) : 0;
		String popText = pops > 0 ? " -" + pops : "";
		int popW = pops > 0 ? font.width(popText) : 0;
		int mainW = 5 + nameW + popW + 5;
		int height = 13;
		boolean below = config.nametagBelowName && entry.below != null;
		int belowW = below ? font.width(entry.below) + 8 : 0;

		int total = (badge ? badgeW + 2 : 0) + mainW;
		int x = -total / 2;
		int y = -2 - (below ? 12 : 0);

		if (badge) {
			int accent = 0xFF000000 | (config.accent & 0xFFFFFF);
			Ui.chip(graphics, x, y, badgeW, height, 4.0F, Ui.fade(Ui.mix(Ui.glass(0x141218), accent, 0.35F), alpha));
			graphics.drawString(font, "V", x + 3, y + 3, Ui.fade(accent, alpha), false);
			x += badgeW + 2;
		}

		Ui.chip(graphics, x, y, mainW, height, 4.0F, Ui.fade(Ui.glass(0x141218), alpha));
		int textX = x + 5;
		graphics.drawString(font, name, textX, y + 3, Ui.fade(0xFFFFFFFF, alpha), false);
		if (pops > 0) {
			graphics.drawString(font, popText, textX + nameW, y + 3, Ui.fade(TotemPops.color(pops), alpha), false);
		}

		if (below) {
			int bx = -belowW / 2;
			int by = y + height + 1;
			Ui.round(graphics, bx, by, belowW, 11, 3.0F, Ui.fade(0xB0141218, alpha));
			graphics.drawString(font, entry.below, bx + 4, by + 2, Ui.fade(0xFFE6E8EE, alpha), false);
		}
	}

	private record Entry(int id, Vec3 position, double distanceSq, boolean discrete, Component below) {
	}
}
