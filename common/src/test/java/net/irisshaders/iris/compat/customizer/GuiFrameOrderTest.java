package net.irisshaders.iris.compat.customizer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GuiFrameOrderTest {
	@Test
	void reportsNormalOrderAndResetsBetweenFrames() {
		var order = new GuiFrameOrder();
		order.begin();
		assertEquals("world-not-observed", order.description());
		order.worldFinalized();
		assertEquals("world-complete-color-pending", order.description());
		order.colorFinalized();
		assertEquals("world-and-color-complete", order.description());
		order.begin();
		assertEquals("world-not-observed", order.description());
	}

	@Test
	void recordsUnexpectedOrderEvenIfWorldCompletesLater() {
		var order = new GuiFrameOrder();
		order.begin();
		order.colorFinalized();
		order.worldFinalized();
		assertEquals("color-before-world", order.description());
	}
}
