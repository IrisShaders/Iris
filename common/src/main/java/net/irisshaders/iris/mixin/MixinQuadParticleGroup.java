package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.mixinterface.ParticleExtension;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(QuadParticleGroup.class)
public class MixinQuadParticleGroup {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/SingleQuadParticle;extract(Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;Lnet/minecraft/client/Camera;F)V"))
	private void iris$passParticleId(SingleQuadParticle particle, QuadParticleRenderState particleTypeRenderState, Camera camera, float partialTickTime, Operation<Void> original) {
		CapturedRenderingState.INSTANCE.setCurrentRenderedParticle(((ParticleExtension) particle).iris$getParticleId());
		original.call(particle, particleTypeRenderState, camera, partialTickTime);
		CapturedRenderingState.INSTANCE.setCurrentRenderedParticle(0);
	}
}
