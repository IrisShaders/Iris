package net.irisshaders.iris.mixin;

import net.irisshaders.iris.gui.debug.IrisDebugEntry;
import net.irisshaders.iris.gui.debug.IrisTrueDebugEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenEntries.class)
public abstract class MixinDebugEntries {
	@Inject(method = "bootstrap", at = @At(value = "RETURN"))
	private static void onInit(WritableRegistry<DebugScreenEntry> registry, CallbackInfo ci) {
		Registry.register(registry, Identifier.fromNamespaceAndPath("iris", "iris"), new IrisDebugEntry());
		Registry.register(registry, Identifier.fromNamespaceAndPath("iris", "debug"), new IrisTrueDebugEntry());
	}
}
