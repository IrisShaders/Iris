package net.irisshaders.iris.gl;

import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.vulkan.VulkanCommandBridge;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;

public class IrisLimits {
	/**
	 * The maximum number of color textures that a shader pack can write to and read from in gbuffer and composite
	 * programs.
	 * <p>
	 * It's not recommended to raise this higher than 16 until code for avoiding allocation of unused color textures
	 * is implemented.
	 */
	public static final int MAX_COLOR_BUFFERS = 32;


	public static final boolean VK_CONFORMANCE = false;

	public static int maxColorAttachments() {
		if (GraphicsBackend.isOpenGL()) {
			return GL20C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS);
		}

		try (var stack = MemoryStack.stackPush()) {
			var properties = VkPhysicalDeviceProperties.calloc(stack);
			VK10.vkGetPhysicalDeviceProperties(VulkanCommandBridge.getDevice().vkDevice().getPhysicalDevice(), properties);
			return properties.limits().maxColorAttachments();
		}
	}
}
