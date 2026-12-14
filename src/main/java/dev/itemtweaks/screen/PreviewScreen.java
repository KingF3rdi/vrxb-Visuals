package dev.itemtweaks.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.visual.Fx;

/** Plays hit, kill, and mace effects on your own skin so you can pick one. */
public final class PreviewScreen extends Screen {
	private final Screen parent;
	private ThemedButton hit;
	private ThemedButton kill;
	private ThemedButton mace;
	private long playedAt = -1L;
	private int playedColor = 0xFF5A36;

	public PreviewScreen(Screen parent) {
		super(Component.literal("Preview"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		int x = this.width / 2 - 210;
		int y = this.height / 2 - 46;
		this.hit = this.addRenderableWidget(new ThemedButton(x, y, 168, 20, hitLabel(), button -> this.cycle(Fx.Kind.HIT)));
		this.kill = this.addRenderableWidget(new ThemedButton(x, y + 24, 168, 20, killLabel(), button -> this.cycle(Fx.Kind.KILL)));
		this.mace = this.addRenderableWidget(new ThemedButton(x, y + 48, 168, 20, maceLabel(), button -> this.cycle(Fx.Kind.MACE)));
		this.addRenderableWidget(new ThemedButton(x, y + 78, 168, 20, Component.literal("Done"), button -> this.onClose()));
	}

	private void cycle(Fx.Kind kind) {
		ClientConfig config = ClientConfig.get();
		switch (kind) {
			case HIT -> config.hitEffect = Math.floorMod(config.hitEffect + 1, Fx.HITS.length);
			case KILL -> config.killEffect = Math.floorMod(config.killEffect + 1, Fx.KILLS.length);
			case MACE -> config.maceEffect = Math.floorMod(config.maceEffect + 1, Fx.MACES.length);
		}
		this.hit.setMessage(hitLabel());
		this.kill.setMessage(killLabel());
		this.mace.setMessage(maceLabel());
		this.playedColor = kind == Fx.Kind.MACE ? 0xFFD45A : config.effectColor;
		this.playedAt = System.currentTimeMillis();
		Fx.preview(kind);
	}

	private static Component hitLabel() {
		return Component.literal("Hit  " + Fx.HITS[Math.floorMod(ClientConfig.get().hitEffect, Fx.HITS.length)]);
	}

	private static Component killLabel() {
		return Component.literal("Kill  " + Fx.KILLS[Math.floorMod(ClientConfig.get().killEffect, Fx.KILLS.length)]);
	}

	private static Component maceLabel() {
		return Component.literal("Mace  " + Fx.MACES[Math.floorMod(ClientConfig.get().maceEffect, Fx.MACES.length)]);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int x = this.width / 2 - 218;
		int y = this.height / 2 - 78;
		Ui.chip(graphics, x, y, 184, 188, 8.0F, 0xF0101016);
		Ui.text(graphics, Ui.medium("Preview"), x + 12, y + 10, Ui.TEXT);
		Ui.text(graphics, Ui.medium("Click a style. It plays on your skin."), x + 12, y + 24, Ui.MUTED);
		if (this.minecraft.player != null) {
			int cx = this.width / 2 + 70;
			int cy = this.height / 2 + 10;
			float age = this.playedAt < 0L ? 1.0F : (System.currentTimeMillis() - this.playedAt) / 700.0F;
			if (age >= 0.0F && age < 1.0F) {
				float radius = 22.0F + age * 48.0F;
				int alpha = Math.round(210 * (1.0F - age));
				Ui.outlineRound(graphics, Math.round(cx - radius), Math.round(cy - radius - 20), Math.round(radius * 2), Math.round(radius * 2), radius, Ui.withAlpha(this.playedColor, alpha));
			}
			InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, cx - 55, cy - 100, cx + 55, cy + 30, 55, 0.0625F, mouseX, mouseY, this.minecraft.player);
		}
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public void onClose() {
		ClientConfig.save();
		this.minecraft.setScreen(this.parent);
	}
}
