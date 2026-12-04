package net.irisshaders.iris.pbr.util;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import net.irisshaders.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public class TextureManipulationUtil {
	private static int colorFillFBO = -1;

	public static void fillWithColor(int textureId, int maxLevel, int rgba) {
		if (colorFillFBO == -1) {
			colorFillFBO = GL30.glGenFramebuffers();
		}

		int previousFramebufferId = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
		float[] previousClearColor = new float[4];
		IrisRenderSystem.getFloatv(GL11.GL_COLOR_CLEAR_VALUE, previousClearColor);
		int previousTextureId = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		int[] previousViewport = new int[4];
		IrisRenderSystem.getIntegerv(GL11.GL_VIEWPORT, previousViewport);

		var stateManager = IrisRenderSystem.getGlStateManager();
		stateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, colorFillFBO);
		stateManager._disableScissorTest();
		IrisRenderSystem.clearColor((rgba >> 24 & 0xFF) / 255.0f, (rgba >> 16 & 0xFF) / 255.0f, (rgba >> 8 & 0xFF) / 255.0f,
			(rgba & 0xFF) / 255.0f);
		stateManager._bindTexture(textureId);
		for (int level = 0; level <= maxLevel; ++level) {
			int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, level, GL11.GL_TEXTURE_WIDTH);
			int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, level, GL11.GL_TEXTURE_HEIGHT);
			GL11.glViewport(0, 0, width, height);
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, textureId, level);
			GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT);
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, level);
		}

		stateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebufferId);
		IrisRenderSystem.clearColor(previousClearColor[0], previousClearColor[1], previousClearColor[2], previousClearColor[3]);
		stateManager._bindTexture(previousTextureId);
		GL11.glViewport(previousViewport[0], previousViewport[1], previousViewport[2], previousViewport[3]);
	}
}
