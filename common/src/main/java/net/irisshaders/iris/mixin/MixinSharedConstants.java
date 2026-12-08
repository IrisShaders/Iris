package net.irisshaders.iris.mixin;

import net.irisshaders.iris.vulkan.IrisVKProtection;
import net.minecraft.SharedConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SharedConstants.class)
public class MixinSharedConstants {
	@Inject(method = "tryDetectVersion", at = @At("HEAD"))
	private static void iris$vulkanProtection(CallbackInfo ci) {
		IrisVKProtection.check();
	}
}
