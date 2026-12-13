package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Replaces player nametags with rounded glass tags that show health and totem pops.
 * Vanilla still decides who gets a tag (teams, sneaking, distance); this only changes how it looks.
 */
public final class Nametags {
	private static final List<Entry> frame = new ArrayList<>();
	private static ItemStack totem;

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
		Vec3 position = new Vec3(state.x, state.y, state.z).add(attachment).add(0.0, 0.25, 0.0);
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
			Vec3 own = minecraft.player.getPosition(partial).add(0.0, minecraft.player.getBbHeight() + 0.75, 0.0);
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
			// perspective like a real nametag: full size up to 6 blocks, then shrinking with depth (screen[2])
			float scale = Mth.clamp(6.0F / Math.max(screen[2], 0.1F), 0.3F, 1.0F);
			graphics.pose().pushMatrix();
			graphics.pose().translate(screen[0], screen[1]);
			graphics.pose().scale(scale, scale);
			drawTag(graphics, minecraft.font, player, entry, config);
			graphics.pose().popMatrix();
			graphics.nextStratum();
		}
	}

	private static void drawTag(GuiGraphics graphics, Font font, Player player, Entry entry, ClientConfig config) {
		float alpha = entry.discrete ? 0.55F : 1.0F;
		Component name = player.getDisplayName();
		int nameW = font.width(name);

		String health = null;
		int heartW = font.width("\u2764");
		if (config.nametagHealth) {
			float hp = player.getHealth() + player.getAbsorptionAmount();
			if (hp > 0.0F) {
				health = String.format(Locale.ROOT, "%.1f", hp);
			}
		}
		int mainW = 5 + nameW + (health != null ? 5 + heartW + 2 + font.width(health) : 0) + 5;
		int pops = config.nametagPops ? Combat.pops(player) : 0;
		String popText = "-" + pops;
		int popW = pops > 0 ? 3 + 10 + 1 + font.width(popText) + 4 : 0;
		int height = 13;
		boolean below = config.nametagBelowName && entry.below != null;
		int belowW = below ? font.width(entry.below) + 8 : 0;

		int total = mainW + (pops > 0 ? 2 + popW : 0);
		int x = -total / 2;
		int y = -height - (below ? 12 : 0);

		Ui.chip(graphics, x, y, mainW, height, 4.0F, Ui.fade(0xD8141218, alpha));
		int textX = x + 5;
		graphics.drawString(font, name, textX, y + 3, Ui.fade(0xFFFFFFFF, alpha), false);
		if (health != null) {
			int heartX = textX + nameW + 5;
			int heartColor = player.getAbsorptionAmount() > 0.0F ? 0xFFFFC94A : 0xFFFF4D5E;
			graphics.drawString(font, "\u2764", heartX, y + 3, Ui.fade(heartColor, alpha), false);
			float ratio = player.getMaxHealth() <= 0.0F ? 1.0F : player.getHealth() / player.getMaxHealth();
			int hpColor = ratio > 0.6F ? 0xFFF5F6FA : ratio > 0.3F ? 0xFFFFD45A : 0xFFFF6B6B;
			graphics.drawString(font, health, heartX + heartW + 2, y + 3, Ui.fade(hpColor, alpha), false);
		}

		if (pops > 0) {
			int px = x + mainW + 2;
			float flash = Combat.popFlash(player);
			int base = Ui.mix(0xE0B8262F, 0xF0FF7A3D, flash);
			Ui.chip(graphics, px, y, popW, height, 4.0F, Ui.fade(base, alpha));
			graphics.pose().pushMatrix();
			graphics.pose().translate(px + 3, y + 1.5F);
			graphics.pose().scale(0.625F, 0.625F);
			graphics.renderItem(totem(), 0, 0);
			graphics.pose().popMatrix();
			graphics.drawString(font, popText, px + 3 + 10 + 1, y + 3, Ui.fade(0xFFFFFFFF, alpha), false);
		}

		if (below) {
			int bx = -belowW / 2;
			int by = y + height + 1;
			Ui.round(graphics, bx, by, belowW, 11, 3.0F, Ui.fade(0xB0141218, alpha));
			graphics.drawString(font, entry.below, bx + 4, by + 2, Ui.fade(0xFFE6E8EE, alpha), false);
		}
	}

	private static ItemStack totem() {
		if (totem == null) {
			totem = new ItemStack(Items.TOTEM_OF_UNDYING);
		}
		return totem;
	}

	private record Entry(int id, Vec3 position, double distanceSq, boolean discrete, Component below) {
	}
}
