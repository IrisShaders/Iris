package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.vertices.ImmediateState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuiCompositionScopeTest {
	private boolean previous;

	@BeforeEach
	void save() {
		previous = ImmediateState.bypass;
		ImmediateState.bypass = false;
	}

	@AfterEach
	void restore() {
		ImmediateState.bypass = previous;
	}

	@Test
	void protectedPassUsesBypassAndRestores() {
		GuiCompositionScope.run(true, () -> {
			assertTrue(GuiCompositionScope.isActive());
			assertTrue(ImmediateState.bypass);
		});
		assertFalse(GuiCompositionScope.isActive());
		assertFalse(ImmediateState.bypass);
	}

	@Test
	void observationOnlyPreservesOriginalRoute() {
		GuiCompositionScope.run(false, () -> {
			assertTrue(GuiCompositionScope.isActive());
			assertFalse(ImmediateState.bypass);
		});
		assertFalse(GuiCompositionScope.isActive());
		assertFalse(ImmediateState.bypass);
	}

	@Test
	void nestedExceptionRestoresOuterScopeAndPriorBypass() {
		ImmediateState.bypass = true;
		GuiCompositionScope.run(false, () -> {
			assertThrows(IllegalStateException.class, () -> GuiCompositionScope.run(true, () -> {
				throw new IllegalStateException("test");
			}));
			assertTrue(GuiCompositionScope.isActive());
			assertTrue(ImmediateState.bypass);
		});
		assertFalse(GuiCompositionScope.isActive());
		assertTrue(ImmediateState.bypass);
	}

	@Test
	void exceptionRestoresFalseBypass() {
		assertThrows(IllegalArgumentException.class, () -> GuiCompositionScope.run(true, () -> {
			throw new IllegalArgumentException("test");
		}));
		assertFalse(GuiCompositionScope.isActive());
		assertFalse(ImmediateState.bypass);
	}
}
