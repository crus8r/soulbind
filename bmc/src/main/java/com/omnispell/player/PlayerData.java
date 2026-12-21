package com.omnispell.player;

import com.omnispell.spell.Spell;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Everything Omnispell remembers about one player. Kept through death. */
public final class PlayerData {
	public Set<String> words = new LinkedHashSet<>();       // known word ids
	public Set<String> spellTypes = new LinkedHashSet<>();  // unlocked spell types
	public List<Spell> spells = new ArrayList<>();          // the spellbook
	public Spell pending;                                    // crafted but not yet saved or discarded
	public int essence;
	public double[] mana = new double[ManaPool.values().length];
	public double corruption;
	public Set<String> bosses = new LinkedHashSet<>();      // bosses defeated
	public Set<String> dropped = new LinkedHashSet<>();     // words forgotten on purpose: a restore does not bring them back
	public Set<String> retired = new LinkedHashSet<>();     // legacy spells forgotten for good: a restore does not bring them back
	/** A named folder of spells. When shown, its spells also appear in the main list. */
	public static final class Folder {
		public String name;
		public boolean shown;

		public Folder(String name, boolean shown) {
			this.name = name;
			this.shown = shown;
		}
	}

	public List<Folder> folders = new ArrayList<>();

	/** A Reliquary lying somewhere with this player's things in it. */
	public static final class Cache {
		transient int missed; // looks in a row that did not find it
		public String id;
		public String entity;
		public String dimension;
		public double x, y, z;

		public Cache(String id, String entity, String dimension, double x, double y, double z) {
			this.id = id;
			this.entity = entity;
			this.dimension = dimension;
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	public List<Cache> reliquaries = new ArrayList<>();
	/** Whether the client was last told there is a Reliquary to point at. */
	public transient boolean reliquaryShown;
	/** What the spellbook's backup put back when this book was loaded, to tell the player once (not saved). */
	public transient BookBackup.Healed healed;

	public Folder folder(String name) {
		if (name == null) return null;
		for (Folder folder : folders) if (folder.name.equalsIgnoreCase(name)) return folder;
		return null;
	}

	/** World time at which a totem-core wand can save this player again. */
	public long totemReadyAt;
	public boolean totemWarned;
	public int waypointPairs;                                // how many waypoint pairs this player has crafted
	public boolean initialized;
	/** True if this player switched off the wand's sprint boost in the Spellbook. */
	public boolean noWandSprint;
	/** True if this player switched off the Dragon Egg wand's waypoint summoning in the Spellbook. */
	public boolean noWaypointSummon;
	/** Where this player's summoned waypoint stands ("dimension x y z"), or null, and the Phase it cost. */
	public String summoned;
	public double summonedPhase;
	/** Game time when the egg can summon again. */
	public long summonReady;
	/** Where to send this player back to from Razza's prison ("dimension x y z"). */
	public String razzaReturn;
	/** World time of the last forbidden spell: ten quiet minutes and corruption is gone. */
	public long lastForbiddenAt;

	public Spell spell(String id) {
		for (Spell spell : spells) {
			if (spell.id.equals(id)) return spell;
		}
		return null;
	}
}
