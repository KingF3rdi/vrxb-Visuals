package dev.itemtweaks.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionResult;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.feature.ArmorHud;
import dev.itemtweaks.feature.WorldItemHighlighter;
import dev.itemtweaks.hud.FloatingLyrics;
import dev.itemtweaks.hud.HudRenderer;
import dev.itemtweaks.hud.Stats;
import dev.itemtweaks.hud.Widgets;
import dev.itemtweaks.music.MediaControl;
import dev.itemtweaks.music.Music;
import dev.itemtweaks.screen.ClientScreen;
import dev.itemtweaks.screen.HudMenuScreen;
import dev.itemtweaks.visual.Combat;
import dev.itemtweaks.visual.CombatFx;
import dev.itemtweaks.visual.CosmeticsLayer;
import dev.itemtweaks.visual.Fx;
import dev.itemtweaks.net.VrxbClient;
import dev.itemtweaks.visual.Nametags;
import dev.itemtweaks.visual.WorldEffects;

public final class ItemTweaksClient implements ClientModInitializer {
	public static final KeyMapping OPEN = new KeyMapping(
		"key.itemtweaks.open",
		InputConstants.Type.KEYSYM,
		GLFW.GLFW_KEY_RIGHT_SHIFT,
		KeyMapping.Category.MISC
	);
	private static final KeyMapping PLAY_PAUSE = media("key.itemtweaks.play_pause");
	private static final KeyMapping NEXT = media("key.itemtweaks.next");
	private static final KeyMapping PREVIOUS = media("key.itemtweaks.previous");

	private static KeyMapping media(String name) {
		return new KeyMapping(name, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KeyMapping.Category.MISC);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		ModConfig.load();
		ClientConfig.load();
		DevShot.register();
		VrxbClient.register();
		KeyBindingHelper.registerKeyBinding(OPEN);
		KeyBindingHelper.registerKeyBinding(PLAY_PAUSE);
		KeyBindingHelper.registerKeyBinding(NEXT);
		KeyBindingHelper.registerKeyBinding(PREVIOUS);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, ItemTweaks.id("nametags"), Nametags::render);
		HudElementRegistry.attachElementBefore(ItemTweaks.id("nametags"), ItemTweaks.id("floating_lyrics"), FloatingLyrics::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, ItemTweaks.id("combat_fx"), CombatFx::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, ItemTweaks.id("armor_hud"), ArmorHud::render);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, ItemTweaks.id("widgets"), HudRenderer::render);
		WorldItemHighlighter.register();
		WorldEffects.register();
		Fx.register();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal crystal) {
				Fx.onCrystal(crystal);
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen) {
				ScreenMouseEvents.allowMouseClick(screen).register((current, event) ->
					!(event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && Widgets.clickMusic(event.x() / Ui.zoom(), event.y() / Ui.zoom(),
						Math.round(client.getWindow().getGuiScaledWidth() / Ui.zoom()), Math.round(client.getWindow().getGuiScaledHeight() / Ui.zoom()))));
				ScreenEvents.afterRender(screen).register((current, graphics, mouseX, mouseY, tickDelta) -> HudRenderer.musicOverChat(graphics, mouseX, mouseY));
			}
			if (screen instanceof PauseScreen) {
				ScreenEvents.afterRender(screen).register((current, graphics, mouseX, mouseY, delta) -> {
					if (!ClientConfig.get().pauseSkin || client.player == null) {
						return;
					}
					int top = current.height / 2 - 80;
					InventoryScreen.renderEntityInInventoryFollowsMouse(
						graphics, current.width - 96, top, current.width - 12, top + 130, 40, 0.0625F, mouseX, mouseY, client.player
					);
				});
			}
		});

		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?>) {
				helper.register(new CosmeticsLayer((RenderLayerParent<AvatarRenderState, PlayerModel>) renderer));
			}
		});

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) {
				Combat.onAttack(entity);
			}
			return InteractionResult.PASS;
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			Stats.onJoin();
			Combat.reset();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Combat.reset());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Music.shutdown());

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Music.tick();
			WorldEffects.tick(client);
			CombatFx.tick(client);
			Fx.tick(client);
			VrxbClient.hello();
			while (PLAY_PAUSE.consumeClick()) {
				MediaControl.send(MediaControl.Action.PLAY_PAUSE);
			}
			while (NEXT.consumeClick()) {
				MediaControl.send(MediaControl.Action.NEXT);
			}
			while (PREVIOUS.consumeClick()) {
				MediaControl.send(MediaControl.Action.PREVIOUS);
			}
			while (OPEN.consumeClick()) {
				if (System.getProperty("vrxb.shot") != null) {
					continue; // the screenshot harness drives the screens; stray Right Shift presses would spoil its shots
				}
				if (client.screen instanceof HudMenuScreen screen) {
					client.setScreen(screen.parent());
				} else if (client.screen instanceof ClientScreen screen) {
					client.setScreen(screen.parent());
				} else {
					client.setScreen(ClientConfig.get().classicMenu ? new ClientScreen(client.screen) : new HudMenuScreen(client.screen));
				}
			}
		});
	}
}
