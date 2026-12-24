package net.irisshaders.iris.mixin;

import net.irisshaders.iris.pathways.ResourcePackTextRenderer;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
public class MixinShaderManager {
	@Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
	private void iris$onCoreShadersLoaded(ShaderManager.Configs configs, ResourceManager resourceManager, ProfilerFiller profiler,
		CallbackInfo ci) {
		ResourcePackTextRenderer.onCoreShadersLoaded(resourceManager);
	}
}
