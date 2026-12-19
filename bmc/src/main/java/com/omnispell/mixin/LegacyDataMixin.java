package com.omnispell.mixin;

import com.google.gson.JsonElement;
import com.mojang.serialization.Decoder;
import com.omnispell.compat.LegacyData;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Older mods' data files are read in the 26.3 format (see {@link LegacyData}). Runs after Moog's Structure Lib's own pass. */
@Mixin(targets = "net.minecraft.resources.RegistryLoadTask$PendingRegistration", priority = 1100)
public class LegacyDataMixin {
	@ModifyVariable(method = "loadFromResource", at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/util/StrictJsonParser;parse(Ljava/io/Reader;)Lcom/google/gson/JsonElement;"))
	private static JsonElement omnispell$upgradeLegacyData(JsonElement json, Decoder<?> decoder, RegistryOps<JsonElement> ops, ResourceKey<?> key, Resource resource) {
		return LegacyData.upgrade(key, json, decoder, ops);
	}
}
