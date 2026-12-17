package net.irisshaders.iris.vulkan;

import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import com.mojang.renderpearl.util.PlatformUtil;
import net.irisshaders.iris.mixin.VulkanDeviceAccessor;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.EXTGraphicsPipelineLibrary;
import org.lwjgl.vulkan.KHRPipelineLibrary;
import org.lwjgl.vulkan.VK13;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceGraphicsPipelineLibraryFeaturesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2;

import java.util.Set;

public class VulkanPipelineLibraries {
	// GPL support; much faster pipeline loading :)
	public static final FeatureSet FEATURES = new FeatureSet("Iris graphics pipeline libraries",
		Set.of(EXTGraphicsPipelineLibrary.VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME,
			KHRPipelineLibrary.VK_KHR_PIPELINE_LIBRARY_EXTENSION_NAME), Set.of(
		new VulkanFeature(new VulkanPNextStruct(VkPhysicalDeviceGraphicsPipelineLibraryFeaturesEXT.class), "graphicsPipelineLibrary")), new FeatureSet.Condition() {
		@Override
		public boolean test(VkPhysicalDevice device) throws BackendCreationException {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var props = VkPhysicalDeviceProperties2.calloc(stack);
				VK13.vkGetPhysicalDeviceProperties2(device, props);
				if (PlatformUtil.IS_WINDOWS && props.properties().vendorID() == 0x1002) return false;
				return true;
			}
		}
	});

	public static boolean isSupported(VulkanDevice device) {
		return ((VulkanDeviceAccessor) device).iris$getEnabledFeatures().contains(FEATURES);
	}
}
