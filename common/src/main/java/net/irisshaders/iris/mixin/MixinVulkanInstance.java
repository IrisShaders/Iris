package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.backend.vulkan.VulkanInstance;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.helpers.OptionalBoolean;
import net.irisshaders.iris.pathways.DXGIDetector;
import org.lwjgl.sdl.SDLMessageBox;
import org.lwjgl.sdl.SDL_MessageBoxButtonData;
import org.lwjgl.sdl.SDL_MessageBoxData;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanInstance.class)
public class MixinVulkanInstance {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VkApplicationInfo;apiVersion(I)Lorg/lwjgl/vulkan/VkApplicationInfo;"))
	private VkApplicationInfo iris$startBypass(VkApplicationInfo instance, int value, Operation<VkApplicationInfo> original, @Local MemoryStack stack) {
		var x = original.call(instance, value);

		if (Iris.getIrisConfig().isAMDWorkaroundNeeded() == OptionalBoolean.DEFAULT) {
			//DXGIDetector.detectAMDDevice();
		}
		if (Iris.getIrisConfig().isAMDWorkaroundNeeded() == OptionalBoolean.TRUE) {
			//x.pApplicationName(stack.UTF8("IrisFaker"));
			//x.pEngineName(stack.UTF8("IrisFakerEngine"));
		}
		return x;
	}
}
