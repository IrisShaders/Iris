package net.irisshaders.iris.mixin;

import net.irisshaders.iris.gui.debug.IrisDebugEntry;
import net.irisshaders.iris.gui.debug.IrisTrueDebugEntry;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenEntries.class)
public abstract class MixinDebugEntries {
	private static ResourceKey<DebugScreenEntry> iris$key(Identifier identifier) {
		return ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, identifier);
	}
	@Inject(method = "bootstrap", at = @At(value = "RETURN"))
	private static void onInit(WritableRegistry<DebugScreenEntry> registry, CallbackInfo ci) {
		Registry.register(registry, iris$key(Identifier.fromNamespaceAndPath("iris", "iris")), new IrisDebugEntry());
		Registry.register(registry, iris$key(Identifier.fromNamespaceAndPath("iris", "debug")), new IrisTrueDebugEntry());
	}
}
