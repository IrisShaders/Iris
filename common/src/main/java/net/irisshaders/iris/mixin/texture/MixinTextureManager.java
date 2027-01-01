package net.irisshaders.iris.mixin.texture;

import net.irisshaders.iris.compat.customizer.CustomizerArmor;
import net.irisshaders.iris.pbr.format.TextureFormatLoader;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.PreparableReloadListener.SharedState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(TextureManager.class)
public class MixinTextureManager {
	@Inject(method = "reload", at = @At("RETURN"), cancellable = true)
	private void iris$onReload(SharedState reload, Executor taskExecutor, PreparationBarrier barrier, Executor reloadExecutor,
		CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		cir.setReturnValue(cir.getReturnValue().thenRunAsync(() -> {
			TextureFormatLoader.reload(reload.resourceManager());
			PBRTextureManager.INSTANCE.clear();
			CapturedRenderingState.INSTANCE.incrementTextureReloadCount();
			CustomizerArmor.reload(reload.resourceManager());
		}, reloadExecutor));
	}

	@Inject(method = "dumpTextures", at = @At("RETURN"))
	private void iris$onInnerDumpTextures(Path path, CallbackInfo ci) {
		PBRTextureManager.INSTANCE.dumpTextures(path);
	}

	@Inject(method = "close()V", at = @At("TAIL"), remap = false)
	private void iris$onTailClose(CallbackInfo ci) {
		PBRTextureManager.INSTANCE.close();
	}
}
