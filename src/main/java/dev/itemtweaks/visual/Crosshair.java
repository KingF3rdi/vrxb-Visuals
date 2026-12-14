package dev.itemtweaks.visual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** Extra crosshairs drawn instead of the vanilla one. Style 0 keeps the vanilla crosshair. */
public final class Crosshair {
	public static final String[] STYLES = {"Vanilla", "Dot", "Plus", "Cross", "Circle", "Gap"};

	private Crosshair() {
	}

	public static boolean replacesVanilla() {
		ClientConfig config = ClientConfig.get();
		return config.crosshair && config.crosshairStyle > 0;
	}

	public static void render(GuiGraphics graphics) {
		if (!replacesVanilla()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson()) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		float cx = graphics.guiWidth() / 2.0F;
		float cy = graphics.guiHeight() / 2.0F;
		int rgb = config.crosshairColor;
		if (config.crosshairTarget && minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living.isAlive()) {
			rgb = 0xFF4D4D;
		}
		float gap = 2.0F + config.crosshairGap * 5.0F;
		if (config.crosshairDynamic) {
			float speed = (float) minecraft.player.getDeltaMovement().horizontalDistance();
			gap += Mth.clamp(speed * 18.0F, 0.0F, 4.0F);
		}
		float arm = 2.0F + config.crosshairSize * 7.0F;
		int color = 0xFF000000 | (rgb & 0xFFFFFF);
		int outline = 0xC0000000;
		switch (config.crosshairStyle) {
			case 1 -> dot(graphics, cx, cy, 1.6F, color, config.crosshairOutline);
			case 3 -> {
				line(graphics, cx, cy, arm, gap, color, outline, config.crosshairOutline, true);
			}
			case 4 -> Ui.outlineRound(graphics, Math.round(cx - gap - 2), Math.round(cy - gap - 2), Math.round((gap + 2) * 2), Math.round((gap + 2) * 2), gap + 2, color);
			case 5 -> line(graphics, cx, cy, arm, gap + 1.5F, color, outline, true, false);
			default -> line(graphics, cx, cy, arm, gap, color, outline, config.crosshairOutline, false);
		}
		if (config.crosshairCooldown) {
			float strength = minecraft.player.getAttackStrengthScale(0.0F);
			if (strength < 1.0F) {
				int w = Math.round(10 * strength);
				Ui.round(graphics, Math.round(cx - 5), Math.round(cy + gap + arm + 2), 10, 1, 0.5F, 0x60FFFFFF);
				Ui.round(graphics, Math.round(cx - 5), Math.round(cy + gap + arm + 2), w, 1, 0.5F, color);
			}
		}
	}

	private static void dot(GuiGraphics graphics, float cx, float cy, float r, int color, boolean outline) {
		if (outline) {
			Ui.dot(graphics, cx, cy, r + 0.8F, 0xC0000000);
		}
		Ui.dot(graphics, cx, cy, r, color);
	}

	private static void line(GuiGraphics graphics, float cx, float cy, float arm, float gap, int color, int outline, boolean bordered, boolean diagonal) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		int turns = diagonal ? 2 : 4;
		float start = diagonal ? 45.0F : 0.0F;
		for (int i = 0; i < turns; i++) {
			graphics.pose().pushMatrix();
			graphics.pose().rotate((float) Math.toRadians(start + i * (diagonal ? 90 : 90)));
			if (!diagonal && i % 2 == 1) {
				graphics.pose().rotate((float) Math.toRadians(90));
			}
			if (bordered) {
				Ui.round(graphics, Math.round(gap) - 1, -1, Math.round(arm) + 2, 3, 1.0F, outline);
			}
			Ui.round(graphics, Math.round(gap), 0, Math.round(arm), 1, 0.5F, color);
			graphics.pose().popMatrix();
		}
		graphics.pose().popMatrix();
	}
}
