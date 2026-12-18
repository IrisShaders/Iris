package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

@Mixin(targets = "net.minecraft.client.renderer.state.level.QuadParticleRenderState$Storage")
public class MixinQuadParticleStorage {
	@Shadow
	private int capacity;
	@Shadow
	private int currentParticleIndex;
	@Unique
	private int[] iris$particleIds;
	@Unique
	private int iris$particleIdCount;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void iris$allocate(CallbackInfo ci) {
		iris$particleIds = new int[capacity];
	}

	@Inject(method = "clear", at = @At("TAIL"))
	private void iris$clearParticleIds(CallbackInfo ci) {
		iris$particleIdCount = 0;
	}

	@Inject(method = "add", at = @At("TAIL"))
	private void iris$storeParticleId(CallbackInfo ci) {
		// Batch writers can append directly to vanilla storage, bypassing both grow() and add().
		int index = currentParticleIndex - 1;
		if (index >= iris$particleIds.length) {
			iris$particleIds = Arrays.copyOf(iris$particleIds, capacity);
		}
		if (index > iris$particleIdCount) {
			Arrays.fill(iris$particleIds, iris$particleIdCount, index, 0);
		}
		iris$particleIds[index] = CapturedRenderingState.INSTANCE.getCurrentRenderedParticle();
		iris$particleIdCount = currentParticleIndex;
	}

	@Inject(method = "forEachParticle", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState$ParticleConsumer;consume(FFFFFFFFFFFFII)V"))
	private void iris$restoreParticleId(CallbackInfo ci, @Local(ordinal = 0) int index) {
		CapturedRenderingState.INSTANCE.setCurrentRenderedParticle(index < iris$particleIdCount ? iris$particleIds[index] : 0);
	}

	@Inject(method = "forEachParticle", at = @At("RETURN"))
	private void iris$resetParticleId(CallbackInfo ci) {
		CapturedRenderingState.INSTANCE.setCurrentRenderedParticle(0);
	}
}
