package net.irisshaders.iris.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import net.irisshaders.iris.vulkan.IrisVKProtection;
import org.lwjgl.vulkan.VK13;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanUtils.class)
public class MixinVulkanUtils {
	@Inject(method = "crashIfFailure", at = @At("HEAD"))
	private static void iris$catchVKCrash(VulkanDevice device, int result, String message, CallbackInfo ci) {
		if (result == VK13.VK_ERROR_DEVICE_LOST) {
			IrisVKProtection.onVKCrash();
		}
	}
}
