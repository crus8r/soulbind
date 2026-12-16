package com.omnispell.mixin;

import com.mojang.brigadier.ParseResults;
import com.omnispell.player.CreativeLedger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player runs a command: if only an operator could, the creative ledger writes it down. */
@Mixin(Commands.class)
public abstract class LedgerCommandMixin {
	@Inject(method = "performCommand", at = @At("HEAD"))
	private void omnispell$ledger(ParseResults<CommandSourceStack> parse, String command, CallbackInfo ci) {
		try {
			CreativeLedger.command(parse.getContext().getSource(), command);
		} catch (RuntimeException e) {
			com.omnispell.Omnispell.LOG.warn("Creative ledger could not note a command", e);
		}
	}
}
