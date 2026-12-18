package net.irisshaders.iris.compat.customizer;

/** Observes completion of existing world passes; does not schedule or repeat them. */
final class GuiFrameOrder {
	private boolean world;
	private boolean color;
	private boolean colorBeforeWorld;

	void begin() {
		world = false;
		color = false;
		colorBeforeWorld = false;
	}

	void worldFinalized() {
		world = true;
	}

	void colorFinalized() {
		colorBeforeWorld |= !world;
		color = true;
	}

	String description() {
		if (colorBeforeWorld) {
			return "color-before-world";
		}
		if (world && color) {
			return "world-and-color-complete";
		}
		return world ? "world-complete-color-pending" : "world-not-observed";
	}
}
