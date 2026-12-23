package com.omnispell;

import com.omnispell.data.WordBank;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import com.omnispell.player.Mana;
import com.omnispell.player.PlayerStore;
import com.omnispell.spell.Casting;
import com.omnispell.spell.MobControl;
import com.omnispell.spell.Modifiers;
import com.omnispell.spell.SpellCrafting;
import com.omnispell.spell.Summons;
import com.omnispell.spell.Tasks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

public class Omnispell implements ModInitializer {
	public static final String MOD_ID = "omnispell";
	public static final Logger LOG = LoggerFactory.getLogger("Omnispell");
	public static OmniConfig CONFIG = new OmniConfig();

	private static final java.util.Map<java.util.UUID, Boolean> CREATIVE_SEEN = new java.util.HashMap<>();

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	/** What a new player finds in their Soul Bind bundle: a starter wand, the book and one pair of waypoints. */
	public static List<ItemStack> starterKit(ServerPlayer player) {
		List<ItemStack> kit = new java.util.ArrayList<>();
		kit.add(WandItem.create("oak", "flint"));
		kit.add(new ItemStack(OmniItems.GRIMOIRE));
		kit.add(com.omnispell.waypoint.WaypointItem.newPair(player));
		return kit;
	}

	@Override
	public void onInitialize() {
		CONFIG = OmniConfig.load();
		com.omnispell.spell.SpellGenerator.purgeLegacyCache();
		com.omnispell.world.MagicMobs.register();
		WordBank.load();
		com.omnispell.alchemy.Alchemy.load();
		com.omnispell.alchemy.Vats.register();
		OmniItems.register();
		com.omnispell.charm.Charms.register();
		com.omnispell.familiar.Familiars.register();
		com.omnispell.spell.Conjuring.register();
		// Conjured masonry gives nothing when broken: the block simply goes.
		net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
				!(level instanceof net.minecraft.server.level.ServerLevel server) || com.omnispell.spell.Masonry.breakBlock(server, pos));
		// An owl flies on its own wings, not an elytra's.
		net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents.ALLOW.register(entity -> !com.omnispell.costume.OwlForm.is(entity));
		// An owl does not fight or mine.
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				com.omnispell.costume.OwlForm.hindered(player) ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
		net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
				com.omnispell.costume.OwlForm.hindered(player) ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
		net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !com.omnispell.costume.OwlForm.hindered(player));
		com.omnispell.boss.Lairs.register();
		com.omnispell.world.Cauldrons.register();
		com.omnispell.world.ForestFeatures.register();
		com.omnispell.world.Arcanist.register();
		com.omnispell.world.PortalRuins.register();
		PlayerStore.register();
		com.omnispell.waypoint.Waypoints.register();
		com.omnispell.spell.Lodes.register();
		com.omnispell.spell.Haggling.register();
		com.omnispell.block.WandBenchBlock.register();
		com.omnispell.waypoint.Summoning.register();
		OmniNet.register();
		com.omnispell.compat.Tints.register();
		com.omnispell.compat.LootDrops.register();
		com.omnispell.compat.GraveDanger.register();
		com.omnispell.item.Amulets.register();
		OmniLoot.register();
		OmniCommands.register();
		registerMessages();
		registerWaypointMessages();
		registerRazza();
		registerEvents();
		LOG.info("Omnispell ready: {} words of power", WordBank.obtainableCount());
	}

	/** A player is leaving, just before the game saves them (see LeavingMixin): what was only for a while ends, and their book is put away. */
	public static void leaving(ServerPlayer player) {
		com.omnispell.spell.CombatEffects.endShield(player);
		com.omnispell.spell.SpellCrafting.left(player);
		com.omnispell.spell.Ritual.left(player);
		com.omnispell.costume.OwlForm.forget(player);
		com.omnispell.costume.Leap.forget(player);
		PlayerStore.unload(player);
		com.omnispell.player.CreativeLedger.left(player);
		com.omnispell.player.AirWalk.forget(player);
		com.omnispell.spell.Weapons.forget(player);
		Modifiers.clear(player);
	}

	private static void registerMessages() {
		ServerPlayNetworking.registerGlobalReceiver(OmniNet.CastSpell.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (payload.slot() == -6) {
				com.omnispell.costume.OwlForm.flap(player);
				return;
			}
			if (payload.slot() == -7) {
				com.omnispell.costume.Leap.use(player);
				return;
			}
			ItemStack wand = WandItem.heldWand(player);
			if (wand.isEmpty() || com.omnispell.costume.OwlForm.hindered(player)) return;
			if (payload.slot() == -4) {
				com.omnispell.spell.DragonEgg.dig(player, wand); // a Dragon Egg wand, double-clicked
				return;
			}
			if (payload.slot() == -5) {
				com.omnispell.spell.DragonEgg.blink(player, wand); // sneaking, double-clicked
				return;
			}
			if (payload.slot() == -3) {
				com.omnispell.player.AirWalk.toggle(player);
				return;
			}
			if (payload.slot() == -2) {
				WandItem.cycle(player, wand);
				return;
			}
			if (payload.slot() == -1) {
				try {
					com.omnispell.costume.Tint.enter(player);
					Casting.primary(player, wand);
				} finally {
					com.omnispell.costume.Tint.clear();
				}
				return;
			}
			int slot = Math.min(WandItem.SLOTS - 1, payload.slot());
			if (payload.slot() >= 0 && slot != WandItem.selected(wand)) WandItem.select(wand, slot);
			try {
				Casting.cast(player, wand, slot);
			} finally {
				com.omnispell.costume.Tint.clear();
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(OmniNet.CraftSpell.TYPE, (payload, context) -> {
			if (payload.spellType().startsWith("ritual:")) { // a ritual's parts come one to a line
				com.omnispell.spell.Ritual.craft(context.player(), payload.spellType().substring(7), payload.words());
				return;
			}
			List<String> words = payload.words().isEmpty() ? List.of() : Arrays.asList(payload.words().split(","));
			SpellCrafting.craft(context.player(), payload.spellType(), words, payload.target().isEmpty() ? null : payload.target());
		});
		ServerPlayNetworking.registerGlobalReceiver(OmniNet.BookAction.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			switch (payload.action()) {
				case "save" -> SpellCrafting.savePending(player);
				case "discard" -> SpellCrafting.discardPending(player);
				case "forget" -> SpellCrafting.forget(player, payload.arg());
				case "forget_word" -> SpellCrafting.forgetWord(player, payload.arg());
				case "costume_part" -> com.omnispell.costume.Costumes.toggle(player, payload.arg());
				case "equip" -> SpellCrafting.equip(player, payload.arg());
				case "rename" -> SpellCrafting.rename(player, payload.arg());
				case "archive" -> SpellCrafting.archive(player, payload.arg());
				case "move" -> SpellCrafting.move(player, payload.arg());
				case "folder_new" -> SpellCrafting.newFolder(player, payload.arg());
				case "folder_rename" -> SpellCrafting.renameFolder(player, payload.arg());
				case "folder_toggle" -> SpellCrafting.toggleFolder(player, payload.arg());
				case "folder_delete" -> SpellCrafting.deleteFolder(player, payload.arg());
				case "select" -> {
					ItemStack wand = WandItem.heldWand(player);
					try {
						if (!wand.isEmpty()) WandItem.select(wand, Integer.parseInt(payload.arg()));
					} catch (NumberFormatException ignored) {
					}
					PlayerStore.syncVitals(player);
				}
				case "wand_sprint" -> {
					com.omnispell.player.PlayerData data = PlayerStore.get(player);
					data.noWandSprint = !"on".equals(payload.arg());
					PlayerStore.save(player);
					PlayerStore.syncState(player);
				}
				case "waypoint_summon" -> {
					com.omnispell.player.PlayerData data = PlayerStore.get(player);
					data.noWaypointSummon = !"on".equals(payload.arg());
					PlayerStore.save(player);
					PlayerStore.syncState(player);
				}
				case "summoned" -> com.omnispell.waypoint.Summoning.choose(player, payload.arg());
				case "sync" -> {
					PlayerStore.syncState(player);
					PlayerStore.syncVitals(player);
				}
				default -> {
				}
			}
		});
	}

	private static void registerWaypointMessages() {
		ServerPlayNetworking.registerGlobalReceiver(OmniNet.EditWaypoint.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			com.omnispell.waypoint.Waypoints.Pair pair = com.omnispell.waypoint.Waypoints.pair(context.server(), payload.pairId());
			if (pair == null) return;
			// Only someone standing at one of the pair's ends may change it.
			boolean near = false;
			for (com.omnispell.waypoint.Waypoints.End end : pair.ends) {
				if (end.is(((net.minecraft.server.level.ServerLevel) player.level()), end.pos()) && end.pos().closerToCenterThan(player.position(), 8)) near = true;
			}
			if (!near) return;
			com.omnispell.waypoint.Waypoints.edit(context.server(), payload.pairId(), payload.name(), payload.color());
			if (com.omnispell.waypoint.Waypoints.sets(context.server(), pair.color).size() > 1) {
				player.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("This pair is " + com.omnispell.waypoint.Waypoints.label(context.server(), payload.pairId()) + ".")
						.withStyle(st -> st.withColor(com.omnispell.waypoint.Waypoints.COLORS[pair.color])));
			}
		});
	}

	/**
	 * Razza is summoned at the dragon's egg: once the Ender Dragon is dead, use a
	 * wand on the egg. The egg is not used up.
	 */
	private static void registerRazza() {
		// A Pet Shell takes in a tamed animal before the animal's own right-click (sitting, mounting) can answer.
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				player.isSpectator() ? net.minecraft.world.InteractionResult.PASS : com.omnispell.item.PetShellItem.capture(player, hand, entity));
		// An ender pearl on a whole frame of mossy stone wakes a portal to the Enchanted Forest.
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
			if (!held.is(net.minecraft.world.item.Items.ENDER_PEARL) || !com.omnispell.realm.ForestPortalBlock.frame(level.getBlockState(hit.getBlockPos()))) return net.minecraft.world.InteractionResult.PASS;
			if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return net.minecraft.world.InteractionResult.PASS;
			if (server.dimension() != net.minecraft.world.level.Level.OVERWORLD && server.dimension() != com.omnispell.realm.Realms.FOREST) return net.minecraft.world.InteractionResult.PASS;
			if (!com.omnispell.realm.ForestPortalBlock.light(server, hit.getBlockPos())) return net.minecraft.world.InteractionResult.PASS;
			if (!player.getAbilities().instabuild) held.shrink(1);
			return net.minecraft.world.InteractionResult.SUCCESS;
		});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!level.getBlockState(hit.getBlockPos()).is(net.minecraft.world.level.block.Blocks.DRAGON_EGG)) return net.minecraft.world.InteractionResult.PASS;
			if (!WandItem.isWand(player.getItemInHand(hand))) return net.minecraft.world.InteractionResult.PASS;
			if (!(player instanceof ServerPlayer serverPlayer)) return net.minecraft.world.InteractionResult.SUCCESS;
			net.minecraft.server.level.ServerLevel serverLevel = ((net.minecraft.server.level.ServerLevel) serverPlayer.level());
			if (!PlayerStore.get(serverPlayer).bosses.contains("ender_dragon")) {
				serverPlayer.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("Slay the Ender Dragon first."));
				return net.minecraft.world.InteractionResult.SUCCESS;
			}
			for (net.minecraft.world.entity.Entity e : serverLevel.getAllEntities()) {
				com.omnispell.boss.BossDef def = com.omnispell.boss.Bosses.defOf(e);
				if (def != null && def.id.equals("razza") && e.isAlive()) {
					serverPlayer.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("Razza is already here."));
					return net.minecraft.world.InteractionResult.SUCCESS;
				}
			}
			net.minecraft.world.phys.Vec3 at = net.minecraft.world.phys.Vec3.atBottomCenterOf(hit.getBlockPos().above(2));
			com.omnispell.boss.Bosses.spawn(serverLevel, at, com.omnispell.boss.BossDef.ALL.get("razza"));
			for (ServerPlayer other : serverLevel.players()) {
				other.sendSystemMessage(net.minecraft.network.chat.Component.literal("The seals break. Razza, the Unbound, is loose.").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
			}
			return net.minecraft.world.InteractionResult.SUCCESS;
		});
	}

	private static void registerEvents() {
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, joinServer) -> {
			ServerPlayer player = handler.player;
			PlayerStore.get(player);
			com.omnispell.spell.SpellGenerator.share(player); // the Oracle's spells in this book, shared with everyone who crafts the same words
			com.omnispell.spell.Scribe.catchUp(player); // and each of them written as one description, where it has not been
			PlayerStore.save(player);
			PlayerStore.syncState(player);
			PlayerStore.syncVitals(player);
			com.omnispell.spell.RitualWorks.showArmorTo(player); // armor of light already worn by others
			com.omnispell.spell.Mantles.showTo(player); // mantles already worn
			com.omnispell.spell.Transfigure.showTo(player); // creatures turned to stone
			com.omnispell.player.CreativeLedger.sendTo(player); // who has used creative mode here, for all to see
			var book = PlayerStore.get(player);
			if (book.healed != null) { // the book had lost spells its backup still held: say so, once
				var healed = book.healed;
				book.healed = null;
				player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Your spellbook had lost " + healed.spells() + " spell" + (healed.spells() == 1 ? "" : "s")
						+ (healed.words() > 0 ? " and " + healed.words() + " word" + (healed.words() == 1 ? "" : "s") : "") + "; they were restored from its backup.").withStyle(net.minecraft.ChatFormatting.GOLD));
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			com.omnispell.player.Reliquary.respawned(newPlayer);
			com.omnispell.player.Corruption.respawned(newPlayer);
			com.omnispell.player.Reliquary.sendTarget(newPlayer);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			Modifiers.clear(newPlayer);
			PlayerStore.save(newPlayer);
			PlayerStore.syncState(newPlayer);
			PlayerStore.syncVitals(newPlayer);
		});
		ServerPlayerEvents.ALLOW_DEATH.register((player, source, amount) -> Modifiers.allowDeath(player));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(Modifiers::allowDamage);
		// Friends do not hurt friends: no player's spell, bolt or blade harms another player unless the server's settings allow it.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(source.getDirectEntity() != null && source.getDirectEntity().getTags().contains(com.omnispell.spell.Feats.HARMLESS)) && (CONFIG.friendlyFire || !(entity instanceof ServerPlayer victim) || !(source.getEntity() instanceof ServerPlayer attacker) || attacker == victim));
		// A creature turned to stone, or hidden while a stand-in walks in its place, can't be hurt.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> com.omnispell.spell.Transfigure.allowDamage(entity) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
		// and a statue harms nothing, even a modded creature whose attacks don't wait on its AI (its arrows and spells included)
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.getEntity() == null || !com.omnispell.spell.Transfigure.solid(source.getEntity()));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			Modifiers.afterDamage(entity, source, damageTaken);
			com.omnispell.spell.Shroud.struck(entity, source);
			com.omnispell.boss.Bosses.afterDamage(entity, source, damageTaken);
			com.omnispell.world.MagicMobs.afterDamage(entity, source, damageTaken);
			if (entity instanceof ServerPlayer hurt) com.omnispell.item.CoreAbilities.afterHurt(hurt, source, damageTaken);
			com.omnispell.spell.RitualCast.afterHurt(entity, damageTaken);
			com.omnispell.spell.RitualWorks.afterHurt(entity, source, damageTaken);
			com.omnispell.spell.Curses.afterHurt(entity, source, damageTaken);
			if (!blocked) com.omnispell.spell.Mantles.afterHurt(entity, source, baseDamage); // a blow soaked up by a shield of hearts still touches the mantle
			if (!blocked) com.omnispell.costume.Strength.afterDamage(entity, source, damageTaken);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register(com.omnispell.boss.Bosses::onDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(com.omnispell.realm.Realms::onDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(com.omnispell.realm.RazzaRealm::onDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(com.omnispell.familiar.Familiars::onDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(com.omnispell.world.MagicMobs::onDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (source.getEntity() instanceof ServerPlayer killer && killer != entity) {
				com.omnispell.item.CoreAbilities.onKill(killer, entity);
				com.omnispell.spell.Guards.onKill(killer, entity);
			}
			com.omnispell.spell.Conjuring.onKill(source.getEntity());
		});

		// A conjured creature left behind by a crash or restart is removed when its chunk loads.
		com.omnispell.compat.PackCompat.register();
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (Summons.isStray(entity)) Tasks.later(1, entity::discard);
			Summons.loaded(entity);
			com.omnispell.spell.Conjuring.onEntityLoad(entity);
			com.omnispell.boss.Bosses.onEntityLoad(entity);
			com.omnispell.realm.Realms.onEntityLoad(entity, level);
			com.omnispell.familiar.Familiars.onEntityLoad(entity);
			com.omnispell.world.Arcanist.onEntityLoad(entity, level);
			com.omnispell.world.MagicMobs.onEntityLoad(entity, level);
			com.omnispell.world.MagicMobs.onArrow(entity);
			com.omnispell.item.Keepsakes.onEntityLoad(entity); // boss wands and the rarest cores never burn or despawn on the ground
			com.omnispell.world.ThreatScale.onEntityLoad(entity); // monsters wear armour as often as the nearest player's power allows
			com.omnispell.spell.Transfigure.onEntityLoad(entity); // a creature left stone or hidden by a restart comes back as it was
		});
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, params) -> com.omnispell.world.MagicMobs.onConversion(previous, converted));
		ServerLifecycleEvents.SERVER_STARTING.register(com.omnispell.world.ThreatScale::started);
		// what a crash left of spells that were only meant to last a while is put back as it was
		ServerLifecycleEvents.SERVER_STARTED.register(com.omnispell.spell.Leftovers::started);
		ServerLifecycleEvents.SERVER_STARTED.register(com.omnispell.player.CreativeLedger::started);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PlayerStore.clear());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			com.omnispell.spell.RitualCast.clear(); // what rituals raised goes back as it was before the world is saved
			com.omnispell.player.BookBackup.forgetCache();
			com.omnispell.spell.Trails.clear();
			com.omnispell.spell.Zones.clear();
			com.omnispell.spell.Deliveries.clear();
			com.omnispell.spell.DragonEgg.clear();
			com.omnispell.realm.RazzaRealm.clear();
			com.omnispell.world.ThreatScale.stopped();
			com.omnispell.spell.Afflictions.clear();
			com.omnispell.spell.Effigies.clear();
			com.omnispell.spell.Auras.clear();
			com.omnispell.spell.Sizes.clear();
			com.omnispell.spell.Curses.clear();
			com.omnispell.spell.Guards.clear();
			com.omnispell.spell.Sentries.clear();
			com.omnispell.spell.Hex.clear();
			com.omnispell.spell.Rewind.clear();
			com.omnispell.world.MagicMobs.clear();
			com.omnispell.spell.Transfigure.clear(); // stone creatures wake and transfigured ones come back before the world is saved
			com.omnispell.spell.Mantles.clear();
			Summons.clear();
			Tasks.flush(); // conjured blocks and creatures vanish before the world is saved
			com.omnispell.spell.Conjuring.clear();
			com.omnispell.spell.Masonry.clear();
			com.omnispell.spell.Mines.clear();
			com.omnispell.spell.MobControl.clear();
			com.omnispell.spell.Wards.clear();
			com.omnispell.spell.Terraform.clear();
			com.omnispell.spell.SpellCrafting.clear();
			com.omnispell.spell.Ritual.clear();
			com.omnispell.world.Arcanist.clear();
			com.omnispell.alchemy.BrewItem.clear();
			com.omnispell.item.CoreAbilities.clear();
			Casting.clear();
			com.omnispell.spell.Leftovers.stopped(); // everything is back: no notes needed for the next start
			com.omnispell.player.CreativeLedger.stopped();
			com.omnispell.waypoint.Waypoints.unload();
			com.omnispell.boss.Bosses.clear();
			com.omnispell.familiar.Familiars.clear();
			com.omnispell.alchemy.Vats.unload();
			for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) leaving(player);
		});

		ServerTickEvents.START_SERVER_TICK.register(server -> com.omnispell.costume.Tint.clear());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			com.omnispell.player.CreativeLedger.settle(server);
			com.omnispell.costume.Tint.clear();
			Tasks.tick();
			com.omnispell.player.AirWalk.tick(server);
			com.omnispell.item.Attire.tick(server);
			int tick = server.getTickCount();
			com.omnispell.spell.Conjuring.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.RitualCast.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.RitualBuild.tickGates();
			com.omnispell.spell.Transfigure.tick(server);
			com.omnispell.spell.Leftovers.tick(server);
			com.omnispell.player.CreativeLedger.tick(server);
			com.omnispell.spell.Mantles.tick(server);
			com.omnispell.spell.Trails.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.Zones.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.Deliveries.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.DragonEgg.tick(server);
			com.omnispell.spell.Afflictions.tick(server);
			com.omnispell.spell.Auras.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.Sizes.tick();
			com.omnispell.spell.Curses.tick();
			com.omnispell.spell.Guards.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.Sentries.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.spell.Hex.tick(server);
			com.omnispell.spell.Rewind.tick(server);
			com.omnispell.world.MagicMobs.tick(server);
			com.omnispell.spell.Wards.tick(server);
			com.omnispell.costume.Tint.clear();
			com.omnispell.player.Reliquary.tick(server);
			if (server.getTickCount() % 2 == 0) com.omnispell.spell.Mines.tick(server);
			com.omnispell.costume.Tint.clear();
			for (ServerPlayer player : server.getPlayerList().getPlayers()) com.omnispell.item.CoreAbilities.tick(player);
			for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) com.omnispell.costume.OwlForm.tick(player);
			for (ServerPlayer player : server.getPlayerList().getPlayers()) com.omnispell.costume.Leap.tick(player);
			for (ServerPlayer player : server.getPlayerList().getPlayers()) com.omnispell.costume.Speed.tick(player);
			if (tick % 10 == 0) {
				MobControl.tick();
				com.omnispell.boss.Bosses.tick();
				com.omnispell.familiar.Familiars.tick(server);
				for (ServerPlayer player : server.getPlayerList().getPlayers()) Mana.wandUpkeep(player);
			}
			if (tick % 20 == 0) {
				com.omnispell.realm.RazzaRealm.tick(server);
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					Mana.regenerate(player);
					com.omnispell.boss.BossAltarBlock.wakeNear(player);
					Modifiers.everySecond(player);
					com.omnispell.charm.Charms.everySecond(player);
					Modifiers.totemCheck(player);
					com.omnispell.item.CoreAbilities.everySecond(player);
					com.omnispell.player.Corruption.everySecond(player);
				}
				com.omnispell.spell.Shroud.everySecond(server);
			}
			if (tick % 10 == 0) com.omnispell.spell.Shroud.tick(server);
			if (tick % 5 == 0) {
				for (ServerPlayer player : server.getPlayerList().getPlayers()) PlayerStore.syncVitals(player);
			}
			if (tick % 20 == 0) {
				// Switching into or out of creative changes what the book shows.
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					boolean creative = player.getAbilities().instabuild;
					if (CREATIVE_SEEN.getOrDefault(player.getUUID(), false) != creative) {
						CREATIVE_SEEN.put(player.getUUID(), creative);
						PlayerStore.syncState(player);
					}
				}
			}
			if (tick % 600 == 0) {
				for (ServerPlayer player : server.getPlayerList().getPlayers()) PlayerStore.save(player);
			}
		});
	}
}
