package com.omnispell.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.omnispell.Omnispell;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class OmnispellClient implements ClientModInitializer {
	public static final String CATEGORY = "key.category.omnispell.omnispell";
	public static final KeyMapping[] CAST = new KeyMapping[WandItem.SLOTS];
	public static KeyMapping HUD;
	public static KeyMapping BOOK;
	/** Savior's leap. */
	public static KeyMapping LEAP;
	/** Xaero's minimap key: null when Xaero's Minimap is not installed. */
	public static KeyMapping MAP;

	private static boolean sprintWasDown;
	private static final boolean[] castDown = new boolean[WandItem.SLOTS];
	private static int sprintTicks = 100;
	private static int flapIn = 0;
	/** A Dragon Egg wand's click waiting a moment to see if a second follows (-1 plain, -2 sneaking; 0 none). */
	private static int pendingClick;
	private static long pendingAt;
	/** How soon a second click makes a double-click, in ticks. */
	private static final int DOUBLE_CLICK = 5;

	private static boolean eggWand(net.minecraft.world.entity.player.Player player) {
		net.minecraft.world.item.ItemStack wand = player.getMainHandItem();
		return WandItem.isWand(wand) && WandItem.effectiveCore(wand).has("egg");
	}

	/** Does a click with this wand wait for a possible second? Only a sneaking click on a Dragon Egg wand, and only while its bite is on: a plain click casts at once. */
	private static boolean eggDouble(net.minecraft.world.entity.player.Player player, boolean sneaking) {
		return sneaking && eggWand(player) && ClientSettings.get().eggDig;
	}

	@Override
	public void onInitializeClient() {
		FamiliarRender.register();
		com.omnispell.client.costume.BladeLight.register();
		SerpentRender.register();
		EagleRender.register();
		WizardHatLayer.register();
		WizardRobeLayer.register();
		// What is known about creatures by their number belongs to one world only: numbers are handed out afresh by the next one.
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientState.forgetCreatures());
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientState.forgetCreatures();
			com.omnispell.spell.Transfigure.CLIENT.clear();
			ClientState.ledger = new java.util.ArrayList<>();
			ClientState.cacheActive = false;
			ClientState.shownSlot = -1;
			RitualArmorLayer.WORN.clear();
			pendingClick = 0;
		});
		VeinLayer.register();
		com.omnispell.client.costume.CostumeLayer.register();
		ElementLayer.register();
		ItemTints.register();
		BlockLooks.register();
		RitualArmorLayer.register();
		// Double-tap sprint while in the air with a wand: walk on air.
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) return;
			boolean down = client.options.keySprint.isDown();
			sprintTicks++;
			if (down && !sprintWasDown) {
				boolean wand = WandItem.isWand(client.player.getMainHandItem()) || WandItem.isWand(client.player.getOffhandItem());
				if (sprintTicks <= 7 && wand && !client.player.onGround() && client.screen == null) {
					ClientPlayNetworking.send(new OmniNet.CastSpell(-3));
					sprintTicks = 100;
				} else {
					sprintTicks = 0;
				}
			}
			sprintWasDown = down;
			// An owl glides, and beats its wings while jump is held. The press that leaves the ground is a jump, not a beat.
			boolean aloft = !client.isPaused() && com.omnispell.costume.OwlForm.aloft(client.player);
			boolean jump = client.player.input.jumping;
			if (!jump) flapIn = 0;
			else if (!aloft) flapIn = com.omnispell.costume.OwlForm.FLAP_EVERY;
			else if (flapIn > 0) flapIn--;
			if (aloft) {
				if (jump && flapIn == 0) {
					ClientPlayNetworking.send(new OmniNet.CastSpell(-6));
					flapIn = com.omnispell.costume.OwlForm.FLAP_EVERY;
				}
				com.omnispell.costume.OwlForm.glide(client.player, client.player.input.forwardImpulse > 0, client.player.input.shiftKeyDown);
			}
			// A lone click on a Dragon Egg wand, once no second has followed: it does what a click always does.
			if (pendingClick != 0 && ClientState.clientTick - pendingAt > DOUBLE_CLICK) {
				ClientPlayNetworking.send(new OmniNet.CastSpell(pendingClick));
				pendingClick = 0;
			}
		});
		// Left-click with a wand in the main hand casts the selected spell (sneak: next slot) instead of punching.
		net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
			if (!WandItem.isWand(player.getMainHandItem())) return false;
			if (clickCount > 0) {
				boolean sneaking = player.isShiftKeyDown();
				int single = sneaking ? -2 : -1;
				if (eggDouble(player, sneaking)) {
					// A Dragon Egg wand: two sneaking clicks close together bite instead of switching spells twice.
					if (pendingClick == single && ClientState.clientTick - pendingAt <= DOUBLE_CLICK) {
						pendingClick = 0;
						ClientPlayNetworking.send(new OmniNet.CastSpell(-4));
					} else {
						if (pendingClick != 0) ClientPlayNetworking.send(new OmniNet.CastSpell(pendingClick));
						pendingClick = single;
						pendingAt = ClientState.clientTick;
					}
				} else {
					if (pendingClick != 0) {
						ClientPlayNetworking.send(new OmniNet.CastSpell(pendingClick));
						pendingClick = 0;
					}
					ClientPlayNetworking.send(new OmniNet.CastSpell(single));
				}
				player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			}
			return true;
		});
		// Right-click with a Dragon Egg wand (not sneaking): a blink where you look, while the ward rises as ever.
		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
			if (world.isClientSide() && hand == net.minecraft.world.InteractionHand.MAIN_HAND && !player.isShiftKeyDown() && eggWand(player) && ClientSettings.get().eggBlink) {
				ClientPlayNetworking.send(new OmniNet.CastSpell(-5));
			}
			return net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand));
		});
		// Armor shows its charm slots, and what is set in them.
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			int slots = com.omnispell.charm.Charms.slots(stack);
			if (slots == 0) return;
			java.util.List<com.omnispell.charm.Charms.Set> sets = com.omnispell.charm.Charms.stored(stack);
			lines.add(net.minecraft.network.chat.Component.literal("Charm slots: " + sets.size() + "/" + slots).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
			for (com.omnispell.charm.Charms.Set set : sets) {
				StringBuilder text = new StringBuilder(" \u25C6 " + set.gem() + ": ");
				boolean first = true;
				for (java.util.Map.Entry<String, Integer> e : set.charms().entrySet()) {
					if (!first) text.append(", ");
					text.append(com.omnispell.charm.Charms.ALL.get(e.getKey()).name()).append(' ').append(com.omnispell.charm.Charms.roman(e.getValue()));
					first = false;
				}
				lines.add(net.minecraft.network.chat.Component.literal(text.toString()).withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
			}
			for (int i = sets.size(); i < slots; i++) {
				lines.add(net.minecraft.network.chat.Component.literal(" \u25C7 empty").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
			}
		});
		int[] defaults = {InputConstants.KEY_Z, InputConstants.KEY_X, InputConstants.KEY_C, InputConstants.KEY_V, InputConstants.KEY_B};
		for (int i = 0; i < CAST.length; i++) {
			CAST[i] = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.omnispell.cast_" + (i + 1), defaults[i], CATEGORY));
		}
		HUD = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.omnispell.hud", InputConstants.KEY_H, CATEGORY));
		BOOK = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.omnispell.book", InputConstants.KEY_G, CATEGORY));
		LEAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.omnispell.leap", InputConstants.KEY_LALT, CATEGORY));
		if (MapKey.XAERO) MAP = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.omnispell.map", InputConstants.KEY_M, CATEGORY));
		// another mod's key that sits on a spell key out of the box is moved aside, once
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(KeyClash::settle);

		ClientPlayNetworking.registerGlobalReceiver(OmniNet.SyncState.TYPE, (payload, context) -> ClientState.readState(payload.json()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.Ledger.TYPE, (payload, context) -> ClientState.readLedger(payload.json()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.SyncVitals.TYPE, (payload, context) -> ClientState.readVitals(payload.json()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.BookMessage.TYPE, (payload, context) -> ClientState.say(payload.ok(), payload.text()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.OpenBook.TYPE, (payload, context) -> context.client().setScreen(new BookScreen()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.OpenWaypoint.TYPE, (payload, context) ->
				context.client().setScreen(new WaypointScreen(payload.pairId(), payload.name(), payload.color(), payload.taken())));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.OpenSummoned.TYPE, (payload, context) -> context.client().setScreen(new SummonedScreen(payload.json())));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.Shroud.TYPE, (payload, context) -> {
			if (payload.ticks() <= 0) ClientState.shrouded.remove(payload.entityId());
			else ClientState.shrouded.put(payload.entityId(), ClientState.clientTick + payload.ticks());
		});
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.CacheTarget.TYPE, (payload, context) -> {
			ClientState.cacheActive = payload.active();
			ClientState.cacheX = payload.x();
			ClientState.cacheY = payload.y();
			ClientState.cacheZ = payload.z();
		});
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.LeapTo.TYPE, (payload, context) -> LeapMotion.start(context.client(), payload));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.CorruptionLevel.TYPE, (payload, context) -> {
			if (payload.percent() <= 0) ClientState.corruptionLevels.remove(payload.entityId());
			else ClientState.corruptionLevels.put(payload.entityId(), payload.percent());
		});
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.Inert.TYPE, (payload, context) -> {
			if ("none".equals(payload.look())) com.omnispell.spell.Transfigure.CLIENT.remove(payload.entityId());
			else com.omnispell.spell.Transfigure.CLIENT.put(payload.entityId(), payload.look());
		});
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.RitualArmor.TYPE, (payload, context) -> RitualArmorLayer.put(payload.entityId(), payload.look(), payload.color(), payload.ticks()));
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.ConjureTint.TYPE, (payload, context) -> {
			int c = payload.color();
			int r = (c >> 16 & 255), g = (c >> 8 & 255), b = (c & 255);
			r = (r * 3 + 255) / 4; g = (g * 3 + 255) / 4; b = (b * 3 + 255) / 4; // keep the creature's own markings readable
			if (ClientState.conjureTints.size() > 4096) {
				ClientState.conjureTints.clear();
				com.omnispell.spell.Conjuring.CLIENT_CONJURED.clear();
				ClientState.conjureElements.clear();
			}
			ClientState.conjureTints.put(payload.entityId(), 0xFF000000 | r << 16 | g << 8 | b);
			com.omnispell.spell.Conjuring.CLIENT_CONJURED.add(payload.entityId());
			if (ElementLayer.knows(payload.element())) ClientState.conjureElements.put(payload.entityId(), payload.element());
		});
		ClientPlayNetworking.registerGlobalReceiver(OmniNet.ScreenFx.TYPE, (payload, context) -> {
			ClientState.flashKind = payload.kind();
			ClientState.flashIntensity = payload.intensity();
			ClientState.flashColor = payload.color();
			ClientState.flashAtTick = ClientState.clientTick;
		});

		HudRenderCallback.EVENT.register(ManaHud::extract);

		ClientTickEvents.END_CLIENT_TICK.register(OmnispellClient::tick);
	}

	private static void tick(Minecraft client) {
		ClientState.clientTick++;
		if (client.player == null) return;
		ClientSettings settings = ClientSettings.get();
		while (HUD.consumeClick()) {
			settings.showMana = !settings.showMana;
			ClientSettings.save();
			client.player.omni$sendOverlayMessage(Component.literal(settings.showMana ? "Mana shown" : "Mana hidden"));
		}
		boolean leap = false;
		while (LEAP.consumeClick()) leap = true;
		if (leap && client.screen == null && com.omnispell.costume.Leap.can(client.player)) ClientPlayNetworking.send(new OmniNet.CastSpell(-7));
		LeapMotion.tick(client);
		com.omnispell.client.costume.BladeDrip.tick(client);
		while (MAP != null && MAP.consumeClick()) {
			if (client.screen == null) MapKey.press();
		}
		while (BOOK.consumeClick()) {
			if (client.screen != null) continue;
			if (hasBook(client)) {
				ClientPlayNetworking.send(new OmniNet.BookAction("sync", ""));
				client.setScreen(new BookScreen());
			} else {
				client.player.omni$sendOverlayMessage(Component.literal("You need a Book of Words."));
			}
		}
		for (int i = 0; i < CAST.length; i++) {
			// A held key repeats: only its first press counts.
			boolean pressed = false;
			while (CAST[i].consumeClick()) pressed = true;
			boolean held = castDown[i];
			castDown[i] = CAST[i].isDown();
			if (pressed && !(held && castDown[i])) {
				if (client.screen != null) continue;
				net.minecraft.world.item.ItemStack wand = WandItem.heldWand(client.player);
				if (wand.isEmpty()) continue;
				pressSpellKey(client, wand, i, settings);
			}
		}
	}

	/**
	 * First press: show the spell's name above the bar and make it the selected spell.
	 * Second press soon after (or the first, with double-tap switched off): cast it.
	 */
	private static void pressSpellKey(Minecraft client, net.minecraft.world.item.ItemStack wand, int slot, ClientSettings settings) {
		long since = ClientState.clientTick - ClientState.shownAtTick;
		// A held key repeats within the same tick or the next; that is not a second press.
		boolean second = ClientState.shownSlot == slot && since >= 2 && since <= settings.doubleTapTicks;
		// Pressing the key of the spell that is already selected, without it being a double-tap, puts the wand back to no spell: left-click is then the plain bolt.
		if (settings.doubleTap && !second && since >= 2 && WandItem.selected(wand) == slot && WandItem.spell(wand, slot) != null) {
			ClientPlayNetworking.send(new OmniNet.BookAction("select", "-1"));
			client.player.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("No spell selected: left-click throws a bolt"));
			ClientState.shownSlot = slot;          // a quick second press still casts it
			ClientState.shownAtTick = ClientState.clientTick;
			ClientState.hideName = true;
			return;
		}
		ClientState.hideName = false;
		ClientState.shownSlot = slot;
		ClientState.shownAtTick = ClientState.clientTick;
		if (WandItem.spell(wand, slot) == null) return;
		if (!settings.doubleTap || second) {
			ClientPlayNetworking.send(new OmniNet.CastSpell(slot));
			client.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			// After a cast the next press starts over: name first, then cast.
			if (settings.doubleTap) ClientState.shownAtTick = ClientState.clientTick - settings.doubleTapTicks - 1 + 12;
			ClientState.castAtTick = ClientState.clientTick;
		} else {
			ClientPlayNetworking.send(new OmniNet.BookAction("select", String.valueOf(slot)));
		}
	}

	/** True if the player carries the book, loose or inside a bundle. */
	private static boolean hasBook(Minecraft client) {
		Inventory inventory = client.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			net.minecraft.world.item.ItemStack stack = inventory.getItem(i);
			if (stack.is(OmniItems.GRIMOIRE)) return true;
			net.minecraft.world.item.component.BundleContents contents = stack.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
			if (contents != null) {
				for (net.minecraft.world.item.ItemStack inside : contents.items()) {
					if (inside.is(OmniItems.GRIMOIRE)) return true;
				}
			}
		}
		return client.player.getAbilities().instabuild;
	}
}
