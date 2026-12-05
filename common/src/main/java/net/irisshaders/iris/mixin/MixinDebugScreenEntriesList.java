package net.irisshaders.iris.mixin;

import net.caffeinemc.mods.sodium.client.services.PlatformRuntimeInformation;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(DebugScreenEntryList.class)
public class MixinDebugScreenEntriesList {
	@Shadow
	@Final
	private Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus> allStatuses;


	@Inject(method = "rebuildCurrentList", at = @At("HEAD"))
	private void injectSodiumSettings(CallbackInfo ci) {
		this.allStatuses.putIfAbsent(ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, Identifier.fromNamespaceAndPath("iris", "iris")),
			DebugScreenEntryStatus.IN_OVERLAY);

		if (PlatformRuntimeInformation.getInstance().isDevelopmentEnvironment()) {
			this.allStatuses.putIfAbsent(ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, Identifier.fromNamespaceAndPath("iris", "debug")),
				DebugScreenEntryStatus.IN_OVERLAY);
		}
	}
}

