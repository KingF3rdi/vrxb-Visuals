package dev.itemtweaks.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.config.HighlightStyle;
import dev.itemtweaks.config.ModConfig;

public final class WorldItemHighlighter {
	private static final double RANGE = 64.0;
	private static boolean disabled;

	private WorldItemHighlighter() {
	}

	public static void register() {
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(WorldItemHighlighter::render);
	}

	private static void render(WorldRenderContext context) {
		if (disabled || !dev.itemtweaks.config.ClientConfig.get().markDroppedItems || ModConfig.highlightIds().isEmpty()) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}

		try {
			float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			AABB area = minecraft.player.getBoundingBox().inflate(RANGE);
			var items = minecraft.level.getEntitiesOfClass(
				ItemEntity.class,
				area,
				entity -> ModConfig.highlight(entity.getItem()) != null
			);
			for (ItemEntity entity : items) {
				HighlightStyle style = ModConfig.highlight(entity.getItem());
				if (style == null || style.opacity() <= 0.0F) {
					continue;
				}
				double x = Mth.lerp(partial, entity.xOld, entity.getX());
				double y = Mth.lerp(partial, entity.yOld, entity.getY());
				double z = Mth.lerp(partial, entity.zOld, entity.getZ());
				float bob = Mth.sin((entity.tickCount + partial) / 10.0F + entity.bobOffs) * 0.1F + 0.1F;
				AABB box = new AABB(x - 0.25, y + bob, z - 0.25, x + 0.25, y + bob + 0.4, z + 0.25);
				if (style.glow()) {
					Gizmos.cuboid(box.inflate(0.28), GizmoStyle.fill(style.argb(0.12F))).setAlwaysOnTop();
					Gizmos.cuboid(box.inflate(0.14), GizmoStyle.fill(style.argb(0.22F))).setAlwaysOnTop();
					Gizmos.cuboid(box, GizmoStyle.stroke(style.argb(0.85F), 2.0F)).setAlwaysOnTop();
				} else {
					Gizmos.cuboid(box, GizmoStyle.strokeAndFill(style.edgeArgb(), 2.0F, style.argb())).setAlwaysOnTop();
				}
			}
		} catch (Throwable throwable) {
			disabled = true;
			ItemTweaks.LOGGER.error("Dropped-item highlights were disabled because world rendering failed", throwable);
		}
	}
}
