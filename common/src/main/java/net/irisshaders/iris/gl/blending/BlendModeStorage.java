package net.irisshaders.iris.gl.blending;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.mixin.GlStateManagerAccessor;
import net.irisshaders.iris.pipeline.GraphicsBackend;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BlendModeStorage {
	private static final Int2ObjectMap<BlendMode> buffers = new Int2ObjectOpenHashMap<>();
	private static boolean[] originalBlendEnable;
	private static boolean overridden;
	private static BlendMode blend;
	private static BlendMode originalBlend;
	private static boolean blendLocked;
	private static boolean blendUnknown;

	public static boolean isBlendLocked() {
		return GraphicsBackend.isOpenGL() && blendLocked;
	}

	public static boolean isBlendUnknown() {
		return GraphicsBackend.isOpenGL() && blendUnknown;
	}

	public static void overrideBlend(BlendMode override) {
		if (!GraphicsBackend.isOpenGL()) {
			overridden = true;
			blend = override;
			buffers.clear();
			return;
		}
		var stateManager = IrisRenderSystem.getGlStateManager();
		if (!blendLocked) {
			// Only save the previous state if the blend mode wasn't already locked
			var state = (GlStateManagerAccessor) stateManager;
			GlStateManager.BlendState blendState = state.getBLEND();

			originalBlendEnable = state.getBLEND_ENABLE().clone();
			originalBlend = new BlendMode(blendState.srcRgb, blendState.dstRgb, blendState.srcAlpha, blendState.dstAlpha);
		}

		blendLocked = false;

		if (override == null) {
			IrisRenderSystem.disableBlend();
		} else {
			IrisRenderSystem.enableBlend();
			stateManager._blendFuncSeparate(override.srcRgb(), override.dstRgb(), override.srcAlpha(), override.dstAlpha());
			blendUnknown = false;
		}

		blendLocked = true;
	}

	public static void overrideBufferBlend(int index, BlendMode override) {
		if (!GraphicsBackend.isOpenGL()) {
			if (index < 0) {
				throw new IllegalArgumentException("negative blend attachment");
			}
			buffers.put(index, override);
			return;
		}
		if (!blendLocked) {
			// Only save the previous state if the blend mode wasn't already locked
			var state = (GlStateManagerAccessor) IrisRenderSystem.getGlStateManager();
			GlStateManager.BlendState blendState = state.getBLEND();

			originalBlendEnable = state.getBLEND_ENABLE().clone();
			originalBlend = new BlendMode(blendState.srcRgb, blendState.dstRgb, blendState.srcAlpha, blendState.dstAlpha);
		}

		if (override == null) {
			IrisRenderSystem.disableBufferBlend(index);
		} else {
			IrisRenderSystem.enableBufferBlend(index);
			IrisRenderSystem.blendFuncSeparatei(index, override.srcRgb(), override.dstRgb(), override.srcAlpha(), override.dstAlpha());
		}

		blendUnknown = true;
		blendLocked = true;
	}

	public static void deferBlendModeToggle(int index, boolean enabled) {
		originalBlendEnable[index] = enabled;
	}

	public static void deferBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
		originalBlend = new BlendMode(srcRgb, dstRgb, srcAlpha, dstAlpha);
	}

	public static void restoreBlend() {
		if (!GraphicsBackend.isOpenGL()) {
			overridden = false;
			blend = null;
			buffers.clear();
			return;
		}
		if (!blendLocked && !blendUnknown) {
			return;
		}

		blendLocked = false;

		var stateManager = IrisRenderSystem.getGlStateManager();
		for (int i = 0; i < originalBlendEnable.length; i++) {
			if (originalBlendEnable[i]) {
				stateManager._enableBlend(i);
			} else {
				stateManager._disableBlend(i);
			}
		}

		stateManager._blendFuncSeparate(originalBlend.srcRgb(), originalBlend.dstRgb(), originalBlend.srcAlpha(),
			originalBlend.dstAlpha());
		blendUnknown = false;
	}

	public static List<BlendMode> snapshot(int attachments, BlendMode defaultBlend) {
		List<BlendMode> states = new ArrayList<>(attachments);
		for (int i = 0; i < attachments; i++) {
			states.add(buffers.containsKey(i) ? buffers.get(i) : overridden ? blend : defaultBlend);
		}
		return Collections.unmodifiableList(states);
	}
}
