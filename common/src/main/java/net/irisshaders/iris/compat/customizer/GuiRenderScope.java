package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.vertices.ImmediateState;

/**
 * Keep the original GUI vertex layout during HUD extraction and GUI drawing.
 * The upstream GUI bypass still controls shader overrides and framebuffer routing.
 * This scope does not change world text mappings or create a new render pass.
 */
public final class GuiRenderScope {
	private GuiRenderScope() {
	}

	public static void withVanillaFormats(boolean enabled, Runnable operation) {
		if (!enabled) {
			operation.run();
			return;
		}

		boolean previousSkip = ImmediateState.skipExtension.get();
		boolean previousExtend = ImmediateState.renderWithExtendedVertexFormat;
		ImmediateState.skipExtension.set(true);
		ImmediateState.renderWithExtendedVertexFormat = false;
		try {
			operation.run();
		} finally {
			ImmediateState.renderWithExtendedVertexFormat = previousExtend;
			ImmediateState.skipExtension.set(previousSkip);
		}
	}
}
