package dev.itemtweaks.feature;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.itemtweaks.config.ArmorHudOptions;
import dev.itemtweaks.config.ModConfig;

public final class ArmorHud {
	private static final EquipmentSlot[] ORDER = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};
	private static final ItemStack[] PREVIEW = {
		sample(Items.DIAMOND_HELMET, 0.12F),
		sample(Items.DIAMOND_CHESTPLATE, 0.46F),
		sample(Items.DIAMOND_LEGGINGS, 0.74F),
		sample(Items.DIAMOND_BOOTS, 0.91F)
	};

	private ArmorHud() {
	}

	/** Draws in vrxb's own UI size (Ui.zoom), so it looks the same at every GUI scale. */
	public static void render(GuiGraphics graphics, DeltaTracker tickCounter) {
		float zoom = dev.itemtweaks.client.ui.Ui.zoom();
		graphics.pose().pushMatrix();
		graphics.pose().scale(zoom, zoom);
		try {
			renderZoomed(graphics, tickCounter, Math.round(graphics.guiWidth() / zoom), Math.round(graphics.guiHeight() / zoom));
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static void renderZoomed(GuiGraphics graphics, DeltaTracker tickCounter, int zoomW, int zoomH) {
		if (!ModConfig.armorHud()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.options.hideGui || chatOpen(minecraft) || minecraft.screen != null) {
			return;
		}
		ItemStack[] slots = equipped(minecraft.player);
		if (filled(slots) == 0) {
			return;
		}
		boolean keepEmpty = keepEmpty();
		Box box = box(minecraft.font, zoomW, zoomH, slots, keepEmpty);
		paint(graphics, minecraft.font, box.x(), box.y(), slots, keepEmpty);
	}

	public static void preview(GuiGraphics graphics, Font font, int x, int y) {
		paint(graphics, font, x, y, PREVIEW, true);
	}

	public static ItemStack[] editorSlots(Player player) {
		if (player != null) {
			ItemStack[] slots = equipped(player);
			if (filled(slots) > 0) {
				return slots;
			}
		}
		return PREVIEW;
	}

	public static boolean keepEmpty() {
		return ModConfig.armorLayout() == ArmorHudOptions.Layout.HOTBAR;
	}

	public static Box box(Font font, int guiWidth, int guiHeight, ItemStack[] slots, boolean keepEmpty) {
		int[] size = measure(font, slots, keepEmpty);
		return new Box(
			anchorToPixel(ModConfig.armorAnchorX(), guiWidth, size[0]),
			anchorToPixel(ModConfig.armorAnchorY(), guiHeight, size[1]),
			size[0],
			size[1]
		);
	}

	public static float pixelToAnchor(int pixel, int guiSpan, int panelSpan) {
		int span = Math.max(1, guiSpan - panelSpan - 8);
		return Mth.clamp((pixel - 4) / (float) span, 0.0F, 1.0F);
	}

	public static void paint(GuiGraphics graphics, Font font, int x, int y, ItemStack[] slots, boolean keepEmpty) {
		ArmorHudOptions.Layout layout = ModConfig.armorLayout();
		ArmorHudOptions.Readout readout = ModConfig.armorReadout();
		int[] size = measure(font, slots, keepEmpty);
		int shown = keepEmpty ? slots.length : filled(slots);
		if (shown == 0 || size[0] <= 0) {
			return;
		}

		int pad = 3;
		int panelW = size[0];
		int panelH = size[1];
		if (ModConfig.armorTextBackground()) {
			if (layout == ArmorHudOptions.Layout.HOTBAR) {
				// a compact dark tray next to the hotbar
				dev.itemtweaks.client.ui.Ui.round(graphics, x, y, panelW, panelH, 6.0F, 0xD810121A);
			} else {
				dev.itemtweaks.client.ui.Ui.chip(graphics, x, y, panelW, panelH, 5.0F, dev.itemtweaks.client.ui.Ui.glass());
			}
			graphics.nextStratum();
		}
		if (layout == ArmorHudOptions.Layout.HOTBAR) {
			int cell = cellWidth(font, slots, readout);
			int index = 0;
			for (ItemStack stack : slots) {
				if (!keepEmpty && stack.isEmpty()) {
					continue;
				}
				int slotX = x + pad + index * cell;
				int iconX = slotX + (cell - 16) / 2;
				int iconY = y + pad;
				drawIcon(graphics, stack, iconX, iconY);
				index++;
			}
			graphics.nextStratum();
			index = 0;
			for (ItemStack stack : slots) {
				if (!keepEmpty && stack.isEmpty()) {
					continue;
				}
				int slotX = x + pad + index * cell;
				int iconX = slotX + (cell - 16) / 2;
				int iconY = y + pad;
				drawReadout(graphics, font, stack, readout, iconX, iconY, true, cell);
				index++;
			}
			return;
		}

		int textW = textWidth(font, slots, readout);
		int rowH = 18;
		int index = 0;
		for (ItemStack stack : slots) {
			if (stack.isEmpty()) {
				continue;
			}
			int iconX = x + pad;
			int iconY = y + pad + index * rowH + 1;
			drawIcon(graphics, stack, iconX, iconY);
			index++;
		}
		graphics.nextStratum();
		index = 0;
		for (ItemStack stack : slots) {
			if (stack.isEmpty()) {
				continue;
			}
			int iconX = x + pad;
			int iconY = y + pad + index * rowH + 1;
			drawReadout(graphics, font, stack, readout, iconX, iconY, false, textW);
			index++;
		}
	}

	private static void drawIcon(GuiGraphics graphics, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) {
			graphics.fill(x, y, x + 16, y + 16, 0x80202832);
			graphics.renderOutline(x, y, 16, 16, 0x66485A6C);
			return;
		}
		graphics.renderItem(stack, x, y);
	}

	private static void drawReadout(GuiGraphics graphics, Font font, ItemStack stack, ArmorHudOptions.Readout readout, int iconX, int iconY, boolean hotbar, int span) {
		float ratio = ratio(stack);
		if (ratio < 0.0F) {
			if (hotbar && stack.getCount() > 1) {
				// stackables in the tray (totems in the offhand) show how many are left
				caption(graphics, Integer.toString(stack.getCount()), iconX, iconY, 0xFFE6E8EE);
			}
			return;
		}
		int color = barColor(stack);
		if (ratio < 0.2F && dev.itemtweaks.config.ClientConfig.get().armorWarn) {
			float blink = Mth.sin(System.currentTimeMillis() / 140.0F) * 0.5F + 0.5F;
			color = dev.itemtweaks.client.ui.Ui.mix(0xFFFF3B3B, 0xFFFFFFFF, blink * 0.6F);
		}
		if (readout == ArmorHudOptions.Readout.BAR) {
			if (hotbar) {
				int barX = iconX + 2;
				int barY = iconY + 13;
				int width = Math.round(13.0F * ratio);
				graphics.fill(barX, barY, barX + 13, barY + 2, 0xFF000000);
				graphics.fill(barX, barY, barX + width, barY + 1, color);
			} else {
				int barX = iconX + 20;
				int barY = iconY + 6;
				int width = Math.max(0, Math.round((span - 2) * ratio));
				graphics.fill(barX, barY, barX + span, barY + 5, 0xFF000000);
				graphics.fill(barX + 1, barY + 1, barX + 1 + width, barY + 4, color);
			}
			return;
		}

		String text = readout == ArmorHudOptions.Readout.PERCENT
			? Math.round(ratio * 100.0F) + "%"
			: Integer.toString(remaining(stack));
		if (hotbar) {
			// small and calm under the icon; the durability color only once it gets low
			caption(graphics, text, iconX, iconY, ratio < 0.25F ? color : 0xFFE6E8EE);
			return;
		}
		int textX = hotbar ? iconX + (16 - font.width(text)) / 2 : iconX + 20;
		int textY = hotbar ? iconY + 17 : iconY + 4;
		graphics.drawString(font, text, textX, textY, color, true);
	}

	private static void caption(GuiGraphics graphics, String text, int iconX, int iconY, int color) {
		net.minecraft.network.chat.Component line = dev.itemtweaks.client.ui.Ui.caption(text);
		dev.itemtweaks.client.ui.Ui.text(graphics, line, iconX + (16 - dev.itemtweaks.client.ui.Ui.width(line)) / 2, iconY + 18, color);
	}

	private static int[] measure(Font font, ItemStack[] slots, boolean keepEmpty) {
		ArmorHudOptions.Layout layout = ModConfig.armorLayout();
		ArmorHudOptions.Readout readout = ModConfig.armorReadout();
		int shown = keepEmpty ? slots.length : filled(slots);
		if (shown == 0) {
			return new int[] {0, 0};
		}
		int pad = 3;
		if (layout == ArmorHudOptions.Layout.HOTBAR) {
			int cell = cellWidth(font, slots, readout);
			int height = pad * 2 + (readout == ArmorHudOptions.Readout.BAR ? 18 : 26);
			return new int[] {pad * 2 + shown * cell, height};
		}
		int textW = textWidth(font, slots, readout);
		int rowW = 16 + (textW == 0 ? 0 : 4 + textW);
		return new int[] {pad * 2 + rowW, pad * 2 + shown * 18};
	}

	private static int anchorToPixel(float anchor, int guiSpan, int panelSpan) {
		int span = Math.max(0, guiSpan - panelSpan - 8);
		return 4 + Math.round(Mth.clamp(anchor, 0.0F, 1.0F) * span);
	}

	private static boolean chatOpen(Minecraft minecraft) {
		return minecraft.screen instanceof ChatScreen || minecraft.gui.getChat().isChatFocused();
	}

	private static int cellWidth(Font font, ItemStack[] slots, ArmorHudOptions.Readout readout) {
		int width = 20;
		if (readout == ArmorHudOptions.Readout.PERCENT) {
			return Math.max(width, font.width("100%") + 2);
		}
		if (readout == ArmorHudOptions.Readout.NUMBER) {
			for (ItemStack stack : slots) {
				if (ratio(stack) >= 0.0F) {
					width = Math.max(width, font.width(Integer.toString(remaining(stack))) + 2);
				}
			}
		}
		return width;
	}

	private static int textWidth(Font font, ItemStack[] slots, ArmorHudOptions.Readout readout) {
		return switch (readout) {
			case BAR -> 46;
			case PERCENT -> font.width("100%");
			case NUMBER -> {
				int width = font.width("0");
				for (ItemStack stack : slots) {
					if (ratio(stack) >= 0.0F) {
						width = Math.max(width, font.width(Integer.toString(remaining(stack))));
					}
				}
				yield width;
			}
		};
	}

	/** The four armor pieces; the hotbar layout adds the offhand item when there is one. */
	private static ItemStack[] equipped(Player player) {
		ItemStack offhand = player.getOffhandItem();
		boolean extra = ModConfig.armorLayout() == ArmorHudOptions.Layout.HOTBAR && !offhand.isEmpty();
		ItemStack[] slots = new ItemStack[ORDER.length + (extra ? 1 : 0)];
		for (int i = 0; i < ORDER.length; i++) {
			slots[i] = player.getItemBySlot(ORDER[i]);
		}
		if (extra) {
			slots[ORDER.length] = offhand;
		}
		return slots;
	}

	private static int filled(ItemStack[] slots) {
		int count = 0;
		for (ItemStack stack : slots) {
			if (!stack.isEmpty()) {
				count++;
			}
		}
		return count;
	}

	private static int remaining(ItemStack stack) {
		return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
	}

	private static float ratio(ItemStack stack) {
		if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
			return -1.0F;
		}
		return Mth.clamp(remaining(stack) / (float) stack.getMaxDamage(), 0.0F, 1.0F);
	}

	private static int barColor(ItemStack stack) {
		int color = stack.getBarColor();
		if ((color & 0xFF000000) == 0) {
			color |= 0xFF000000;
		}
		return color;
	}

	public record Box(int x, int y, int width, int height) {
		public boolean contains(double mouseX, double mouseY) {
			return mouseX >= this.x - 4 && mouseX < this.x + this.width + 4 && mouseY >= this.y - 4 && mouseY < this.y + this.height + 4;
		}
	}

	private static ItemStack sample(net.minecraft.world.item.Item item, float used) {
		ItemStack stack = new ItemStack(item);
		int damage = Math.round(stack.getMaxDamage() * Mth.clamp(used, 0.0F, 1.0F));
		stack.setDamageValue(Mth.clamp(damage, 0, Math.max(0, stack.getMaxDamage() - 1)));
		return stack;
	}
}
