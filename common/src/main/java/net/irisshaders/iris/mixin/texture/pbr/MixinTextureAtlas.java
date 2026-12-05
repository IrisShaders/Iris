package net.irisshaders.iris.mixin.texture.pbr;

import net.irisshaders.iris.pbr.TextureTracker;
import net.irisshaders.iris.pbr.texture.PBRAtlasHolder;
import net.irisshaders.iris.pbr.texture.TextureAtlasExtension;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
public abstract class MixinTextureAtlas implements TextureAtlasExtension {
	@Shadow
	public abstract TextureResources getTexture();
	@Unique
	private PBRAtlasHolder pbrHolder;

	@Inject(method = "cycleAnimationFrames()V", at = @At("TAIL"))
	private void iris$onTailCycleAnimationFrames(CallbackInfo ci) {
		if (pbrHolder != null) {
			pbrHolder.cycleAnimationFrames();
		}
	}

	@Override
	public PBRAtlasHolder getPBRHolder() {
		return pbrHolder;
	}

	@Override
	public PBRAtlasHolder getOrCreatePBRHolder() {
		if (pbrHolder == null) {
			pbrHolder = new PBRAtlasHolder();
		}

		return pbrHolder;
	}

	@Inject(method = "upload", at = @At("RETURN"))
	private void iris$onUpload(CallbackInfo ci) {
		TextureTracker.INSTANCE.trackTexture(this.getTexture().texture(), (TextureAtlas) (Object) this);
	}
}
