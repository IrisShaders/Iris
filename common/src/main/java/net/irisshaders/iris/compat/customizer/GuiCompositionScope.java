package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.vertices.ImmediateState;

/** Scoped GUI ownership; preserves existing world bypass state even on exceptions. */
final class GuiCompositionScope {
	private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);

	private GuiCompositionScope() {
	}

	static boolean isActive() {
		return ACTIVE.get();
	}

	static void run(boolean protect, Runnable operation) {
		boolean previousActive = ACTIVE.get();
		boolean previousBypass = ImmediateState.bypass;
		ACTIVE.set(true);
		if (protect) {
			ImmediateState.bypass = true;
		}
		try {
			operation.run();
		} finally {
			ImmediateState.bypass = previousBypass;
			if (previousActive) {
				ACTIVE.set(true);
			} else {
				ACTIVE.remove();
			}
		}
	}
}
