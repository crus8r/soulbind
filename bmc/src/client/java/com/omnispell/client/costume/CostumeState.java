package com.omnispell.client.costume;

import com.omnispell.Omnispell;
import com.omnispell.costume.Costumes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Which costume a player is wearing: a renamed amulet in the necklace slot (with the Accessories mod, as in Better MC),
 * or held in the off hand (see {@link Costumes#worn}).
 */
public final class CostumeState {
	private CostumeState() {
	}

	private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");

	public static String worn(Player player) {
		return Costumes.worn(player);
	}

	/** The parts (Costumes.HAIR | ...) of this player's costume that are switched off. A spectator's are left alone. */
	public static int off(Player player) {
		return player.isSpectator() ? 0 : Costumes.off(player);
	}

	/** Whether the armor in a slot is drawn over the costume: only where the costume's own part is switched off. */
	public static boolean armorShows(Player player, EquipmentSlot slot) {
		int off = off(player);
		return switch (slot) {
			case HEAD -> (off & Costumes.HAIR) != 0;
			case CHEST -> (off & Costumes.CHEST) != 0;
			case LEGS, FEET -> (off & Costumes.LEGS) != 0;
			default -> true;
		};
	}

	/** True while the arm of the player's own view is being drawn. */
	public static boolean firstPersonArm;

	/** Before the body is drawn in the costume's skin: hides the parts that are switched off. */
	public static void leaveOff(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model) {
		if (worn(player) == null) return;
		int off = off(player);
		if (off == 0) return;
		if ((off & Costumes.HEAD) != 0) model.head.visible = model.hat.visible = false;
		if ((off & Costumes.CHEST) != 0) {
			model.body.visible = model.jacket.visible = false;
			model.leftArm.visible = model.rightArm.visible = model.leftSleeve.visible = model.rightSleeve.visible = false;
		}
		if ((off & Costumes.LEGS) != 0) model.leftLeg.visible = model.rightLeg.visible = model.leftPants.visible = model.rightPants.visible = false;
	}

	public static ResourceLocation skin(String costume) {
		return Omnispell.id("textures/entity/costume/" + costume + ".png");
	}

	/** The costume pressed flat onto the body, for a part that is switched off so armor can sit on it; without its hair or hood when those are off too. */
	public static ResourceLocation flat(String costume, boolean hair) {
		return Omnispell.id("textures/entity/costume/" + costume + (hair ? "_flat.png" : "_flat_bare.png"));
	}

	/** Kept apart so nothing loads Accessories' classes when it is not installed. */
	private static final class AccessoriesHook {
		static void noRenderer() {
			io.wispforest.accessories.api.client.AccessoriesRendererRegistry.registerNoRenderer(com.omnispell.item.OmniItems.AMULET);
		}
	}

	/** The amulet is drawn by the costume itself, not as a trinket on the chest. */
	public static void registerRendering() {
		if (!ACCESSORIES) return;
		try {
			AccessoriesHook.noRenderer();
		} catch (Throwable t) {
			Omnispell.LOG.warn("Accessories did not take the amulet's renderer: {}", t.toString());
		}
	}
}
